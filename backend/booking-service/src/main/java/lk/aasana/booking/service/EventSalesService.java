package lk.aasana.booking.service;

import lk.aasana.booking.client.EventCatalogClient;
import lk.aasana.booking.dto.EventSales;
import lk.aasana.booking.dto.EventSales.Day;
import lk.aasana.booking.dto.EventSales.Hour;
import lk.aasana.booking.dto.EventSales.PeakHour;
import lk.aasana.booking.dto.EventSales.Totals;
import lk.aasana.common.exception.DomainExceptions.ResourceNotFoundException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;

@Service
public class EventSalesService {
    private static final ZoneId COLOMBO = ZoneId.of("Asia/Colombo");
    private static final Totals EMPTY = new Totals(0, 0, BigDecimal.ZERO);

    private final EventCatalogClient catalog;
    private final JdbcTemplate jdbc;
    private final Clock clock;

    public EventSalesService(EventCatalogClient catalog, JdbcTemplate jdbc, Clock clock) {
        this.catalog = catalog;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    public EventSales get(UUID eventId, String organizerId, int days) {
        var event = catalog.event(eventId);
        if (!organizerId.equals(event.organizerId())) {
            throw new ResourceNotFoundException("Event was not found.");
        }

        var now = clock.instant().atZone(COLOMBO);
        LocalDate through = now.toLocalDate();
        LocalDate from = through.minusDays(days - 1L);
        List<Bucket> rows = jdbc.query("""
                SELECT date_trunc('hour', booking.confirmed_at AT TIME ZONE 'Asia/Colombo') AS slot,
                    count(*) AS bookings, sum(seats.quantity) AS tickets, sum(booking.total_amount) AS revenue
                FROM bookings AS booking
                CROSS JOIN LATERAL (
                    SELECT count(*) AS quantity FROM booking_seats WHERE booking_id = booking.id
                ) AS seats
                WHERE booking.event_id = ? AND booking.status = 'CONFIRMED'
                    AND booking.confirmed_at >= ? AND booking.confirmed_at <= ?
                GROUP BY slot
                ORDER BY slot
                """, (row, index) -> new Bucket(row.getObject("slot", LocalDateTime.class),
                new Totals(row.getLong("bookings"), row.getLong("tickets"), row.getBigDecimal("revenue"))),
                eventId, from.atStartOfDay(COLOMBO).toOffsetDateTime(), now.toOffsetDateTime());

        Map<LocalDate, Totals> byDay = new HashMap<>();
        Map<Integer, Totals> byHour = new HashMap<>();
        for (Bucket row : rows) {
            byDay.merge(row.slot().toLocalDate(), row.totals(), Totals::plus);
            byHour.merge(row.slot().getHour(), row.totals(), Totals::plus);
        }
        Totals totals = byDay.values().stream().reduce(EMPTY, Totals::plus);
        PeakHour peak = peak(rows, Comparator.comparingLong((Bucket row) -> row.totals().tickets())
                .thenComparing(row -> row.totals().revenue()));
        PeakHour revenuePeak = peak(rows, Comparator.comparing((Bucket row) -> row.totals().revenue())
                .thenComparingLong(row -> row.totals().tickets()));
        List<Day> daily = from.datesUntil(through.plusDays(1))
                .map(date -> new Day(date, byDay.getOrDefault(date, EMPTY))).toList();
        List<Hour> hourly = IntStream.range(0, 24)
                .mapToObj(hour -> new Hour(hour, byHour.getOrDefault(hour, EMPTY))).toList();
        return new EventSales(eventId, event.title(), COLOMBO.getId(), from, through, totals, peak, revenuePeak, daily, hourly);
    }

    private static PeakHour peak(List<Bucket> rows, Comparator<Bucket> ranking) {
        return rows.stream().max(ranking.thenComparing(Bucket::slot, Comparator.reverseOrder()))
                .map(row -> new PeakHour(row.slot().toLocalDate(), row.slot().getHour(), row.totals()))
                .orElse(null);
    }

    private record Bucket(LocalDateTime slot, Totals totals) {}
}
