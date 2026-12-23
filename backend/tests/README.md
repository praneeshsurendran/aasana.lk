# aasana.lk backend tests

Run these commands from `backend/` using Java 21 and Maven.

| Suite | Command | Dependencies |
| --- | --- | --- |
| Unit | `mvn clean test` | JUnit and Mockito |
| Unit and integration | `python3 tests/verify.py --integration-only` | Python 3.10+ and PostgreSQL binaries on `PATH` |
| Full verification | `python3 tests/verify.py` | PostgreSQL, Redis executables, and the Python packages below |
| System only | `python3 tests/verify.py --system-only` | The packages above and the five service JARs from a prior build |

Install the system test dependency in a virtual environment.

```sh
python3 -m venv .venv
. .venv/bin/activate
python -m pip install -r tests/requirements.txt
python tests/verify.py
```

The native runner starts fresh PostgreSQL databases for the integration and system suites. Make `initdb`, `pg_ctl`, `createdb`, `redis-server`, and `redis-cli` available on `PATH`. It uses dummy credentials and loopback endpoints for the Moto AWS emulator. System tests launch the five Maven-packaged services and exercise their HTTP APIs, booking delivery through EventBridge and SQS, and SQS dead-letter replay. Deployment permissions and live AWS service behavior require separate verification.

For direct Maven runs, `mvn verify` runs unit tests with Surefire and integration tests with Failsafe. Database integration tests use dedicated test URLs when supplied, with PostgreSQL Testcontainers as a fallback. Add `-Daasana.requirePostgresIT=true` to fail if neither is available. The native runner supplies this flag and manages the test URLs automatically.

Reports are under each module's `target/surefire-reports` and `target/failsafe-reports`. System test results are printed to the terminal. On failure the runner prints the tail of each service log before shutting down its local fixtures.
