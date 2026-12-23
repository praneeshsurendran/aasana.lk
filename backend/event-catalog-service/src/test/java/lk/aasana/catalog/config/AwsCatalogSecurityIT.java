package lk.aasana.catalog.config;

import lk.aasana.catalog.controller.EventController;
import lk.aasana.catalog.service.EventService;
import lk.aasana.common.autoconfigure.CommonWebAutoConfiguration;
import lk.aasana.common.security.AasanaSecurity;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(EventController.class)
@Import(SecurityConfig.class)
@ImportAutoConfiguration(CommonWebAutoConfiguration.class)
@ActiveProfiles({"aws", "dev"})
class AwsCatalogSecurityIT {
    private static final String ISSUER = "https://issuer.example.test";
    private static final String AUDIENCE = "aasana-api";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private JwtDecoder decoder;

    @MockitoBean
    private EventService service;

    @Test
    void ignoresDevelopmentHeadersWheneverAwsIsActive() throws Exception {
        mvc.perform(delete("/api/events/{id}", UUID.randomUUID())
                        .header("X-Dev-User", "organizer-1").header("X-Dev-Roles", "ROLE_ORGANIZER")
                        .header("X-Correlation-Id", "aws-auth-test"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.correlationId").value("aws-auth-test"));

        verifyNoInteractions(decoder, service);
    }

    @Test
    void mapsAasanaRolesToCatalogAuthoritiesAndUsesSubjectAsOrganizer() throws Exception {
        UUID eventId = UUID.randomUUID();
        when(decoder.decode("catalog-token")).thenReturn(token("access", AUDIENCE, List.of("ROLE_ORGANIZER")));

        mvc.perform(delete("/api/events/{id}", eventId).header("Authorization", "Bearer catalog-token"))
                .andExpect(status().isNoContent());

        verify(service).delete(eventId, "e3820579-0e59-4b8a-b20f-9da8a827ef59");
    }

    @Test
    void requiresAuthenticationAndOrganizerRoleToDeleteAnEvent() throws Exception {
        UUID eventId = UUID.randomUUID();
        var converter = AasanaSecurity.jwtAuthenticationConverter();
        mvc.perform(delete("/api/events/{id}", eventId)).andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/events/{id}", eventId)
                        .with(jwt().jwt(token("access", AUDIENCE, List.of("ROLE_ATTENDEE")))
                                .authorities(jwt -> converter.convert(jwt).getAuthorities())))
                .andExpect(status().isForbidden());
        verifyNoInteractions(service);

        mvc.perform(delete("/api/events/{id}", eventId)
                        .with(jwt().jwt(token("access", AUDIENCE, List.of("ROLE_ORGANIZER")))
                                .authorities(jwt -> converter.convert(jwt).getAuthorities())))
                .andExpect(status().isNoContent());
        verify(service).delete(eventId, "e3820579-0e59-4b8a-b20f-9da8a827ef59");
    }

    @Test
    void verifiesAasanaTokenUseAndAudience() {
        var validator = AasanaSecurity.accessTokenValidator(ISSUER, AUDIENCE);
        assertThat(validator.validate(token("access", AUDIENCE, List.of())).hasErrors()).isFalse();
        assertThat(validator.validate(token("id", AUDIENCE, List.of())).hasErrors()).isTrue();
        assertThat(validator.validate(token("access", "different-client", List.of())).hasErrors()).isTrue();
    }

    private static Jwt token(String use, String audience, List<String> groups) {
        Instant now = Instant.now();
        return Jwt.withTokenValue("catalog-token").header("alg", "RS256")
                .issuer(ISSUER).subject("e3820579-0e59-4b8a-b20f-9da8a827ef59").issuedAt(now).expiresAt(now.plusSeconds(600))
                .claim("token_use", use).audience(List.of(audience)).claim("roles", groups)
                .build();
    }
}
