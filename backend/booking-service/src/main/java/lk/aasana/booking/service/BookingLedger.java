package lk.aasana.booking.service;

import lk.aasana.booking.client.SeatInventoryClient.Batch;
import lk.aasana.booking.client.SeatInventoryClient.Hold;
import lk.aasana.booking.client.SeatInventoryClient.Receipt;
import lk.aasana.booking.dto.BookingPage;
import lk.aasana.booking.dto.BookingResponse;
import lk.aasana.booking.entity.Booking;
import lk.aasana.booking.entity.BookingStatus;
import lk.aasana.booking.idempotency.IdempotencyStore.Key;
import lk.aasana.booking.mapper.BookingMapper;
import lk.aasana.booking.messaging.BookingOutbox;
import lk.aasana.booking.repository.BookingRepository;
import lk.aasana.common.events.BookingConfirmedEvent;
import lk.aasana.common.events.BookingFailedEvent;
import lk.aasana.common.exception.DomainExceptions.ConflictException;
import lk.aasana.common.exception.DomainExceptions.InvalidRequestException;
import lk.aasana.common.exception.DomainExceptions.ResourceNotFoundException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class BookingLedger {
    private final BookingRepository bookings;
    private final JdbcTemplate jdbc;
    private final BookingMapper mapper;
    private final BookingOutbox outbox;
    private final Clock clock;

    public BookingLedger(BookingRepository bookings, JdbcTemplate jdbc, BookingMapper mapper,
                         BookingOutbox outbox, Clock clock) {
        this.bookings = bookings;
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.outbox = outbox;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Optional<Checkout> findByKey(UUID key) {
        return bookings.findByKey(key).map(this::snapshot);
    }

    @Transactional(readOnly = true)
    public Checkout get(UUID id) {
        return snapshot(bookings.findDetails(id).orElseThrow(() -> new ResourceNotFoundException("Booking was not found.")));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public BookingPage list(String attendeeId, int page, int size) {
        var request = PageRequest.of(page, size, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
        if (request.getOffset() > Integer.MAX_VALUE) {
            throw new InvalidRequestException("The requested page offset is too large.");
        }
        var ids = bookings.findAttendeeBookingIds(attendeeId, request);
        if (ids.isEmpty()) {
            return new BookingPage(List.of(), page, size, ids.getTotalElements(), ids.getTotalPages());
        }
        Map<UUID, Booking> details = bookings.findAllDetails(ids.getContent()).stream()
                .collect(Collectors.toMap(Booking::getId, Function.identity()));
        var content = ids.getContent().stream().map(id -> mapper.toResponse(details.get(id))).toList();
        return new BookingPage(content, page, size, ids.getTotalElements(), ids.getTotalPages());
    }

    @Transactional
    public Checkout create(UUID id, Key key, Batch batch, Map<UUID, Receipt> active, String correlationId) {
        Instant deadline = deadline(active).orElse(null);
        int inserted = jdbc.update("""
                INSERT INTO bookings (id, idempotency_key, attendee_id, event_id, correlation_id, status,
                    total_amount, created_at, request_signature, confirmation_deadline)
                VALUES (?, ?, ?, ?, ?, 'PENDING', ?, ?, ?, ?)
                ON CONFLICT (idempotency_key) DO NOTHING
                """, id, key.id(), key.attendeeId(), batch.eventId(), correlationId, total(active),
                clock.instant().atOffset(ZoneOffset.UTC), key.signature(),
                deadline == null ? null : deadline.atOffset(ZoneOffset.UTC));
        if (inserted == 1) {
            for (Hold hold : batch.holds()) {
                Receipt receipt = active.get(hold.seatId());
                int added = jdbc.update("""
                        INSERT INTO booking_seats (id, booking_id, seat_id, seat_label, unit_price)
                        VALUES (?, ?, ?, ?, ?) ON CONFLICT (id) DO NOTHING
                        """, hold.holdId(), id, hold.seatId(),
                        receipt == null ? null : receipt.seatLabel(), receipt == null ? null : receipt.unitPrice());
                if (added == 0) {
                    throw new ConflictException("A seat hold is already assigned to another checkout.");
                }
            }
        }
        return bookings.findByKey(key.id()).map(this::snapshot).orElseThrow();
    }

    @Transactional
    public Optional<Attempt> claim(UUID id) {
        UUID token = UUID.randomUUID();
        int claimed = jdbc.update("""
                UPDATE bookings SET attempt_token = ?, attempt_until = clock_timestamp() + interval '2 minutes'
                WHERE id = ? AND status = 'PENDING' AND (attempt_until IS NULL OR attempt_until <= clock_timestamp())
                """, token, id);
        return claimed == 1 ? Optional.of(new Attempt(token, get(id))) : Optional.empty();
    }

    @Transactional
    public boolean prepare(UUID id, UUID token, Map<UUID, Receipt> receipts) {
        Booking booking = currentAttempt(id, token);
        if (booking == null) {
            return false;
        }
        booking.getSeats().forEach(seat -> {
            Receipt receipt = receipts.get(seat.getSeatId());
            seat.price(receipt.seatLabel(), receipt.unitPrice());
        });
        booking.prepare(total(receipts), deadline(receipts).orElseThrow());
        return true;
    }

    @Transactional
    public Optional<Checkout> finish(UUID id, UUID token, BookingStatus outcome, String failureCode) {
        Booking booking = currentAttempt(id, token);
        if (booking == null) {
            return Optional.empty();
        }
        Instant now = clock.instant();
        booking.complete(outcome, failureCode, now);

        UUID messageId = UUID.randomUUID();
        Object event = outcome == BookingStatus.CONFIRMED
                ? new BookingConfirmedEvent(messageId, id, booking.getEventId(), booking.getAttendeeId(),
                        booking.getSeats().stream().map(seat -> new BookingConfirmedEvent.Seat(
                                seat.getSeatId(), seat.getSeatLabel(), seat.getUnitPrice())).toList(),
                        booking.getTotalAmount(), booking.getCorrelationId(), now)
                : new BookingFailedEvent(messageId, id, booking.getEventId(), booking.getAttendeeId(),
                        failureCode, booking.getCorrelationId(), now);
        outbox.enqueue(messageId, id, booking.getCorrelationId(), now, event);
        return Optional.of(snapshot(booking));
    }

    public void releaseAttempt(UUID id, UUID token) {
        jdbc.update("""
                UPDATE bookings SET attempt_token = NULL, attempt_until = NULL,
                    reconcile_after = clock_timestamp() + interval '15 seconds'
                WHERE id = ? AND attempt_token = ?
                """, id, token);
    }

    public List<UUID> recoveryCandidates(boolean canInspect) {
        return jdbc.query("""
                SELECT id FROM bookings
                WHERE status = 'PENDING' AND reconcile_after <= now()
                    AND (attempt_until IS NULL OR attempt_until <= now())
                    AND ((? AND confirmation_deadline IS NOT NULL)
                        OR (confirmation_deadline IS NULL AND created_at < now() - interval '10 minutes'))
                ORDER BY reconcile_after LIMIT 10
                """, (row, index) -> row.getObject(1, UUID.class), canInspect);
    }

    private Booking currentAttempt(UUID id, UUID token) {
        return bookings.findForUpdate(id).filter(booking ->
                booking.getStatus() == BookingStatus.PENDING && token.equals(booking.getAttemptToken())).orElse(null);
    }

    private static Optional<Instant> deadline(Map<UUID, Receipt> receipts) {
        return receipts.values().stream().map(Receipt::expiresAt).min(Instant::compareTo);
    }

    private static BigDecimal total(Map<UUID, Receipt> receipts) {
        return receipts.values().stream().map(Receipt::unitPrice).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private Checkout snapshot(Booking booking) {
        List<Hold> holds = booking.getSeats().stream().map(seat -> new Hold(seat.getSeatId(), seat.getId())).toList();
        return new Checkout(mapper.toResponse(booking), booking.getIdempotencyKey(),
                booking.getCorrelationId(), booking.getConfirmationDeadline(), new Batch(booking.getEventId(), holds),
                booking.getRequestSignature());
    }

    public record Checkout(BookingResponse response, UUID key, String correlationId, Instant confirmationDeadline,
                           Batch batch, String requestSignature) {
    }

    public record Attempt(UUID token, Checkout checkout) {
    }
}
