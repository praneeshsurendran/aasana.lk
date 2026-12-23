package lk.aasana.ticketaudit.controller;

import lk.aasana.common.web.CorrelationIdFilter;
import lk.aasana.ticketaudit.dto.CheckInResponse;
import lk.aasana.ticketaudit.dto.PageResponse;
import lk.aasana.ticketaudit.dto.TicketDto;
import lk.aasana.ticketaudit.service.GateCheckInService;
import lk.aasana.ticketaudit.service.TicketService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

import static lk.aasana.common.security.AasanaSecurity.subject;

@RestController
@RequestMapping("/api/tickets")
@SecurityRequirement(name = "bearerAuth")
public class TicketController {
    private final TicketService tickets;
    private final GateCheckInService gate;

    public TicketController(TicketService tickets, GateCheckInService gate) {
        this.tickets = tickets;
        this.gate = gate;
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('ATTENDEE')")
    public ResponseEntity<PageResponse<TicketDto>> list(@AuthenticationPrincipal Jwt jwt, Authentication user,
            @RequestParam(defaultValue = "0") @Min(0) int page, @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(tickets.list(subject(jwt, user), page, size));
    }

    @GetMapping(value = "/{id}/qr", produces = MediaType.IMAGE_PNG_VALUE)
    @PreAuthorize("hasRole('ATTENDEE')")
    public ResponseEntity<byte[]> qr(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt, Authentication user) {
        return ResponseEntity.ok().contentType(MediaType.IMAGE_PNG).cacheControl(CacheControl.noStore())
                .body(tickets.qrCode(id, subject(jwt, user)));
    }

    @PostMapping("/{ticketCode}/check-in")
    @PreAuthorize("hasRole('VENUE_STAFF')")
    public CheckInResponse checkIn(@PathVariable UUID ticketCode, @AuthenticationPrincipal Jwt jwt, Authentication staff, HttpServletRequest request) {
        return gate.checkIn(ticketCode, subject(jwt, staff), (String) request.getAttribute(CorrelationIdFilter.REQUEST_ATTRIBUTE));
    }
}
