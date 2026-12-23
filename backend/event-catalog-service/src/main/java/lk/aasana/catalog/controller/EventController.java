package lk.aasana.catalog.controller;

import lk.aasana.catalog.dto.EventQuery;
import lk.aasana.catalog.dto.EventRequest;
import lk.aasana.catalog.dto.EventResponse;
import lk.aasana.catalog.dto.PageResponse;
import lk.aasana.catalog.service.EventService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.UUID;

import static lk.aasana.common.security.AasanaSecurity.subject;

@RestController
@RequestMapping("/api/events")
public class EventController {
    private final EventService service;

    public EventController(EventService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("permitAll()")
    public PageResponse<EventResponse> list(@ParameterObject @ModelAttribute @Valid EventQuery query) {
        return service.list(query);
    }

    @GetMapping("/mine")
    @PreAuthorize("hasRole('ORGANIZER')")
    @SecurityRequirement(name = "bearerAuth")
    public PageResponse<EventResponse> mine(@ParameterObject @ModelAttribute @Valid EventQuery query,
                                            @AuthenticationPrincipal Jwt jwt, Authentication user) {
        return service.list(query, subject(jwt, user));
    }

    @GetMapping("/{id}")
    @PreAuthorize("permitAll()")
    public EventResponse get(@PathVariable UUID id) {
        return service.get(id);
    }

    @PostMapping
    @PreAuthorize("hasRole('ORGANIZER')")
    @SecurityRequirement(name = "bearerAuth")
    public ResponseEntity<EventResponse> create(@Valid @RequestBody EventRequest request, @AuthenticationPrincipal Jwt jwt, Authentication user) {
        EventResponse event = service.create(request, subject(jwt, user));
        return ResponseEntity.created(URI.create("/api/events/" + event.id())).body(event);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ORGANIZER')")
    @SecurityRequirement(name = "bearerAuth")
    public EventResponse update(@PathVariable UUID id, @Valid @RequestBody EventRequest request, @AuthenticationPrincipal Jwt jwt, Authentication user) {
        return service.update(id, request, subject(jwt, user));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ORGANIZER')")
    @SecurityRequirement(name = "bearerAuth")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt, Authentication user) {
        service.delete(id, subject(jwt, user));
    }
}
