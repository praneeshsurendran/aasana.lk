package lk.aasana.booking.repository;

import lk.aasana.booking.entity.Booking;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BookingRepository extends JpaRepository<Booking, UUID> {
    @Query("select booking from Booking booking join fetch booking.seats where booking.id = :id")
    Optional<Booking> findDetails(UUID id);

    @Query("select booking from Booking booking join fetch booking.seats where booking.idempotencyKey = :key")
    Optional<Booking> findByKey(UUID key);

    @Query("select booking from Booking booking join fetch booking.seats where booking.id in :ids")
    List<Booking> findAllDetails(List<UUID> ids);

    @Query("select booking.id from Booking booking where booking.attendeeId = :attendeeId")
    Page<UUID> findAttendeeBookingIds(String attendeeId, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select booking from Booking booking where booking.id = :id")
    Optional<Booking> findForUpdate(UUID id);
}
