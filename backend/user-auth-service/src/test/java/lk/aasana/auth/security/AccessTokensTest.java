package lk.aasana.auth.security;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jwt.SignedJWT;
import lk.aasana.auth.entity.UserAccount;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import java.time.Clock;
import java.time.Duration;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AccessTokensTest {
    private static final String ISSUER = "https://issuer.example.test";
    private static final String JWKS = ISSUER + "/.well-known/jwks.json";

    @Test
    void issuesRs256AccessTokenWithMatchingPublicKeyAndFifteenMinuteLifetime() throws Exception {
        var tokens = new AccessTokens(Clock.systemUTC(), new MockEnvironment().withProperty("spring.profiles.active", "dev"),
                ISSUER, "aasana-api", JWKS, "", "");
        var user = mock(UserAccount.class);
        UUID id = UUID.randomUUID();
        when(user.getId()).thenReturn(id);
        when(user.getRole()).thenReturn("ROLE_ATTENDEE");
        when(user.getEmail()).thenReturn("attendee@example.com");
        when(user.getFullName()).thenReturn("Test Attendee");

        String encoded = tokens.issue(user);
        var jwt = SignedJWT.parse(encoded);
        var verified = tokens.decoder().decode(encoded);
        assertThat(jwt.getHeader().getAlgorithm()).isEqualTo(JWSAlgorithm.RS256);
        assertThat(verified.getSubject()).isEqualTo(id.toString());
        assertThat(verified.getAudience()).containsExactly("aasana-api");
        assertThat(verified.getClaimAsStringList("roles")).containsExactly("ROLE_ATTENDEE");
        assertThat(Duration.between(verified.getIssuedAt(), verified.getExpiresAt())).isEqualTo(Duration.ofMinutes(15));
    }

    @Test
    void requiresConfiguredKeyPairWheneverAwsIsActive() {
        var environment = new MockEnvironment().withProperty("spring.profiles.active", "aws,dev");
        assertThatThrownBy(() -> new AccessTokens(Clock.systemUTC(), environment, ISSUER, "aasana-api", JWKS, "", ""))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("JWT_PRIVATE_KEY");
    }
}
