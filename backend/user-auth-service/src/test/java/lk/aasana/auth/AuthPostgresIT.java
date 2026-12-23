package lk.aasana.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lk.aasana.auth.security.GoogleIdentityVerifier;
import lk.aasana.auth.security.GoogleIdentityVerifier.Identity;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.PostgreSQLContainer;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "JWT_ISSUER=" + AuthPostgresIT.ISSUER)
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@EnabledIf("postgresAvailable")
class AuthPostgresIT {
    static final String ISSUER = "https://issuer.example.test";
    private static final String DATABASE = System.getenv("USER_TEST_DB_URL");
    private static final String PASSWORD = "a-test-only-password";
    private static PostgreSQLContainer<?> postgres;
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private JdbcTemplate jdbc;
    @MockitoBean private GoogleIdentityVerifier google;

    static boolean postgresAvailable() {
        boolean available = DATABASE != null || DockerClientFactory.instance().isDockerAvailable();
        if (!available && Boolean.getBoolean("aasana.requirePostgresIT")) {
            throw new IllegalStateException("PostgreSQL integration tests require a test database or Docker.");
        }
        return available;
    }

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        if (DATABASE != null) {
            registry.add("spring.datasource.url", () -> DATABASE);
            registry.add("spring.datasource.username", () -> System.getenv("USER_TEST_DB_USERNAME"));
            registry.add("spring.datasource.password", () -> System.getenv().getOrDefault("USER_TEST_DB_PASSWORD", ""));
        } else {
            postgres = new PostgreSQLContainer<>("postgres:15-alpine");
            postgres.start();
            registry.add("spring.datasource.url", postgres::getJdbcUrl);
            registry.add("spring.datasource.username", postgres::getUsername);
            registry.add("spring.datasource.password", postgres::getPassword);
        }
    }

    @AfterAll
    static void stopPostgres() {
        if (postgres != null) {
            postgres.stop();
        }
    }

    @Test
    void registersDefaultAttendeeAndRejectsDuplicateEmailIgnoringCase() throws Exception {
        String email = email();
        var user = register(email.toUpperCase(java.util.Locale.ROOT));
        assertThat(user.path("user").path("email").asText()).isEqualTo(email);
        assertThat(user.path("user").path("role").asText()).isEqualTo("ROLE_ATTENDEE");
        String hash = jdbc.queryForObject("SELECT password_hash FROM users WHERE email = ?", String.class, email);
        assertThat(hash).startsWith("$2").isNotEqualTo(PASSWORD);
        send("/register", Map.of("email", email, "password", PASSWORD, "fullName", "Duplicate"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.correlationId").isNotEmpty());
    }

    @Test
    void logsInAndReturnsTheSameUserWithoutExposingCredentials() throws Exception {
        String email = email();
        var registration = register(email);
        var login = send("/login", Map.of("email", email, "password", PASSWORD))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.user.passwordHash").doesNotExist());
        assertThat(body(login).get("user")).isEqualTo(registration.get("user"));
        send("/login", Map.of("email", email, "password", "wrong-password")).andExpect(status().isUnauthorized());
    }

    @Test
    void provisionsGoogleOnlyUsersAndUsesStableGoogleSubjectForSubsequentSignIn() throws Exception {
        String email = email();
        String subject = UUID.randomUUID().toString();
        when(google.verify("new-google-user")).thenReturn(new Identity(subject, email, "Google User", "https://example.com/avatar"));
        when(google.verify("returning-google-user")).thenReturn(new Identity(subject, email(), "Google User", null));
        var first = body(send("/google", Map.of("idToken", "new-google-user"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.user.authProvider").value("GOOGLE")));
        var second = body(send("/google", Map.of("idToken", "returning-google-user")).andExpect(status().isOk()));
        assertThat(second.path("user").path("id")).isEqualTo(first.path("user").path("id"));
        assertThat(jdbc.queryForObject("SELECT password_hash FROM users WHERE email = ?", String.class, email)).isNull();
    }

    @Test
    void requiresExistingAccountPasswordBeforeLinkingGoogle() throws Exception {
        String email = email();
        var local = register(email);
        when(google.verify("linked-user")).thenReturn(new Identity(UUID.randomUUID().toString(), email, "Google Name", "https://example.com/new"));
        send("/google", Map.of("idToken", "linked-user")).andExpect(status().isConflict());
        var linked = body(send("/google", Map.of("idToken", "linked-user", "existingPassword", PASSWORD))
                .andExpect(status().isOk()).andExpect(jsonPath("$.user.avatarUrl").value("https://example.com/new")));
        assertThat(linked.path("user").path("id")).isEqualTo(local.path("user").path("id"));
        send("/login", Map.of("email", email, "password", PASSWORD)).andExpect(status().isOk());
    }

    @Test
    void rotatesRefreshOnlyOnceUnderConcurrencyAndRevokesOnLogout() throws Exception {
        var session = register(email());
        String token = session.path("refreshToken").asText();
        var input = Map.of("refreshToken", token);
        try (var workers = Executors.newFixedThreadPool(2)) {
            var first = workers.submit(() -> send("/refresh", input).andReturn().getResponse());
            var second = workers.submit(() -> send("/refresh", input).andReturn().getResponse());
            var a = first.get(12, TimeUnit.SECONDS);
            var b = second.get(12, TimeUnit.SECONDS);
            assertThat(new int[]{a.getStatus(), b.getStatus()}).containsExactlyInAnyOrder(200, 401);
            var rotated = json.readTree((a.getStatus() == 200 ? a : b).getContentAsByteArray());
            String newToken = rotated.path("refreshToken").asText();
            assertThat(newToken).isNotEqualTo(token);
            assertThat(jdbc.queryForObject("SELECT count(*) FROM refresh_tokens WHERE token_hash IN (?, ?)",
                    Integer.class, token, newToken)).isZero();
            send("/logout", Map.of("refreshToken", newToken)).andExpect(status().isNoContent());
            send("/refresh", Map.of("refreshToken", newToken)).andExpect(status().isUnauthorized());
        }
    }

    @Test
    void exposesPublicJwksAndAllowsOnlyTokenOwnersAndAdministratorsToAccessProtectedEndpoints() throws Exception {
        var user = register(email());
        String bearer = "Bearer " + user.path("accessToken").asText();
        mvc.perform(get("/.well-known/jwks.json")).andExpect(status().isOk())
                .andExpect(jsonPath("$.keys[0].kty").value("RSA")).andExpect(jsonPath("$.keys[0].alg").value("RS256"))
                .andExpect(jsonPath("$.keys[0].kid").isNotEmpty()).andExpect(jsonPath("$.keys[0].d").doesNotExist());
        mvc.perform(get("/.well-known/openid-configuration")).andExpect(status().isOk())
                .andExpect(jsonPath("$.issuer").value(ISSUER))
                .andExpect(jsonPath("$.jwks_uri").value(ISSUER + "/.well-known/jwks.json"));
        mvc.perform(get("/api/users/me").header("X-Dev-User", "spoof").header("X-Dev-Roles", "ADMIN"))
                .andExpect(status().isUnauthorized());
        mvc.perform(patch("/api/users/me").header("Authorization", bearer).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsBytes(Map.of("phoneNumber", "+94112233445"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.phoneNumber").value("+94112233445"));
        mvc.perform(patch("/api/users/me").header("Authorization", bearer).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsBytes(Map.of("fullName", "Changed User"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.phoneNumber").value("+94112233445"));
        mvc.perform(get("/api/admin/users").header("Authorization", bearer)).andExpect(status().isForbidden());

        String adminEmail = email();
        register(adminEmail);
        jdbc.update("UPDATE users SET role = 'ROLE_ADMIN' WHERE email = ?", adminEmail);
        var admin = body(send("/login", Map.of("email", adminEmail, "password", PASSWORD)).andExpect(status().isOk()));
        mvc.perform(patch("/api/admin/users/{id}/role", user.path("user").path("id").asText())
                        .header("Authorization", "Bearer " + admin.path("accessToken").asText())
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(Map.of("role", "ROLE_ORGANIZER"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("ROLE_ORGANIZER"));
        send("/refresh", Map.of("refreshToken", user.path("refreshToken").asText())).andExpect(status().isOk())
                .andExpect(jsonPath("$.user.role").value("ROLE_ORGANIZER"));
    }

    private JsonNode register(String email) throws Exception {
        return body(send("/register", Map.of("email", email, "password", PASSWORD, "fullName", "Test User"))
                .andExpect(status().isCreated()));
    }

    private ResultActions send(String path, Map<String, String> data) throws Exception {
        return mvc.perform(post("/api/auth" + path).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsBytes(data)));
    }

    private JsonNode body(ResultActions response) throws Exception {
        return json.readTree(response.andReturn().getResponse().getContentAsByteArray());
    }

    private static String email() {
        return UUID.randomUUID() + "@example.com";
    }
}
