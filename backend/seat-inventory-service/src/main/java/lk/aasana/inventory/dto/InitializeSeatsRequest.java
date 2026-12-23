package lk.aasana.inventory.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

public record InitializeSeatsRequest(@NotNull @Size(min = 1, max = 5000) List<@NotNull @Valid SeatInput> seats) {
    public record SeatInput(
            @NotBlank @Size(max = 40) String sectionCode,
            @NotBlank @Size(max = 40) String rowLabel,
            @Positive int seatNumber,
            @NotNull @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal price) {
    }
}
