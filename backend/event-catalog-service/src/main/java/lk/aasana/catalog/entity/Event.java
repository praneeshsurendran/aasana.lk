package lk.aasana.catalog.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "events")
public class Event {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "venue_id", nullable = false)
    private Venue venue;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(length = 5000)
    private String description;

    @Column(name = "event_date", nullable = false)
    private Instant eventDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EventStatus status;

    @Column(name = "organizer_id", nullable = false, updatable = false)
    private String organizerId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @OneToMany(mappedBy = "event", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sectionCode ASC, name ASC, id ASC")
    private List<TicketTier> ticketTiers = new ArrayList<>();

    protected Event() {
    }

    public Event(Venue venue, String title, String description, Instant eventDate, EventStatus status,
                 String organizerId, Instant createdAt) {
        update(venue, title, description, eventDate, status);
        this.organizerId = organizerId;
        this.createdAt = createdAt;
    }

    public void update(Venue venue, String title, String description, Instant eventDate, EventStatus status) {
        this.venue = venue;
        this.title = title;
        this.description = description;
        this.eventDate = eventDate;
        this.status = status;
    }

    public void addTicketTier(String name, BigDecimal price, String sectionCode) {
        ticketTiers.add(new TicketTier(this, name, price, sectionCode));
    }

    public void removeTicketTier(TicketTier tier) {
        ticketTiers.remove(tier);
    }

    public UUID getId() {
        return id;
    }

    public Venue getVenue() {
        return venue;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public Instant getEventDate() {
        return eventDate;
    }

    public EventStatus getStatus() {
        return status;
    }

    public String getOrganizerId() {
        return organizerId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public List<TicketTier> getTicketTiers() {
        return List.copyOf(ticketTiers);
    }
}
