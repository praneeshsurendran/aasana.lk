package lk.aasana.booking.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record EventSales(UUID eventId, String eventTitle, String zone, LocalDate from, LocalDate through,
                         Totals totals, PeakHour peakHour, PeakHour peakRevenueHour, List<Day> daily, List<Hour> hourly) {
    public record Totals(long bookings, long tickets, BigDecimal revenue) {
        public Totals plus(Totals other) {
            return new Totals(bookings + other.bookings, tickets + other.tickets, revenue.add(other.revenue));
        }
    }

    public record Day(LocalDate date, Totals totals) {}
    public record Hour(int hour, Totals totals) {}
    public record PeakHour(LocalDate date, int hour, Totals totals) {}
}
