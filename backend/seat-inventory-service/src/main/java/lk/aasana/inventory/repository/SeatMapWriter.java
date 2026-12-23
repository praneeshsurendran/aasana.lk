package lk.aasana.inventory.repository;

import lk.aasana.inventory.dto.InitializeSeatsRequest.SeatInput;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Repository
public class SeatMapWriter {
    private final JdbcTemplate jdbc;

    public SeatMapWriter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(UUID eventId, List<SeatInput> seats) {
        List<SeatInput> orderedSeats = seats.stream()
                .map(seat -> new SeatInput(seat.sectionCode().strip(), seat.rowLabel().strip(),
                        seat.seatNumber(), seat.price()))
                .sorted(Comparator.comparing(SeatInput::sectionCode).thenComparing(SeatInput::rowLabel)
                        .thenComparingInt(SeatInput::seatNumber))
                .toList();
        jdbc.batchUpdate("""
                INSERT INTO seats (id, event_id, section_code, row_label, seat_number, price, status)
                VALUES (?, ?, ?, ?, ?, ?, 'AVAILABLE')
                """, orderedSeats, 500, (statement, seat) -> {
            statement.setObject(1, UUID.randomUUID());
            statement.setObject(2, eventId);
            statement.setString(3, seat.sectionCode());
            statement.setString(4, seat.rowLabel());
            statement.setInt(5, seat.seatNumber());
            statement.setBigDecimal(6, seat.price());
        });
    }
}
