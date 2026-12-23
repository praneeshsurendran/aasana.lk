package lk.aasana.catalog.service;

import lk.aasana.catalog.dto.PageResponse;
import lk.aasana.catalog.dto.VenueRequest;
import lk.aasana.catalog.dto.VenueResponse;
import lk.aasana.catalog.entity.Venue;
import lk.aasana.catalog.mapper.CatalogMapper;
import lk.aasana.catalog.repository.EventRepository;
import lk.aasana.catalog.repository.VenueRepository;
import lk.aasana.common.exception.DomainExceptions.ConflictException;
import lk.aasana.common.exception.DomainExceptions.InvalidRequestException;
import lk.aasana.common.exception.DomainExceptions.ResourceNotFoundException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.UUID;

@Service
public class VenueService {
    private final VenueRepository venues;
    private final EventRepository events;
    private final CatalogMapper mapper;
    private final ApplicationEventPublisher publisher;

    public VenueService(VenueRepository venues, EventRepository events, CatalogMapper mapper,
                        ApplicationEventPublisher publisher) {
        this.venues = venues;
        this.events = events;
        this.mapper = mapper;
        this.publisher = publisher;
    }

    @Transactional(readOnly = true)
    public PageResponse<VenueResponse> list(int page, int size, String search) {
        PageRequest pageable = PageRequest.of(page, size, Sort.by("name", "id"));
        if (pageable.getOffset() > Integer.MAX_VALUE) {
            throw new InvalidRequestException("The requested page offset is too large.");
        }
        var result = StringUtils.hasText(search)
                ? venues.findByNameContainingIgnoreCaseOrCityContainingIgnoreCase(search.strip(), search.strip(), pageable)
                : venues.findAll(pageable);
        return PageResponse.from(result.map(mapper::toResponse));
    }

    @Transactional(readOnly = true)
    public VenueResponse get(UUID id) {
        return venues.findById(id).map(mapper::toResponse).orElseThrow(() -> venueNotFound(id));
    }

    @Transactional
    public VenueResponse create(VenueRequest request) {
        Venue venue = new Venue(request.name(), request.city(), request.capacity());
        return mapper.toResponse(venues.save(venue));
    }

    @Transactional
    public VenueResponse update(UUID id, VenueRequest request) {
        Venue venue = requireForUpdate(id);
        venue.update(request.name(), request.city(), request.capacity());
        publisher.publishEvent(new EventCache.Invalidation(events.findIdsByVenueId(id)));
        return mapper.toResponse(venue);
    }

    @Transactional
    public void delete(UUID id) {
        Venue venue = requireForUpdate(id);
        if (events.existsByVenueId(id)) {
            throw new ConflictException("A venue with scheduled events cannot be deleted.");
        }
        venues.delete(venue);
    }

    private Venue requireForUpdate(UUID id) {
        return venues.findForUpdate(id).orElseThrow(() -> venueNotFound(id));
    }

    private ResourceNotFoundException venueNotFound(UUID id) {
        return new ResourceNotFoundException("Venue " + id + " was not found.");
    }
}
