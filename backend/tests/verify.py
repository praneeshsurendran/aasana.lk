"""Run the backend verification against temporary, loopback-only infrastructure."""

import argparse
from contextlib import ExitStack
import json
import logging
import os
from pathlib import Path
import secrets
import shutil
import socket
import subprocess
import tempfile
import time
import unittest
from urllib.error import HTTPError
from urllib.request import ProxyHandler, Request, build_opener

BACKEND = Path(__file__).resolve().parents[1]
SERVICES = {
    "auth": ("user-auth-service", "USER", "USER", "user_db"),
    "catalog": ("event-catalog-service", "EVENT", "CATALOG", "event_db"),
    "inventory": ("seat-inventory-service", "SEAT", "SEAT", "seat_db"),
    "booking": ("booking-service", "BOOKING", "BOOKING", "booking_db"),
    "tickets": ("ticket-audit-service", "TICKET_AUDIT", "TICKET", "ticket_audit_db"),
}
TEST_USER = "aasana_test"
LOOPBACK = "127.0.0.1"
REGION = "us-east-1"
OPENER = build_opener(ProxyHandler({}))


def available_port():
    with socket.socket() as reservation:
        reservation.bind((LOOPBACK, 0))
        return reservation.getsockname()[1]


def eventually(predicate, description, timeout=35):
    deadline = time.monotonic() + timeout
    while True:
        value = predicate()
        if value:
            return value
        if time.monotonic() >= deadline:
            raise AssertionError(f"Timed out waiting for {description}")
        time.sleep(0.2)


def command(*args, **kwargs):
    return subprocess.run(args, check=True, **kwargs)


def postgres(stack, directory):
    directory.mkdir(exist_ok=True)
    port = available_port()
    data = directory / "postgres"
    command("initdb", "-D", str(data), "-U", TEST_USER, "--auth=trust", "--no-locale", "--encoding=UTF8",
            stdout=subprocess.DEVNULL, timeout=35)
    command("pg_ctl", "-D", str(data), "-l", str(directory / "postgres.log"),
            "-o", f"-h {LOOPBACK} -p {port} -k ''", "-w", "start", timeout=35)
    stack.callback(command, "pg_ctl", "-D", str(data), "-m", "fast", "-w", "stop", timeout=35)
    for _, _, _, database in SERVICES.values():
        command("createdb", "-h", LOOPBACK, "-p", str(port), "-U", TEST_USER, database, timeout=15)
    return port


def environment_for_postgres(port):
    environment = {}
    for _, service, integration, database in SERVICES.values():
        url = f"jdbc:postgresql://{LOOPBACK}:{port}/{database}"
        environment.update({f"{service}_DB_URL": url, f"{service}_DB_USERNAME": TEST_USER,
                            f"{service}_DB_PASSWORD": "", f"{integration}_TEST_DB_URL": url,
                            f"{integration}_TEST_DB_USERNAME": TEST_USER, f"{integration}_TEST_DB_PASSWORD": ""})
    return environment


def stop(process):
    if process.poll() is None:
        process.terminate()
        try:
            process.wait(timeout=15)
        except subprocess.TimeoutExpired:
            process.kill()
            process.wait(timeout=5)


def start(stack, directory, name, args, env):
    with (directory / f"{name}.log").open("wb") as log:
        process = subprocess.Popen(args, cwd=directory, env=env, stdout=log, stderr=subprocess.STDOUT)
    stack.callback(stop, process)
    return process


def aws(stack):
    import boto3
    from moto.server import ThreadedMotoServer

    logging.getLogger("werkzeug").setLevel(logging.ERROR)
    emulator = ThreadedMotoServer(ip_address=LOOPBACK, port=0, verbose=False)
    emulator.start()
    stack.callback(emulator.stop)
    endpoint = f"http://{LOOPBACK}:{emulator.get_host_and_port()[1]}"
    settings = dict(endpoint_url=endpoint, region_name=REGION,
                    aws_access_key_id="testing", aws_secret_access_key="testing")
    dynamo = boto3.client("dynamodb", **settings)
    for table, key in (("seat_locks", "seatKey"), ("idempotency_keys", "idempotencyKey")):
        dynamo.create_table(TableName=table, KeySchema=[{"AttributeName": key, "KeyType": "HASH"}],
                            AttributeDefinitions=[{"AttributeName": key, "AttributeType": "S"}],
                            BillingMode="PAY_PER_REQUEST")
        dynamo.update_time_to_live(TableName=table, TimeToLiveSpecification={"Enabled": True, "AttributeName": "ttl"})
    sqs = boto3.client("sqs", **settings)
    dlq = sqs.create_queue(QueueName="booking-dlq")["QueueUrl"]
    dlq_arn = sqs.get_queue_attributes(QueueUrl=dlq, AttributeNames=["QueueArn"])["Attributes"]["QueueArn"]
    queue = sqs.create_queue(QueueName="booking-events-queue", Attributes={
        "VisibilityTimeout": "2",
        "RedrivePolicy": json.dumps({"deadLetterTargetArn": dlq_arn, "maxReceiveCount": 3}),
    })["QueueUrl"]
    queue_arn = sqs.get_queue_attributes(QueueUrl=queue, AttributeNames=["QueueArn"])["Attributes"]["QueueArn"]
    bus = boto3.client("events", **settings)
    bus.create_event_bus(Name="aasana")
    rule_arn = bus.put_rule(Name="deliver-bookings", EventBusName="aasana",
                            EventPattern=json.dumps({"source": ["lk.aasana.booking"]}))["RuleArn"]
    sqs.set_queue_attributes(QueueUrl=queue, Attributes={"Policy": json.dumps({
        "Version": "2012-10-17", "Statement": [{
            "Effect": "Allow", "Principal": {"Service": "events.amazonaws.com"},
            "Action": "sqs:SendMessage", "Resource": queue_arn, "Condition": {"ArnEquals": {"aws:SourceArn": rule_arn}},
        }],
    })})
    bus.put_targets(EventBusName="aasana", Rule="deliver-bookings", Targets=[{"Id": "tickets", "Arn": queue_arn}])
    return endpoint, sqs, queue, dlq


class Backend:
    def __init__(self, stack, directory, db_port):
        self.redis_port = available_port()
        self.redis = start(stack, directory, "redis", ["redis-server", "--bind", LOOPBACK, "--port", str(self.redis_port),
                           "--save", "", "--appendonly", "no"], os.environ)
        eventually(lambda: self.redis_command("PING", check=False) == "PONG", "Redis")
        endpoint, self.sqs, self.queue, dlq = aws(stack)
        inherited = {name: value for name, value in os.environ.items()
                     if not name.startswith(("AWS_", "SPRING_", "AASANA_", "BOOKING_", "SEAT_", "EVENT_", "TICKET_", "USER_DB_", "JWT_", "JWKS_", "GOOGLE_"))}
        environment = inherited | environment_for_postgres(db_port) | {
            "AWS_ACCESS_KEY_ID": "testing", "AWS_SECRET_ACCESS_KEY": "testing", "AWS_SESSION_TOKEN": "testing",
            "AWS_REGION": REGION, "AWS_EC2_METADATA_DISABLED": "true",
            "AWS_ENDPOINT_URL": endpoint, "AWS_ENDPOINT_URL_DYNAMODB": endpoint,
            "AWS_ENDPOINT_URL_SQS": endpoint, "AWS_ENDPOINT_URL_EVENTBRIDGE": endpoint,
            "NO_PROXY": LOOPBACK, "no_proxy": LOOPBACK,
            "SPRING_CLOUD_AWS_SQS_ENDPOINT": endpoint, "SPRING_DATA_REDIS_HOST": LOOPBACK,
            "SPRING_DATA_REDIS_PORT": str(self.redis_port), "SPRING_DATA_REDIS_SSL_ENABLED": "false",
            "SPRING_DATA_REDIS_USERNAME": "", "SPRING_DATA_REDIS_PASSWORD": "",
            "SEAT_LOCKS_TABLE": "seat_locks", "IDEMPOTENCY_KEYS_TABLE": "idempotency_keys",
            "BOOKING_EVENT_TRANSPORT": "eventbridge", "BOOKING_EVENT_BUS_NAME": "aasana",
            "BOOKING_EVENTS_QUEUE_URL": self.queue, "BOOKING_DLQ_URL": dlq, "BOOKING_INVENTORY_TOKEN": secrets.token_hex(32),
        }
        self.ports = {name: available_port() for name in SERVICES}
        environment["EVENT_CATALOG_BASE_URL"] = self.url("catalog", "")
        environment["SEAT_INVENTORY_BASE_URL"] = self.url("inventory", "")
        environment["JWT_ISSUER"] = self.url("auth", "")
        java_home = os.environ.get("JAVA_HOME")
        java = str(Path(java_home) / "bin/java") if java_home else "java"
        processes = {}
        for name, (module, _, _, _) in SERVICES.items():
            jars = list((BACKEND / module / "target").glob(f"{module}-*.jar"))
            if len(jars) != 1:
                raise RuntimeError(f"Expected one packaged {module} JAR. Run Maven clean verify.")
            processes[name] = start(stack, directory, name, [java, "-jar", str(jars[0]), "--spring.profiles.active=dev",
                                    f"--server.address={LOOPBACK}", f"--server.port={self.ports[name]}"], environment)
        for name, process in processes.items():
            eventually(lambda: self.healthy(name, process), f"{name} health", timeout=45)

    def url(self, service, path):
        return f"http://{LOOPBACK}:{self.ports[service]}{path}"

    def healthy(self, name, process):
        if process.poll() is not None:
            raise RuntimeError(f"{name} exited with code {process.returncode}")
        try:
            code, _, data = self.request(name, "/actuator/health", timeout=1)
            return code == 200 and data.get("status") == "UP"
        except OSError:
            return False

    def request(self, service, path, *, method="GET", body=None, user=None, role=None, headers=None, timeout=20):
        request_headers = dict(headers or {})
        if user:
            request_headers.update({"X-Dev-User": user, "X-Dev-Roles": role})
        data = None if body is None else json.dumps(body).encode()
        if data is not None:
            request_headers["Content-Type"] = "application/json"
        req = Request(self.url(service, path), data=data, headers=request_headers, method=method)
        try:
            response = OPENER.open(req, timeout=timeout)
        except HTTPError as error:
            response = error
        with response:
            raw = response.read()
            parsed = json.loads(raw) if raw and response.headers.get_content_type().endswith("json") else raw
            return response.status, response.headers, parsed

    def redis_command(self, *args, check=True):
        return subprocess.run(("redis-cli", "-h", LOOPBACK, "-p", str(self.redis_port), "--raw", *args),
                              check=check, capture_output=True, text=True, timeout=5).stdout.strip()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--integration-only", action="store_true", help="Run Maven unit and integration tests only")
    mode.add_argument("--system-only", action="store_true", help="Run system tests using previously packaged service JARs")
    args = parser.parse_args()
    tools = ["initdb", "pg_ctl", "createdb"]
    if not args.system_only:
        tools.append("mvn")
    if not args.integration_only:
        tools.extend(("redis-server", "redis-cli"))
        from system_flows import SystemFlows

    missing = [tool for tool in tools if not shutil.which(tool)]
    if missing:
        parser.error("Missing executable(s): " + ", ".join(missing))

    with tempfile.TemporaryDirectory(prefix="aasana-test-") as temporary, ExitStack() as stack:
        directory = Path(temporary)
        try:
            if not args.system_only:
                with ExitStack() as integration:
                    db_port = postgres(integration, directory / "integration")
                    command("mvn", "-B", "clean", "verify", "-Daasana.requirePostgresIT=true",
                            cwd=BACKEND, env=os.environ | environment_for_postgres(db_port), timeout=300)
            if not args.integration_only:
                db_port = postgres(stack, directory / "system")
                SystemFlows.backend = Backend(stack, directory, db_port)
                result = unittest.TextTestRunner(verbosity=2).run(unittest.defaultTestLoader.loadTestsFromTestCase(SystemFlows))
                if not result.wasSuccessful():
                    raise RuntimeError("The system tests failed.")
        except Exception:
            for log in sorted(directory.rglob("*.log")):
                print(f"\n--- {log.name} ---", flush=True)
                print("\n".join(log.read_text(errors="replace").splitlines()[-20:]), flush=True)
            raise


if __name__ == "__main__":
    main()
