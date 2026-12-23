package lk.aasana.inventory.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

@Component
public class BookingAccess {
    public static final String AUTHORITY = "BOOKING_SERVICE";
    public static final String STATUS_PATH = "/api/seats/booking-status";
    public static final String HEADER = "X-Booking-Service-Token";

    private final byte[] token;
    private final boolean requiresCredential;

    public BookingAccess(Environment environment, @Value("${aasana.inventory.booking-token:}") String configured) {
        requiresCredential = !environment.matchesProfiles("dev & !aws & !prod & !production");
        if (requiresCredential) {
            Assert.hasText(configured, "BOOKING_INVENTORY_TOKEN is required outside local development.");
        }
        token = StringUtils.hasText(configured) ? configured.getBytes(StandardCharsets.UTF_8) : null;
    }

    public void requireConfirmationAccess(String supplied) {
        if (requiresCredential && !accepts(supplied)) {
            throw new AccessDeniedException("This operation requires booking service authorization.");
        }
    }

    boolean accepts(String supplied) {
        return token != null && supplied != null
                && MessageDigest.isEqual(token, supplied.getBytes(StandardCharsets.UTF_8));
    }
}
