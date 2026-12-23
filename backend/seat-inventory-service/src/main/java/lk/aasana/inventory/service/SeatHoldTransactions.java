package lk.aasana.inventory.service;

import lk.aasana.common.exception.DomainExceptions.ConflictException;
import lk.aasana.common.exception.DomainExceptions.ResourceNotFoundException;
import lk.aasana.common.exception.DomainExceptions.SeatAlreadyTakenException;
import lk.aasana.inventory.dto.BatchSeatRequest.Status;
import lk.aasana.inventory.dto.HoldResponse;
import lk.aasana.inventory.dto.SeatHoldRequest;
import lk.aasana.inventory.entity.HoldStatus;
import lk.aasana.inventory.entity.Seat;
import lk.aasana.inventory.entity.SeatHold;
import lk.aasana.inventory.entity.SeatStatus;
import lk.aasana.inventory.lock.DynamoDbSeatLockManager.Lease;
import lk.aasana.inventory.mapper.SeatMapper;
import lk.aasana.inventory.repository.SeatHoldRepository;
import lk.aasana.inventory.repository.SeatRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Service
public class SeatHoldTransactions {
    private final SeatRepository seats;
    private final SeatHoldRepository holds;
    private final SeatMapper mapper;
    private final Clock clock;

    public SeatHoldTransactions(SeatRepository seats, SeatHoldRepository holds, SeatMapper mapper, Clock clock) {
        this.seats = seats;
        this.holds = holds;
        this.mapper = mapper;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Optional<HoldResponse> replay(SeatHoldRequest request, String userId) {
        return holds.findDetailsById(request.holdId()).map(hold -> replay(hold, request, userId));
    }

    @Transactional
    public HoldResponse place(SeatHoldRequest request, String userId, Lease lease) {
        Seat seat = lockSeat(request);
        Instant now = clock.instant();
        if (!lease.expiresAt().isAfter(now)) {
            throw new ConflictException("The seat lock expired before the hold could be created.");
        }

        if (holds.existsById(request.holdId())) {
            throw new ConflictException("This hold ID has already been used.");
        }

        if (seat.getStatus() == SeatStatus.HELD) {
            SeatHold active = holds.findBySeatIdAndStatus(seat.getId(), HoldStatus.ACTIVE)
                    .orElseThrow(() -> new IllegalStateException("A held seat must have an active hold."));
            if (active.getExpiresAt().isAfter(now)) {
                throw new SeatAlreadyTakenException();
            }
            active.finish(HoldStatus.EXPIRED);
            transition(seat, SeatStatus.HELD, SeatStatus.AVAILABLE);
        }

        transition(seat, SeatStatus.AVAILABLE, SeatStatus.HELD);
        int inserted = holds.insertActive(request.holdId(), seat.getId(), userId, lease.expiresAt(),
                lease.acquiredAt(), lease.token());
        if (inserted != 1) {
            throw new ConflictException("This hold ID has already been used.");
        }
        return new HoldResponse(request.holdId(), seat.getEventId(), seat.getId(), seat.getLabel(), seat.getPrice(),
                lease.expiresAt(), HoldStatus.ACTIVE);
    }

    @Transactional
    public Completion finish(SeatHoldRequest request, String userId, HoldStatus desiredStatus) {
        Seat seat = lockSeat(request);
        SeatHold hold = holds.findDetailsById(request.holdId())
                .filter(candidate -> matchesSeat(candidate, request))
                .orElseThrow(() -> new ResourceNotFoundException("The hold was not found for this seat."));
        if (!hold.getUserId().equals(userId)) {
            throw new AccessDeniedException("The hold belongs to another attendee.");
        }
        if (hold.getStatus() == desiredStatus
                || (desiredStatus == HoldStatus.RELEASED && hold.getStatus() == HoldStatus.EXPIRED)) {
            return completion(hold);
        }
        if (hold.getStatus() != HoldStatus.ACTIVE) {
            throw new ConflictException("This seat hold is already " + hold.getStatus().name().toLowerCase(Locale.ROOT) + ".");
        }

        boolean expired = !hold.getExpiresAt().isAfter(clock.instant());
        boolean confirming = desiredStatus == HoldStatus.CONFIRMED;
        if (confirming && expired) {
            throw new ConflictException("The seat hold has expired.");
        }

        transition(seat, SeatStatus.HELD, confirming ? SeatStatus.BOOKED : SeatStatus.AVAILABLE);
        hold.finish(expired ? HoldStatus.EXPIRED : desiredStatus);
        return completion(hold);
    }

    @Transactional
    public List<Completion> confirmBatch(List<SeatHoldRequest> orderedRequests, String userId) {
        return orderedRequests.stream().map(request -> finish(request, userId, HoldStatus.CONFIRMED)).toList();
    }

    @Transactional
    public Status bookingStatus(List<SeatHoldRequest> orderedRequests, String userId) {
        // Use the same lock order as confirmation so recovery sees its committed outcome.
        orderedRequests.forEach(this::lockSeat);
        boolean active = false;
        Instant now = clock.instant();
        for (SeatHoldRequest request : orderedRequests) {
            SeatHold hold = holds.findDetailsById(request.holdId())
                    .filter(found -> matchesSeat(found, request) && found.getUserId().equals(userId))
                    .orElse(null);
            if (hold == null || (hold.getStatus() != HoldStatus.CONFIRMED
                    && (hold.getStatus() != HoldStatus.ACTIVE || !hold.getExpiresAt().isAfter(now)))) {
                return Status.UNAVAILABLE;
            }
            active |= hold.getStatus() == HoldStatus.ACTIVE;
        }
        return active ? Status.ACTIVE : Status.CONFIRMED;
    }

    private HoldResponse replay(SeatHold hold, SeatHoldRequest request, String userId) {
        if (!matchesSeat(hold, request) || !hold.getUserId().equals(userId)) {
            throw new ConflictException("This hold ID has already been used.");
        }
        if (hold.getStatus() == HoldStatus.CONFIRMED
                || (hold.getStatus() == HoldStatus.ACTIVE && hold.getExpiresAt().isAfter(clock.instant()))) {
            return mapper.toResponse(hold);
        }
        throw new ConflictException("This hold is closed or expired. Use a new hold ID.");
    }

    private Seat lockSeat(SeatHoldRequest request) {
        return seats.findForUpdate(request.eventId(), request.seatId())
                .orElseThrow(() -> new ResourceNotFoundException("The seat was not found for this event."));
    }

    private void transition(Seat seat, SeatStatus expected, SeatStatus next) {
        if (seats.transition(seat.getEventId(), seat.getId(), expected.name(), next.name()) != 1) {
            throw new SeatAlreadyTakenException();
        }
    }

    private static boolean matchesSeat(SeatHold hold, SeatHoldRequest request) {
        return hold.getSeat().getId().equals(request.seatId()) && hold.getSeat().getEventId().equals(request.eventId());
    }

    private Completion completion(SeatHold hold) {
        return new Completion(mapper.toResponse(hold), hold.getLeaseToken());
    }

    public record Completion(HoldResponse response, UUID leaseToken) {
    }
}
