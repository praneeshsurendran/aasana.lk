package lk.aasana.booking.service;

import lk.aasana.booking.client.InventoryRejectedException;
import lk.aasana.booking.client.InventoryUnavailableException;
import lk.aasana.booking.client.SeatInventoryClient;
import lk.aasana.booking.client.SeatInventoryClient.Batch;
import lk.aasana.booking.client.SeatInventoryClient.BatchStatus;
import lk.aasana.booking.client.SeatInventoryClient.Caller;
import lk.aasana.booking.client.SeatInventoryClient.Hold;
import lk.aasana.booking.client.SeatInventoryClient.HoldState;
import lk.aasana.booking.client.SeatInventoryClient.Receipt;
import lk.aasana.booking.client.SeatInventoryClient.SeatRequest;
import lk.aasana.booking.dto.BookingPage;
import lk.aasana.booking.dto.BookingRequest;
import lk.aasana.booking.dto.BookingResponse;
import lk.aasana.booking.entity.BookingStatus;
import lk.aasana.booking.idempotency.IdempotencyStore;
import lk.aasana.booking.idempotency.IdempotencyStore.Key;
import lk.aasana.booking.service.BookingLedger.Attempt;
import lk.aasana.booking.service.BookingLedger.Checkout;
import lk.aasana.common.exception.DomainExceptions.ConflictException;
import lk.aasana.common.exception.DomainExceptions.InvalidRequestException;
import lk.aasana.common.exception.DomainExceptions.ResourceNotFoundException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class BookingService {
    private static final Logger LOGGER = LoggerFactory.getLogger(BookingService.class);
    private final BookingLedger ledger;
    private final IdempotencyStore idempotency;
    private final SeatInventoryClient inventory;

    public BookingService(BookingLedger ledger, IdempotencyStore idempotency, SeatInventoryClient inventory) {
        this.ledger = ledger;
        this.idempotency = idempotency;
        this.inventory = inventory;
    }

    public BookingResponse checkout(UUID keyId, BookingRequest request, Caller caller) {
        List<UUID> seats = request.seatIds().stream().distinct().sorted().toList();
        if (seats.size() != request.seatIds().size()) {
            throw new InvalidRequestException("A booking must contain distinct seats.");
        }
        boolean adopt = request.holds() != null;
        List<Hold> holds = adopt ? suppliedHolds(request, seats)
                : seats.stream().map(seat -> new Hold(seat, UUID.randomUUID())).toList();
        Batch batch = new Batch(request.eventId(), holds);
        String signature = signature(request.eventId(), seats);
        if (adopt) {
            signature += ":holds:" + holds.stream().map(hold -> hold.seatId() + "=" + hold.holdId())
                    .collect(Collectors.joining(","));
        }
        Key key = new Key(keyId, caller.attendeeId(), signature);
        return idempotency.findCached(key).orElseGet(() -> checkoutUncached(key, batch, adopt, caller));
    }

    private static List<Hold> suppliedHolds(BookingRequest request, List<UUID> seats) {
        List<Hold> holds = request.holds().stream()
                .map(hold -> new Hold(hold.seatId(), hold.holdId()))
                .sorted(Comparator.comparing(Hold::seatId)).toList();
        if (!seats.equals(holds.stream().map(Hold::seatId).toList())
                || holds.stream().map(Hold::holdId).distinct().count() != holds.size()) {
            throw new InvalidRequestException("Provide one distinct hold for each selected seat.");
        }
        return holds;
    }

    public BookingResponse get(UUID id, String attendeeId, boolean admin) {
        BookingResponse response = ledger.get(id).response();
        if (!admin && !response.attendeeId().equals(attendeeId)) {
            throw new ResourceNotFoundException("Booking was not found.");
        }
        return response;
    }

    public BookingPage list(String attendeeId, int page, int size) {
        return ledger.list(attendeeId, page, size);
    }

    private BookingResponse checkoutUncached(Key key, Batch batch, boolean adopt, Caller caller) {
        Checkout booking = ledger.findByKey(key.id()).orElseGet(() -> startCheckout(key, batch, adopt, caller));
        if (!key.equals(keyOf(booking))) {
            throw new ConflictException("This idempotency key is already bound to a different checkout.");
        }
        if (booking.response().status() != BookingStatus.PENDING) {
            idempotency.cacheResult(key, booking.response());
            return booking.response();
        }
        UUID id = booking.response().id();
        return ledger.claim(id).map(attempt -> execute(attempt, caller)).orElseGet(() -> ledger.get(id).response());
    }

    private Checkout startCheckout(Key key, Batch batch, boolean adopt, Caller caller) {
        Map<UUID, Receipt> active = new HashMap<>();
        if (adopt) {
            try {
                List<Receipt> receipts = inventory.activeHolds(batch, caller);
                receipts.forEach(receipt -> active.put(receipt.seatId(), receipt));
                if (receipts.size() != batch.holds().size() || batch.holds().stream()
                        .anyMatch(hold -> !validActiveReceipt(seatRequest(batch, hold), active.get(hold.seatId())))) {
                    throw new InventoryUnavailableException("Inventory returned an invalid hold receipt.");
                }
            } catch (InventoryRejectedException rejection) {
                // A concurrent request using this key may already have confirmed the holds.
                return ledger.findByKey(key.id()).orElseThrow(() ->
                        new ConflictException("One or more seat holds are unavailable. Choose your seats again."));
            } catch (InventoryUnavailableException | CallNotPermittedException exception) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                        "Could not verify the seat holds. Retry this checkout.", exception);
            }
        }
        return ledger.create(idempotency.reserve(key), key, batch, active, caller.correlationId());
    }

    private BookingResponse execute(Attempt attempt, Caller caller) {
        Checkout booking = attempt.checkout();
        UUID id = booking.response().id();
        try {
            if (booking.confirmationDeadline() == null && !holdAndPrepare(attempt, caller)) {
                return ledger.get(id).response();
            }
            List<Receipt> receipts = inventory.confirm(booking.batch(), caller);
            requireConfirmedBatch(booking.batch(), receipts);
            return complete(attempt, BookingStatus.CONFIRMED, null).orElseGet(() -> ledger.get(id).response());
        } catch (InventoryRejectedException rejection) {
            String code = rejection.status() == 404 ? "SEAT_NOT_FOUND" : "SEAT_UNAVAILABLE";
            Optional<BookingResponse> failed = complete(attempt, BookingStatus.FAILED, code);
            if (failed.isPresent()) {
                releaseHolds(booking.batch(), caller);
            }
            return failed.orElseGet(() -> ledger.get(id).response());
        } catch (InventoryUnavailableException | CallNotPermittedException exception) {
            LOGGER.warn("Inventory response is pending for booking {} ({})", id, exception.getClass().getSimpleName());
            return ledger.get(id).response();
        } finally {
            releaseAttempt(attempt);
        }
    }

    private boolean holdAndPrepare(Attempt attempt, Caller caller) {
        Checkout booking = attempt.checkout();
        Map<UUID, Receipt> receipts = new HashMap<>();
        for (Hold hold : booking.batch().holds()) {
            SeatRequest request = seatRequest(booking.batch(), hold);
            Receipt received = inventory.hold(request, caller);
            if (!validActiveReceipt(request, received)) {
                throw new InventoryUnavailableException("Inventory returned an invalid hold receipt.");
            }
            receipts.put(hold.seatId(), received);
        }
        return ledger.prepare(booking.response().id(), attempt.token(), receipts);
    }

    private void requireConfirmedBatch(Batch batch, List<Receipt> receipts) {
        Map<UUID, Receipt> bySeat = new HashMap<>();
        receipts.forEach(receipt -> bySeat.put(receipt.seatId(), receipt));
        if (receipts.size() != batch.holds().size() || batch.holds().stream()
                .anyMatch(hold -> !matches(seatRequest(batch, hold), bySeat.get(hold.seatId()), HoldState.CONFIRMED))) {
            throw new InventoryUnavailableException("Inventory returned an invalid confirmation receipt.");
        }
    }

    private static boolean validActiveReceipt(SeatRequest request, Receipt receipt) {
        return matches(request, receipt, HoldState.ACTIVE) && receipt.seatLabel() != null
                && receipt.unitPrice() != null && receipt.unitPrice().signum() >= 0 && receipt.expiresAt() != null;
    }

    private static boolean matches(SeatRequest request, Receipt receipt, HoldState expected) {
        return receipt != null && request.seatId().equals(receipt.seatId()) && request.eventId().equals(receipt.eventId())
                && request.holdId().equals(receipt.holdId()) && expected == receipt.status();
    }

    private void releaseHolds(Batch booking, Caller caller) {
        for (Hold hold : booking.holds()) {
            try {
                inventory.release(seatRequest(booking, hold), caller);
            } catch (InventoryRejectedException ignored) {
                // The hold may never have existed, or may already be expired.
            } catch (InventoryUnavailableException | CallNotPermittedException exception) {
                LOGGER.warn("Could not release hold {} immediately ({})", hold.holdId(), exception.getClass().getSimpleName());
            }
        }
    }

    public void reconcilePending() {
        boolean canInspect = inventory.supportsRecovery();
        for (UUID id : ledger.recoveryCandidates(canInspect)) {
            ledger.claim(id).ifPresent(this::reconcile);
        }
    }

    private void reconcile(Attempt attempt) {
        Checkout booking = attempt.checkout();
        try {
            if (booking.confirmationDeadline() == null) {
                complete(attempt, BookingStatus.FAILED, "CHECKOUT_EXPIRED");
                return;
            }
            BatchStatus status = inventory.inspect(booking.batch(), booking.response().attendeeId(), booking.correlationId());
            if (status == BatchStatus.CONFIRMED) {
                complete(attempt, BookingStatus.CONFIRMED, null);
            } else if (status == BatchStatus.UNAVAILABLE) {
                complete(attempt, BookingStatus.FAILED, "HOLD_EXPIRED");
            }
        } catch (InventoryUnavailableException | InventoryRejectedException | CallNotPermittedException exception) {
            LOGGER.warn("Could not reconcile booking {} ({})", booking.response().id(), exception.getClass().getSimpleName());
        } finally {
            releaseAttempt(attempt);
        }
    }

    private Optional<BookingResponse> complete(Attempt attempt, BookingStatus status, String failureCode) {
        return ledger.finish(attempt.checkout().response().id(), attempt.token(), status, failureCode)
                .map(result -> {
                    idempotency.cacheResult(keyOf(result), result.response());
                    return result.response();
                });
    }

    private void releaseAttempt(Attempt attempt) {
        try {
            ledger.releaseAttempt(attempt.checkout().response().id(), attempt.token());
        } catch (DataAccessException exception) {
            LOGGER.warn("Could not clear the checkout lease for booking {}", attempt.checkout().response().id());
        }
    }

    private static SeatRequest seatRequest(Batch batch, Hold hold) {
        return new SeatRequest(batch.eventId(), hold.seatId(), hold.holdId());
    }

    private static Key keyOf(Checkout booking) {
        String signature = booking.requestSignature() != null ? booking.requestSignature()
                : signature(booking.batch().eventId(), booking.batch().holds().stream().map(Hold::seatId).toList());
        return new Key(booking.key(), booking.response().attendeeId(), signature);
    }

    private static String signature(UUID eventId, List<UUID> seats) {
        return eventId + ":" + seats.stream().sorted().map(UUID::toString).collect(Collectors.joining(","));
    }
}
