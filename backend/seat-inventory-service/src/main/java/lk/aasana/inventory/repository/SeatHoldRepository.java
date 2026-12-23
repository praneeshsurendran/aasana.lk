package lk.aasana.inventory.repository;

import lk.aasana.inventory.entity.HoldStatus;
import lk.aasana.inventory.entity.SeatHold;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface SeatHoldRepository extends JpaRepository<SeatHold, UUID> {
    @Query("select hold from SeatHold hold join fetch hold.seat where hold.id = :id")
    Optional<SeatHold> findDetailsById(@Param("id") UUID id);

    Optional<SeatHold> findBySeatIdAndStatus(UUID seatId, HoldStatus status);

    @Modifying(flushAutomatically = true)
    @Query(value = """
            INSERT INTO seat_holds (id, seat_id, user_id, expires_at, status, created_at, lease_token)
            VALUES (:id, :seatId, :userId, :expiresAt, 'ACTIVE', :createdAt, :leaseToken)
            ON CONFLICT (id) DO NOTHING
            """, nativeQuery = true)
    int insertActive(@Param("id") UUID id, @Param("seatId") UUID seatId, @Param("userId") String userId,
                     @Param("expiresAt") Instant expiresAt, @Param("createdAt") Instant createdAt,
                     @Param("leaseToken") UUID leaseToken);
}
