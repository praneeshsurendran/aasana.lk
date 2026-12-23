package lk.aasana.booking.dto;

import java.util.List;

public record BookingPage(List<BookingResponse> content, int page, int size, long totalElements, int totalPages) {
    public BookingPage {
        content = List.copyOf(content);
    }
}
