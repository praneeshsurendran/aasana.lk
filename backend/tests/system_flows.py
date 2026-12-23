"""Black-box scenarios against the five packaged services."""

from concurrent.futures import ThreadPoolExecutor
from threading import Barrier
import unittest
from uuid import uuid4

from verify import eventually


class SystemFlows(unittest.TestCase):
    def organizer(self, service, path, body, method="POST"):
        return self.backend.request(service, path, method=method, body=body, user="organizer", role="ORGANIZER")

    def admin(self, path, method="GET"):
        return self.backend.request("tickets", path, method=method, user="admin", role="ADMIN")

    def attendee(self, service, path, who, **kwargs):
        return self.backend.request(service, path, user=who, role="ATTENDEE", **kwargs)

    def assert_response(self, result, expected):
        status, _, payload = result
        self.assertEqual(expected, status, payload)
        return payload

    def event(self):
        venue = self.assert_response(self.organizer("catalog", "/api/venues",
                                      {"name": "System Hall", "city": "Colombo", "capacity": 100}), 201)
        event = {
            "venueId": venue["id"], "title": "System show", "description": "Live music",
            "eventDate": "2035-06-15T19:00:00Z", "status": "PUBLISHED",
            "ticketTiers": [{"name": "General", "price": 24.50, "sectionCode": "A"}],
        }
        created = self.assert_response(self.organizer("catalog", "/api/events", event), 201)
        return created["id"], event

    def available_seats(self, event_id, count):
        path = f"/api/events/{event_id}/seats"
        seats = [{"sectionCode": "A", "rowLabel": "R", "seatNumber": number, "price": 24.50}
                 for number in range(1, count + 1)]
        self.assert_response(self.organizer("inventory", path + "/initialize", {"seats": seats}), 201)
        return self.assert_response(self.backend.request("inventory", path), 200)

    def checkout(self, event_id, seat_ids, user, key, expected):
        return self.assert_response(self.attendee("booking", "/api/bookings", user, method="POST",
                                    body={"eventId": event_id, "seatIds": seat_ids},
                                    headers={"Idempotency-Key": key, "X-Correlation-Id": key}), expected)

    def test_booking_to_gate_with_eventbridge_and_idempotent_retry(self):
        event_id, _ = self.event()
        seats = [seat["id"] for seat in self.available_seats(event_id, 2)]
        key = str(uuid4())
        booking = self.checkout(event_id, seats, "booking-owner", key, 201)
        self.assertEqual("CONFIRMED", booking["status"])
        self.assertEqual(49, booking["totalAmount"])
        self.assertEqual(booking, self.checkout(event_id, list(reversed(seats)), "booking-owner", key, 201))

        booked = self.assert_response(self.backend.request("inventory", f"/api/events/{event_id}/seats"), 200)
        self.assertEqual(["BOOKED", "BOOKED"], [seat["status"] for seat in booked])
        self.assert_response(self.attendee("booking", f"/api/bookings/{booking['id']}", "another-attendee"), 404)

        def issued():
            result = self.assert_response(self.attendee("tickets", "/api/tickets/me", "booking-owner"), 200)
            return result["content"] if result["totalElements"] == 2 else None

        tickets = eventually(issued, "two tickets delivered through EventBridge and SQS")
        self.assertEqual(set(seats), {ticket["seatId"] for ticket in tickets})
        self.assertEqual({booking["id"]}, {ticket["bookingId"] for ticket in tickets})
        self.assertEqual(2, len({ticket["ticketCode"] for ticket in tickets}))
        ticket = tickets[0]
        status, headers, png = self.attendee("tickets", ticket["qrCodeUrl"], "booking-owner")
        self.assertEqual(200, status)
        self.assertEqual("image/png", headers.get_content_type())
        self.assertTrue(png.startswith(b"\x89PNG\r\n\x1a\n"))
        self.assert_response(self.attendee("tickets", ticket["qrCodeUrl"], "another-attendee"), 404)

        check_in = f"/api/tickets/{ticket['ticketCode']}/check-in"
        self.assert_response(self.attendee("tickets", check_in, "booking-owner", method="POST"), 403)
        result = self.assert_response(self.backend.request("tickets", check_in, method="POST",
                                     user="venue-staff", role="VENUE_STAFF"), 200)
        self.assertEqual("CHECKED_IN", result["status"])
        self.assert_response(self.backend.request("tickets", check_in, method="POST", user="venue-staff", role="VENUE_STAFF"), 409)
        audit = self.assert_response(self.admin(f"/api/audit/logs?aggregateId={booking['id']}"), 200)["content"]
        self.assertEqual(["BookingConfirmedEvent"], [record["eventType"] for record in audit])
        self.assertEqual(key, audit[0]["correlationId"])

    def test_auth_service_token_is_accepted_across_the_other_four_services(self):
        event_id, _ = self.event()
        seat = self.available_seats(event_id, 1)[0]
        credentials = {"email": f"{uuid4()}@example.com", "password": "system-test-password", "fullName": "Test Attendee"}
        registered = self.assert_response(self.backend.request("auth", "/api/auth/register", method="POST", body=credentials), 201)
        bearer = {"Authorization": "Bearer " + registered["accessToken"]}
        discovery = self.assert_response(self.backend.request("auth", "/.well-known/openid-configuration"), 200)
        self.assertEqual(self.backend.url("auth", ""), discovery["issuer"])
        self.assertEqual(self.backend.url("auth", "/.well-known/jwks.json"), discovery["jwks_uri"])

        profile = self.assert_response(self.backend.request("auth", "/api/users/me", headers=bearer), 200)
        self.assertEqual(registered["user"]["id"], profile["id"])
        self.assert_response(self.backend.request("catalog", "/api/venues", method="POST", body={
            "name": "Unauthorized Hall", "city": "Colombo", "capacity": 20
        }, headers=bearer | {"X-Dev-User": "spoofed-organizer", "X-Dev-Roles": "ORGANIZER"}), 403)
        booking = self.assert_response(self.backend.request("booking", "/api/bookings", method="POST",
            body={"eventId": event_id, "seatIds": [seat["id"]]},
            headers=bearer | {"Idempotency-Key": str(uuid4())}), 201)
        self.assertEqual(profile["id"], booking["attendeeId"])
        inventory = self.assert_response(self.backend.request("inventory", f"/api/events/{event_id}/seats"), 200)
        self.assertEqual("BOOKED", inventory[0]["status"])

        def issued():
            page = self.assert_response(self.backend.request("tickets", "/api/tickets/me", headers=bearer), 200)
            return page["content"]

        self.assertEqual(booking["id"], eventually(issued, "ticket visible to its JWT owner")[0]["bookingId"])

    def test_checkout_confirms_browser_holds_for_their_owner(self):
        event_id, _ = self.event()
        seats = self.available_seats(event_id, 2)
        credentials = {
            "email": f"{uuid4()}@example.com", "password": "system-test-password", "fullName": "Hold Owner",
        }
        owner = self.assert_response(self.backend.request("auth", "/api/auth/register", method="POST", body=credentials), 201)
        bearer = {"Authorization": "Bearer " + owner["accessToken"]}
        holds = [{"seatId": seat["id"], "holdId": str(uuid4())} for seat in seats]
        for hold in holds:
            held = self.assert_response(self.backend.request("inventory", "/api/seats/hold", method="POST",
                                        body={"eventId": event_id, **hold}, headers=bearer), 200)
            self.assertEqual(hold["holdId"], held["holdId"])
            self.assertEqual("ACTIVE", held["status"])

        payload = {"eventId": event_id, "seatIds": [hold["seatId"] for hold in holds], "holds": holds}
        self.assert_response(self.attendee("booking", "/api/bookings", "different-attendee", method="POST", body=payload,
                                          headers={"Idempotency-Key": str(uuid4())}), 409)
        key = str(uuid4())

        def checkout(input, booking_key, status):
            return self.assert_response(self.backend.request("booking", "/api/bookings", method="POST", body=input,
                                        headers=bearer | {"Idempotency-Key": booking_key}), status)

        confirmed = checkout(payload, key, 201)
        self.assertEqual("CONFIRMED", confirmed["status"])
        self.assertEqual(owner["user"]["id"], confirmed["attendeeId"])
        self.assertEqual(confirmed, checkout(payload | {"holds": holds[::-1]}, key, 201))
        checkout(payload, str(uuid4()), 409)
        checkout(payload | {"holds": holds[:1]}, str(uuid4()), 400)

        def issued():
            page = self.assert_response(self.backend.request("tickets", "/api/tickets/me", headers=bearer), 200)
            return [item for item in page["content"] if item["bookingId"] == confirmed["id"]]

        self.assertEqual(2, len(eventually(lambda: len(issued()) == 2 and issued(), "both selected tickets")))

    def test_organizer_sales_reports_confirmed_bookings_and_enforces_event_ownership(self):
        event_id, _ = self.event()
        seats = self.available_seats(event_id, 2)
        path = f"/api/bookings/events/{event_id}/sales?days=7"

        def sales(user, role="ORGANIZER"):
            return self.backend.request("booking", path, user=user, role=role)

        self.assert_response(self.backend.request("booking", path), 401)
        self.assert_response(sales("different-organizer"), 404)
        self.assert_response(sales("attendee", "ATTENDEE"), 403)
        self.assert_response(self.backend.request("booking", path.replace("days=7", "days=91"),
                                                  user="organizer", role="ORGANIZER"), 400)

        mine = self.assert_response(self.backend.request("catalog", "/api/events/mine?size=100",
                                                         user="organizer", role="ORGANIZER"), 200)
        self.assertIn(event_id, [event["id"] for event in mine["content"]])
        other = self.assert_response(self.backend.request("catalog", "/api/events/mine",
                                                          user="different-organizer", role="ORGANIZER"), 200)
        self.assertEqual([], other["content"])

        empty = self.assert_response(sales("organizer"), 200)
        self.assertIsNone(empty["peakHour"])
        self.assertEqual({"bookings": 0, "tickets": 0, "revenue": 0}, empty["totals"])

        confirmed = self.checkout(event_id, [seat["id"] for seat in seats], "buyer", str(uuid4()), 201)
        report = self.assert_response(sales("organizer"), 200)
        self.assertEqual("Asia/Colombo", report["zone"])
        self.assertEqual(7, len(report["daily"]))
        self.assertEqual(24, len(report["hourly"]))
        self.assertEqual({"bookings": 1, "tickets": 2, "revenue": confirmed["totalAmount"]}, report["totals"])
        self.assertEqual(report["totals"], report["peakHour"]["totals"])
        self.assertEqual(report["peakHour"], report["peakRevenueHour"])
        self.assertEqual(2, sum(hour["totals"]["tickets"] for hour in report["hourly"]))
        self.assertEqual(confirmed["totalAmount"], sum(day["totals"]["revenue"] for day in report["daily"]))

    def test_competing_checkouts_cannot_sell_the_same_seat(self):
        event_id, _ = self.event()
        seat_id = self.available_seats(event_id, 1)[0]["id"]
        barrier = Barrier(2, timeout=10)

        def book(user):
            barrier.wait()
            return self.attendee("booking", "/api/bookings", user, method="POST",
                                 body={"eventId": event_id, "seatIds": [seat_id]},
                                 headers={"Idempotency-Key": str(uuid4())})

        with ThreadPoolExecutor(max_workers=2) as pool:
            requests = [pool.submit(book, user) for user in ("racer-one", "racer-two")]
            statuses = [request.result(timeout=30) for request in requests]
        self.assertCountEqual([201, 409], [result[0] for result in statuses])
        winner = next(body for status, _, body in statuses if status == 201)
        loser = next(body for status, _, body in statuses if status == 409)
        self.assertEqual("SEAT_UNAVAILABLE", loser["failureCode"])
        eventually(lambda: self.assert_response(self.admin(f"/api/audit/logs?aggregateId={loser['id']}"), 200)["content"],
                   "failed checkout to be audited")

        def winner_tickets():
            page = self.assert_response(self.attendee("tickets", "/api/tickets/me", winner["attendeeId"]), 200)
            return page["content"]

        tickets = eventually(winner_tickets, "one ticket for the checkout winner")
        self.assertEqual([seat_id], [ticket["seatId"] for ticket in tickets])
        self.assertEqual([], self.assert_response(self.attendee("tickets", "/api/tickets/me", loser["attendeeId"]), 200)["content"])

    def test_catalog_populates_redis_and_evicts_after_an_update(self):
        event_id, original = self.event()
        key = f"event:{event_id}"
        path = f"/api/events/{event_id}"
        self.assertEqual("System show", self.assert_response(self.backend.request("catalog", path), 200)["title"])
        self.assertEqual("1", self.backend.redis_command("EXISTS", key))
        self.assertIn(int(self.backend.redis_command("TTL", key)), range(298, 331))
        self.assert_response(self.organizer("catalog", path, original | {"title": "Updated show"}, "PUT"), 200)
        self.assertEqual("0", self.backend.redis_command("EXISTS", key))
        self.assertEqual("Updated show", self.assert_response(self.backend.request("catalog", path), 200)["title"])
        self.assertIn("Updated show", self.backend.redis_command("GET", key))

    def test_poison_message_is_redriven_and_an_admin_can_replay_it(self):
        poison_body = "{malformed booking " + str(uuid4())
        self.backend.sqs.send_message(QueueUrl=self.backend.queue, MessageBody=poison_body)

        def dead_letter():
            page = self.assert_response(self.admin("/api/audit/dlq?status=PENDING"), 200)
            return next((item for item in page["content"] if item["payload"]["body"] == poison_body), None)

        item = eventually(dead_letter, "repeatedly rejected SQS message to reach the DLQ", timeout=55)
        path = f"/api/audit/dlq/{item['id']}/replay"
        self.assert_response(self.attendee("tickets", path, "booking-owner", method="POST"), 403)
        self.assert_response(self.admin(path, "POST"), 202)

        def replayed():
            page = self.assert_response(self.admin("/api/audit/dlq?status=REPLAYED"), 200)
            return next((row for row in page["content"] if row["id"] == item["id"]), None)

        self.assertEqual(poison_body, eventually(replayed, "the administrator replay to reach the source queue")["payload"]["body"])
        self.assert_response(self.admin(path, "POST"), 200)
