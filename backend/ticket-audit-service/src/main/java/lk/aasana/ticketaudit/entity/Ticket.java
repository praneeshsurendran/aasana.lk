package lk.aasana.ticketaudit.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "tickets")
public class Ticket {
    @Id
    private UUID id;
    private UUID bookingId;
    private UUID eventId;
    private String attendeeId;
    private UUID seatId;
    private String seatLabel;
    private UUID ticketCode;
    @Enumerated(EnumType.STRING)
    private TicketStatus status;
    private Instant createdAt;
    private Instant checkedInAt;

    protected Ticket() {
    }

    public UUID getId() {
        return id;
    }

    public UUID getBookingId() {
        return bookingId;
    }

    public UUID getEventId() {
        return eventId;
    }

    public String getAttendeeId() {
        return attendeeId;
    }

    public UUID getSeatId() {
        return seatId;
    }

    public String getSeatLabel() {
        return seatLabel;
    }

    public UUID getTicketCode() {
        return ticketCode;
    }

    public TicketStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getCheckedInAt() {
        return checkedInAt;
    }
}
