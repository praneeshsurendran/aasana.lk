package lk.aasana.auth.security;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.net.URI;
import java.security.GeneralSecurityException;
import java.util.List;
import java.util.Locale;

@Component
public class GoogleIdentityVerifier {
    private final GoogleIdTokenVerifier verifier;

    public GoogleIdentityVerifier(@Value("${aasana.auth.google-client-id}") String clientId) {
        verifier = StringUtils.hasText(clientId)
                ? new GoogleIdTokenVerifier.Builder(new NetHttpTransport(), GsonFactory.getDefaultInstance())
                        .setAudience(List.of(clientId)).build() : null;
    }

    public Identity verify(String encoded) {
        if (verifier == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Google sign-in is unavailable.");
        }
        GoogleIdToken token;
        try {
            token = GoogleIdToken.parse(GsonFactory.getDefaultInstance(), encoded);
        } catch (IllegalArgumentException | IOException failure) {
            throw rejected();
        }
        try {
            if (!verifier.verify(token)) {
                throw rejected();
            }
        } catch (GeneralSecurityException | IOException failure) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Google verification is temporarily unavailable.");
        }
        var payload = token.getPayload();
        if (!Boolean.TRUE.equals(payload.getEmailVerified()) || !StringUtils.hasText(payload.getEmail())
                || payload.getEmail().length() > 255 || !StringUtils.hasText(payload.getSubject())
                || payload.getSubject().length() > 255) {
            throw rejected();
        }
        String email = payload.getEmail().strip().toLowerCase(Locale.ROOT);
        String name = payload.get("name") instanceof String value && StringUtils.hasText(value) ? value.strip() : email;
        return new Identity(payload.getSubject(), email, name.substring(0, Math.min(name.length(), 150)),
                avatar(payload.get("picture")));
    }

    private static String avatar(Object picture) {
        if (picture instanceof String value && value.length() <= 2048) {
            try {
                URI uri = URI.create(value);
                if ("https".equals(uri.getScheme()) && uri.getHost() != null && uri.getUserInfo() == null) {
                    return value;
                }
            } catch (IllegalArgumentException ignored) {
                // Optional profile data.
            }
        }
        return null;
    }

    private static ResponseStatusException rejected() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Google ID token is invalid.");
    }

    public record Identity(String subject, String email, String fullName, String avatarUrl) {
    }
}
