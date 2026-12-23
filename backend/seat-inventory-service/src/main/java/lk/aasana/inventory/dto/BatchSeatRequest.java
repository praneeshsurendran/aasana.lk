package lk.aasana.inventory.dto;

import lk.aasana.common.exception.DomainExceptions.InvalidRequestException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

public record BatchSeatRequest(@NotNull UUID eventId, @NotNull @Size(min = 1, max = 10) List<@NotNull @Valid Hold> holds) {
    public List<SeatHoldRequest> orderedRequests() {
        if (holds.stream().map(Hold::seatId).distinct().count() != holds.size()
                || holds.stream().map(Hold::holdId).distinct().count() != holds.size()) {
            throw new InvalidRequestException("A batch must contain distinct seats and holds.");
        }
        return holds.stream().sorted(Comparator.comparing(Hold::seatId))
                .map(hold -> new SeatHoldRequest(eventId, hold.seatId(), hold.holdId())).toList();
    }

    public record Hold(@NotNull UUID seatId, @NotNull UUID holdId) {
    }

    public record StatusRequest(@NotBlank @Size(max = 255) String attendeeId, @NotNull @Valid BatchSeatRequest booking) {
    }

    public enum Status {
        ACTIVE,
        CONFIRMED,
        UNAVAILABLE
    }
}
