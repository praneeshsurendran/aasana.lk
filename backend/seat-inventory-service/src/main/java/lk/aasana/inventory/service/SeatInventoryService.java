package lk.aasana.inventory.service;

import lk.aasana.common.exception.DomainExceptions.ConflictException;
import lk.aasana.common.exception.DomainExceptions.ResourceNotFoundException;
import lk.aasana.common.exception.DomainExceptions.SeatAlreadyTakenException;
import lk.aasana.inventory.dto.BatchSeatRequest;
import lk.aasana.inventory.dto.HoldResponse;
import lk.aasana.inventory.dto.InitializeSeatsRequest;
import lk.aasana.inventory.dto.InitializeSeatsResponse;
import lk.aasana.inventory.dto.SeatDto;
import lk.aasana.inventory.dto.SeatHoldRequest;
import lk.aasana.inventory.entity.HoldStatus;
import lk.aasana.inventory.lock.DynamoDbSeatLockManager;
import lk.aasana.inventory.lock.DynamoDbSeatLockManager.Lease;
import lk.aasana.inventory.mapper.SeatMapper;
import lk.aasana.inventory.repository.SeatMapWriter;
import lk.aasana.inventory.repository.SeatRepository;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

@Service
public class SeatInventoryService {
    private final SeatRepository seats;
    private final SeatMapWriter seatMapWriter;
    private final SeatHoldTransactions transactions;
    private final DynamoDbSeatLockManager locks;
    private final SeatMapper mapper;
    private final Clock clock;

    public SeatInventoryService(SeatRepository seats, SeatMapWriter seatMapWriter, SeatHoldTransactions transactions,
                                DynamoDbSeatLockManager locks, SeatMapper mapper, Clock clock) {
        this.seats = seats;
        this.seatMapWriter = seatMapWriter;
        this.transactions = transactions;
        this.locks = locks;
        this.mapper = mapper;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<SeatDto> list(UUID eventId) {
        return seats.findAvailability(eventId, clock.instant()).stream().map(mapper::toDto).toList();
    }

    @Transactional
    public InitializeSeatsResponse initialize(UUID eventId, InitializeSeatsRequest request) {
        try {
            seatMapWriter.insert(eventId, request.seats());
        } catch (DuplicateKeyException exception) {
            throw new ConflictException("The seat map contains a duplicate or already initialized seat.");
        }
        return new InitializeSeatsResponse(eventId, request.seats().size());
    }

    public HoldResponse hold(SeatHoldRequest request, String userId) {
        return transactions.replay(request, userId).orElseGet(() -> createHold(request, userId));
    }

    @Transactional(readOnly = true)
    public List<HoldResponse> activeHolds(BatchSeatRequest batch, String userId) {
        return batch.orderedRequests().stream()
                .map(request -> transactions.replay(request, userId)
                        .filter(hold -> hold.status() == HoldStatus.ACTIVE)
                        .orElseThrow(() -> new ConflictException("A requested seat hold is no longer active.")))
                .toList();
    }

    public HoldResponse confirm(SeatHoldRequest request, String userId) {
        return finish(request, userId, HoldStatus.CONFIRMED);
    }

    public List<HoldResponse> confirmBatch(BatchSeatRequest batch, String userId) {
        List<SeatHoldRequest> requests = batch.orderedRequests();
        List<SeatHoldTransactions.Completion> completions = transactions.confirmBatch(requests, userId);
        for (int index = 0; index < requests.size(); index++) {
            locks.release(requests.get(index), userId, completions.get(index).leaseToken());
        }
        return completions.stream().map(SeatHoldTransactions.Completion::response).toList();
    }

    public BatchSeatRequest.Status bookingStatus(BatchSeatRequest.StatusRequest request) {
        return transactions.bookingStatus(request.booking().orderedRequests(), request.attendeeId());
    }

    public HoldResponse release(SeatHoldRequest request, String userId) {
        return finish(request, userId, HoldStatus.RELEASED);
    }

    private HoldResponse createHold(SeatHoldRequest request, String userId) {
        if (!seats.existsByIdAndEventId(request.seatId(), request.eventId())) {
            throw new ResourceNotFoundException("The seat was not found for this event.");
        }

        Lease lease;
        try {
            lease = locks.acquire(request, userId);
        } catch (SeatAlreadyTakenException contention) {
            return transactions.replay(request, userId).orElseThrow(() -> contention);
        }

        try {
            return transactions.place(request, userId, lease);
        } catch (ConflictException | ResourceNotFoundException rejection) {
            // The domain rejection rolled back in PostgreSQL. The token protects any replacement lease.
            locks.release(request, userId, lease.token());
            throw rejection;
        }
    }

    private HoldResponse finish(SeatHoldRequest request, String userId, HoldStatus status) {
        SeatHoldTransactions.Completion completion = transactions.finish(request, userId, status);
        locks.release(request, userId, completion.leaseToken());
        return completion.response();
    }
}
