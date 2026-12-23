package lk.aasana.booking.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "booking_seats")
public class BookingSeat {
    @Id
    private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "booking_id", nullable = false)
    private Booking booking;
    private UUID seatId;
    private String seatLabel;
    @Column(precision = 12, scale = 2)
    private BigDecimal unitPrice;

    protected BookingSeat() {
    }

    public UUID getId() { return id; }
    public UUID getSeatId() { return seatId; }
    public String getSeatLabel() { return seatLabel; }
    public BigDecimal getUnitPrice() { return unitPrice; }

    public void price(String label, BigDecimal price) {
        seatLabel = label;
        unitPrice = price;
    }
}
