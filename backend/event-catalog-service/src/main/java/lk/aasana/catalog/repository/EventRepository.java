package lk.aasana.catalog.repository;

import lk.aasana.catalog.entity.Event;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EventRepository extends JpaRepository<Event, UUID>, JpaSpecificationExecutor<Event> {
    interface EventId {
        UUID getId();
    }

    @Transactional(readOnly = true)
    @Query("""
            select event from Event event
            join fetch event.venue
            left join fetch event.ticketTiers
            where event.id = :id
            """)
    Optional<Event> findDetailsById(@Param("id") UUID id);

    @Query("""
            select event from Event event
            join fetch event.venue
            left join fetch event.ticketTiers
            where event.id in :ids
            """)
    List<Event> findDetailsByIds(@Param("ids") Collection<UUID> ids);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select event from Event event where event.id = :id")
    Optional<Event> findForUpdate(@Param("id") UUID id);

    @Query("select event.id from Event event where event.venue.id = :venueId")
    List<UUID> findIdsByVenueId(@Param("venueId") UUID venueId);

    boolean existsByVenueId(UUID venueId);
}
