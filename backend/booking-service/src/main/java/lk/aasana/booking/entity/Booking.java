package lk.aasana.booking.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "bookings")
public class Booking {
    @Id
    private UUID id;
    private String attendeeId;
    private UUID eventId;
    @Enumerated(EnumType.STRING)
    private BookingStatus status;
    @Column(precision = 14, scale = 2)
    private BigDecimal totalAmount;
    private UUID idempotencyKey;
    private String requestSignature;
    private String correlationId;
    private Instant createdAt;
    private Instant confirmedAt;
    private Instant confirmationDeadline;
    private String failureCode;
    private UUID attemptToken;
    @OneToMany(mappedBy = "booking")
    @OrderBy("seatId ASC")
    private List<BookingSeat> seats;

    protected Booking() {
    }

    public UUID getId() { return id; }
    public String getAttendeeId() { return attendeeId; }
    public UUID getEventId() { return eventId; }
    public BookingStatus getStatus() { return status; }
    public BigDecimal getTotalAmount() { return totalAmount; }
    public UUID getIdempotencyKey() { return idempotencyKey; }
    public String getRequestSignature() { return requestSignature; }
    public String getCorrelationId() { return correlationId; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getConfirmationDeadline() { return confirmationDeadline; }
    public String getFailureCode() { return failureCode; }
    public UUID getAttemptToken() { return attemptToken; }
    public List<BookingSeat> getSeats() { return seats; }

    public void prepare(BigDecimal amount, Instant deadline) {
        totalAmount = amount;
        confirmationDeadline = deadline;
    }

    public void complete(BookingStatus outcome, String code, Instant completedAt) {
        status = outcome;
        failureCode = code;
        confirmedAt = outcome == BookingStatus.CONFIRMED ? completedAt : null;
        if (outcome == BookingStatus.FAILED) {
            totalAmount = BigDecimal.ZERO.setScale(2);
        }
    }
}
