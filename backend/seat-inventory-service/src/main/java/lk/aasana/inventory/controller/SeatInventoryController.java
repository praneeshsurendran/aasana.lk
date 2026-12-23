package lk.aasana.inventory.controller;

import lk.aasana.inventory.config.BookingAccess;
import lk.aasana.inventory.dto.BatchSeatRequest;
import lk.aasana.inventory.dto.HoldResponse;
import lk.aasana.inventory.dto.InitializeSeatsRequest;
import lk.aasana.inventory.dto.InitializeSeatsResponse;
import lk.aasana.inventory.dto.SeatDto;
import lk.aasana.inventory.dto.SeatHoldRequest;
import lk.aasana.inventory.service.SeatInventoryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

import static lk.aasana.common.security.AasanaSecurity.subject;

@RestController
public class SeatInventoryController {
    private final SeatInventoryService service;
    private final BookingAccess bookingAccess;

    public SeatInventoryController(SeatInventoryService service, BookingAccess bookingAccess) {
        this.service = service;
        this.bookingAccess = bookingAccess;
    }

    @GetMapping("/api/events/{eventId}/seats")
    @PreAuthorize("permitAll()")
    public List<SeatDto> list(@PathVariable UUID eventId) {
        return service.list(eventId);
    }

    @PostMapping("/api/events/{eventId}/seats/initialize")
    @PreAuthorize("hasRole('ORGANIZER')")
    @SecurityRequirement(name = "bearerAuth")
    @ResponseStatus(HttpStatus.CREATED)
    public InitializeSeatsResponse initialize(@PathVariable UUID eventId, @Valid @RequestBody InitializeSeatsRequest request) {
        return service.initialize(eventId, request);
    }

    @PostMapping("/api/seats/hold")
    @PreAuthorize("hasRole('ATTENDEE')")
    @SecurityRequirement(name = "bearerAuth")
    public HoldResponse hold(@Valid @RequestBody SeatHoldRequest request, @AuthenticationPrincipal Jwt jwt, Authentication user) {
        return service.hold(request, subject(jwt, user));
    }

    @PostMapping("/api/seats/holds/active")
    @PreAuthorize("hasRole('ATTENDEE')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(description = "Reads active holds for the authenticated attendee without extending them.")
    public List<HoldResponse> activeHolds(@Valid @RequestBody BatchSeatRequest request,
                                          @AuthenticationPrincipal Jwt jwt, Authentication user) {
        return service.activeHolds(request, subject(jwt, user));
    }

    @PostMapping("/api/seats/confirm")
    @PreAuthorize("hasRole('ATTENDEE')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(description = "Confirms an owned hold. In AWS, the booking service also supplies its internal credential.")
    public HoldResponse confirm(@Valid @RequestBody SeatHoldRequest request, @AuthenticationPrincipal Jwt jwt, Authentication user,
                                @Parameter(hidden = true) @RequestHeader(name = BookingAccess.HEADER, required = false)
                                String bookingToken) {
        bookingAccess.requireConfirmationAccess(bookingToken);
        return service.confirm(request, subject(jwt, user));
    }

    @PostMapping("/api/seats/confirm-batch")
    @PreAuthorize("hasRole('ATTENDEE')")
    @Operation(hidden = true)
    public List<HoldResponse> confirmBatch(@Valid @RequestBody BatchSeatRequest request, @AuthenticationPrincipal Jwt jwt, Authentication user,
                                           @RequestHeader(name = BookingAccess.HEADER, required = false) String token) {
        bookingAccess.requireConfirmationAccess(token);
        return service.confirmBatch(request, subject(jwt, user));
    }

    @PostMapping(BookingAccess.STATUS_PATH)
    @PreAuthorize("hasAuthority('" + BookingAccess.AUTHORITY + "')")
    @Operation(hidden = true)
    public BatchSeatRequest.Status bookingStatus(@Valid @RequestBody BatchSeatRequest.StatusRequest request) {
        return service.bookingStatus(request);
    }

    @PostMapping("/api/seats/release")
    @PreAuthorize("hasRole('ATTENDEE')")
    @SecurityRequirement(name = "bearerAuth")
    public HoldResponse release(@Valid @RequestBody SeatHoldRequest request, @AuthenticationPrincipal Jwt jwt, Authentication user) {
        return service.release(request, subject(jwt, user));
    }
}
