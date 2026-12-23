package lk.aasana.ticketaudit.repository;

import lk.aasana.ticketaudit.entity.Ticket;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface TicketRepository extends JpaRepository<Ticket, UUID> {
    Page<Ticket> findByAttendeeId(String attendeeId, Pageable pageable);

    Optional<Ticket> findByIdAndAttendeeId(UUID id, String attendeeId);

    Optional<Ticket> findByTicketCode(UUID ticketCode);
}
