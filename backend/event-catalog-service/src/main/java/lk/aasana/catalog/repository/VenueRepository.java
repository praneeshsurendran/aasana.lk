package lk.aasana.catalog.repository;

import lk.aasana.catalog.entity.Venue;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface VenueRepository extends JpaRepository<Venue, UUID> {
    Page<Venue> findByNameContainingIgnoreCaseOrCityContainingIgnoreCase(String name, String city, Pageable page);

    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select venue from Venue venue where venue.id = :id")
    Optional<Venue> findForEventWrite(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select venue from Venue venue where venue.id = :id")
    Optional<Venue> findForUpdate(@Param("id") UUID id);
}
