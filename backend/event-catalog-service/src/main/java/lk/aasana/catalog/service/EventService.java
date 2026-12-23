package lk.aasana.catalog.service;

import lk.aasana.catalog.dto.EventQuery;
import lk.aasana.catalog.dto.EventRequest;
import lk.aasana.catalog.dto.EventResponse;
import lk.aasana.catalog.dto.PageResponse;
import lk.aasana.catalog.dto.TierRequest;
import lk.aasana.catalog.entity.Event;
import lk.aasana.catalog.entity.TicketTier;
import lk.aasana.catalog.entity.Venue;
import lk.aasana.catalog.mapper.CatalogMapper;
import lk.aasana.catalog.repository.EventRepository;
import lk.aasana.catalog.repository.EventRepository.EventId;
import lk.aasana.catalog.repository.EventSpecifications;
import lk.aasana.catalog.repository.VenueRepository;
import lk.aasana.common.exception.DomainExceptions.InvalidRequestException;
import lk.aasana.common.exception.DomainExceptions.ResourceNotFoundException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class EventService {
    private final EventRepository events;
    private final VenueRepository venues;
    private final CatalogMapper mapper;
    private final EventCache cache;
    private final ApplicationEventPublisher publisher;

    public EventService(EventRepository events, VenueRepository venues, CatalogMapper mapper,
                        EventCache cache, ApplicationEventPublisher publisher) {
        this.events = events;
        this.venues = venues;
        this.mapper = mapper;
        this.cache = cache;
        this.publisher = publisher;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResponse<EventResponse> list(EventQuery filters) {
        return list(filters, null);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResponse<EventResponse> list(EventQuery filters, String organizerId) {
        if (filters.from() != null && filters.to() != null && !filters.from().isBefore(filters.to())) {
            throw new InvalidRequestException("'from' must be before 'to'.");
        }
        PageRequest page = PageRequest.of(filters.page(), filters.size(), Sort.by("eventDate", "id"));
        if (page.getOffset() > Integer.MAX_VALUE) {
            throw new InvalidRequestException("The requested page offset is too large.");
        }

        // Apply the limit before joining ticket tiers, since a single event can occupy many SQL rows.
        Page<EventId> ids = events.findBy(EventSpecifications.matching(filters, organizerId),
                query -> query.as(EventId.class).page(page));
        if (ids.isEmpty()) {
            return new PageResponse<>(List.of(), ids.getNumber(), ids.getSize(),
                    ids.getTotalElements(), ids.getTotalPages());
        }
        List<UUID> orderedIds = ids.getContent().stream().map(EventId::getId).toList();
        Map<UUID, Event> details = events.findDetailsByIds(orderedIds).stream()
                .collect(Collectors.toMap(Event::getId, Function.identity()));
        return PageResponse.from(ids.map(item -> mapper.toResponse(details.get(item.getId()))));
    }

    public EventResponse get(UUID id) {
        return cache.getOrLoad(id, () -> events.findDetailsById(id)
                .map(mapper::toResponse)
                .orElseThrow(() -> eventNotFound(id)));
    }

    @Transactional
    public EventResponse create(EventRequest request, String organizerId) {
        Venue venue = requireVenue(request.venueId());
        Event event = new Event(venue, request.title(), request.description(), request.eventDate(),
                request.status(), organizerId, Instant.now());
        replaceTiers(event, request.ticketTiers());
        return mapper.toResponse(events.saveAndFlush(event));
    }

    @Transactional
    public EventResponse update(UUID id, EventRequest request, String organizerId) {
        Event event = requireOwnedEvent(id, organizerId);
        Venue venue = requireVenue(request.venueId());
        event.update(venue, request.title(), request.description(), request.eventDate(), request.status());
        replaceTiers(event, request.ticketTiers());
        events.flush();
        publisher.publishEvent(new EventCache.Invalidation(List.of(id)));
        return mapper.toResponse(event);
    }

    @Transactional
    public void delete(UUID id, String organizerId) {
        events.delete(requireOwnedEvent(id, organizerId));
        publisher.publishEvent(new EventCache.Invalidation(List.of(id)));
    }

    private Event requireOwnedEvent(UUID id, String organizerId) {
        Event event = events.findForUpdate(id).orElseThrow(() -> eventNotFound(id));
        if (!event.getOrganizerId().equals(organizerId)) {
            throw new AccessDeniedException("The organizer does not own this event.");
        }
        return event;
    }

    private Venue requireVenue(UUID id) {
        return venues.findForEventWrite(id)
                .orElseThrow(() -> new ResourceNotFoundException("Venue " + id + " was not found."));
    }

    private void replaceTiers(Event event, List<TierRequest> requestedTiers) {
        Map<UUID, TicketTier> existing = event.getTicketTiers().stream()
                .collect(Collectors.toMap(TicketTier::getId, Function.identity()));
        for (TierRequest request : requestedTiers) {
            if (request.id() == null) {
                event.addTicketTier(request.name(), request.price(), request.sectionCode());
            } else {
                TicketTier tier = existing.remove(request.id());
                if (tier == null) {
                    throw new InvalidRequestException("Each ticket tier ID must belong to the event and appear once.");
                }
                tier.update(request.name(), request.price(), request.sectionCode());
            }
        }
        existing.values().forEach(event::removeTicketTier);
    }

    private ResourceNotFoundException eventNotFound(UUID id) {
        return new ResourceNotFoundException("Event " + id + " was not found.");
    }

}
