package lk.aasana.booking.controller;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lk.aasana.booking.dto.EventSales;
import lk.aasana.booking.service.EventSalesService;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

import static lk.aasana.common.security.AasanaSecurity.subject;

@RestController
@SecurityRequirement(name = "bearerAuth")
public class EventSalesController {
    private final EventSalesService sales;

    public EventSalesController(EventSalesService sales) {
        this.sales = sales;
    }

    @GetMapping("/api/bookings/events/{eventId}/sales")
    @PreAuthorize("hasRole('ORGANIZER')")
    public ResponseEntity<EventSales> sales(@PathVariable UUID eventId,
                                           @RequestParam(defaultValue = "30") @Min(1) @Max(90) int days,
                                           @AuthenticationPrincipal Jwt jwt, Authentication user) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(sales.get(eventId, subject(jwt, user), days));
    }
}
