package lk.aasana.inventory.repository;

import lk.aasana.inventory.entity.Seat;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SeatRepository extends JpaRepository<Seat, UUID> {
    interface SeatAvailability {
        UUID getId();
        UUID getEventId();
        String getSectionCode();
        String getRowLabel();
        int getSeatNumber();
        BigDecimal getPrice();
        String getStatus();
    }

    boolean existsByIdAndEventId(UUID id, UUID eventId);

    @Query(value = """
            SELECT seat.id, seat.event_id AS "eventId", seat.section_code AS "sectionCode",
                   seat.row_label AS "rowLabel", seat.seat_number AS "seatNumber", seat.price,
                   CASE WHEN seat.status = 'HELD' AND (hold.id IS NULL OR hold.expires_at <= :now)
                        THEN 'AVAILABLE' ELSE seat.status END AS status
            FROM seats seat
            LEFT JOIN seat_holds hold ON hold.seat_id = seat.id AND hold.status = 'ACTIVE'
            WHERE seat.event_id = :eventId
            ORDER BY seat.section_code, seat.row_label, seat.seat_number
            """, nativeQuery = true)
    List<SeatAvailability> findAvailability(@Param("eventId") UUID eventId, @Param("now") Instant now);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select seat from Seat seat where seat.id = :seatId and seat.eventId = :eventId")
    Optional<Seat> findForUpdate(@Param("eventId") UUID eventId, @Param("seatId") UUID seatId);

    @Modifying
    @Query(value = """
            UPDATE seats SET status = :next, version = version + 1
            WHERE id = :seatId AND event_id = :eventId AND status = :expected
            """, nativeQuery = true)
    int transition(@Param("eventId") UUID eventId, @Param("seatId") UUID seatId,
                   @Param("expected") String expected, @Param("next") String next);
}
