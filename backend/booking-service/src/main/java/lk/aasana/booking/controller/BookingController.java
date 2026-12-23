package lk.aasana.booking.controller;

import lk.aasana.booking.client.SeatInventoryClient.Caller;
import lk.aasana.booking.dto.BookingPage;
import lk.aasana.booking.dto.BookingRequest;
import lk.aasana.booking.dto.BookingResponse;
import lk.aasana.booking.service.BookingService;
import lk.aasana.common.exception.DomainExceptions.InvalidRequestException;
import lk.aasana.common.web.CorrelationIdFilter;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.UUID;

import static lk.aasana.common.security.AasanaSecurity.subject;
import static lk.aasana.common.constants.SecurityRoleConstants.ROLE_ADMIN;

@RestController
@RequestMapping("/api/bookings")
@SecurityRequirement(name = "bearerAuth")
public class BookingController {
    private final BookingService bookings;

    public BookingController(BookingService bookings) {
        this.bookings = bookings;
    }

    @PostMapping
    @PreAuthorize("hasRole('ATTENDEE')")
    @Operation(description = "Reuse the same UUIDv4 Idempotency-Key and seat selection when retrying a pending checkout.")
    public ResponseEntity<BookingResponse> checkout(@RequestHeader("Idempotency-Key") String key,
                                                      @Valid @RequestBody BookingRequest request,
                                                      @AuthenticationPrincipal Jwt jwt, Authentication user, HttpServletRequest http) {
        Caller caller = new Caller(subject(jwt, user),
                (String) http.getAttribute(CorrelationIdFilter.REQUEST_ATTRIBUTE));
        BookingResponse response = bookings.checkout(idempotencyKey(key), request, caller);
        URI location = URI.create("/api/bookings/" + response.id());
        return switch (response.status()) {
            case CONFIRMED -> ResponseEntity.created(location).body(response);
            case PENDING -> ResponseEntity.accepted().location(location).header(HttpHeaders.RETRY_AFTER, "2").body(response);
            case FAILED -> ResponseEntity.status(HttpStatus.CONFLICT).location(location).body(response);
        };
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ATTENDEE', 'ADMIN')")
    public BookingResponse get(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt, Authentication user) {
        boolean admin = user.getAuthorities().stream().anyMatch(authority -> ROLE_ADMIN.equals(authority.getAuthority()));
        return bookings.get(id, subject(jwt, user), admin);
    }

    @GetMapping("/me")
    @PreAuthorize("hasAnyRole('ATTENDEE', 'ADMIN')")
    public BookingPage list(@AuthenticationPrincipal Jwt jwt, Authentication user, @RequestParam(defaultValue = "0") @Min(0) int page,
                            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return bookings.list(subject(jwt, user), page, size);
    }

    private static UUID idempotencyKey(String value) {
        try {
            UUID parsed = UUID.fromString(value);
            if (parsed.version() == 4 && parsed.variant() == 2 && parsed.toString().equalsIgnoreCase(value)) {
                return parsed;
            }
        } catch (IllegalArgumentException ignored) {
            // Both malformed UUIDs and other UUID versions are invalid keys.
        }
        throw new InvalidRequestException("Idempotency-Key must be a UUIDv4.");
    }
}
