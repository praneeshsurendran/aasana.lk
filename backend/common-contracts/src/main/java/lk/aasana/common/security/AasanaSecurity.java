package lk.aasana.common.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import lk.aasana.common.web.CorrelationIdFilter;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.oauth2.server.resource.web.access.BearerTokenAccessDeniedHandler;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;

import java.io.IOException;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static lk.aasana.common.constants.SecurityRoleConstants.ROLE_ADMIN;
import static lk.aasana.common.constants.SecurityRoleConstants.ROLE_ATTENDEE;
import static lk.aasana.common.constants.SecurityRoleConstants.ROLE_ORGANIZER;
import static lk.aasana.common.constants.SecurityRoleConstants.ROLE_VENUE_STAFF;

public final class AasanaSecurity {
    private static final Set<String> ROLES = Set.of(ROLE_ATTENDEE, ROLE_ORGANIZER, ROLE_VENUE_STAFF, ROLE_ADMIN);

    private final ObjectMapper json;

    public AasanaSecurity(ObjectMapper json) {
        this.json = json;
    }

    public SecurityFilterChain bearerSecurity(
            HttpSecurity http, JwtDecoder decoder,
            Customizer<AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry> routes)
            throws Exception {
        configure(http, requests -> {
            routes.customize(requests);
            requests.anyRequest().denyAll();
        });
        configureBearer(http, decoder);
        return http.build();
    }

    void configureBearer(HttpSecurity http, JwtDecoder decoder) throws Exception {
        http.oauth2ResourceServer(resourceServer -> resourceServer
                        .authenticationEntryPoint(authenticationEntryPoint())
                        .accessDeniedHandler(accessDeniedHandler())
                        .jwt(jwt -> jwt.decoder(decoder).jwtAuthenticationConverter(jwtAuthenticationConverter())));
    }

    public static JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter roles = new JwtGrantedAuthoritiesConverter();
        roles.setAuthoritiesClaimName("roles");
        roles.setAuthorityPrefix("");
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(jwt -> roles.convert(jwt).stream()
                .filter(authority -> ROLES.contains(authority.getAuthority())).toList());
        return converter;
    }

    public static String subject(Jwt jwt, Authentication authentication) {
        return jwt != null ? jwt.getSubject() : authentication.getName();
    }

    public static JwtDecoder jwtDecoder(String issuer, String jwksUri, String audience) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(jwksUri).jwsAlgorithm(SignatureAlgorithm.RS256).build();
        decoder.setJwtValidator(accessTokenValidator(issuer, audience));
        return decoder;
    }

    public static OAuth2TokenValidator<Jwt> accessTokenValidator(String issuer, String audience) {
        return new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(issuer),
                new JwtClaimValidator<>("token_use", "access"::equals),
                new JwtClaimValidator<List<String>>("aud", values -> values != null && values.contains(audience)),
                new JwtClaimValidator<String>("sub", AasanaSecurity::isUserId),
                new JwtClaimValidator<>("exp", expiry -> expiry != null));
    }

    private static boolean isUserId(String subject) {
        try {
            return subject != null && UUID.fromString(subject).toString().equals(subject);
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    void configure(
            HttpSecurity http,
            Customizer<AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry> routes)
            throws Exception {
        http.csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(AbstractHttpConfigurer::disable)
                .exceptionHandling(errors -> errors.authenticationEntryPoint(authenticationEntryPoint())
                        .accessDeniedHandler(accessDeniedHandler()))
                .authorizeHttpRequests(requests -> {
                    requests.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                            .requestMatchers("/actuator/health", "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**",
                                    "/v3/api-docs.yaml").permitAll()
                            .requestMatchers("/actuator/metrics", "/actuator/metrics/**").hasAuthority(ROLE_ADMIN);
                    routes.customize(requests);
                });
    }

    static List<GrantedAuthority> authorities(Collection<?> names) {
        return names.stream().filter(String.class::isInstance).map(String.class::cast).map(String::strip)
                .map(name -> name.startsWith("ROLE_") ? name : "ROLE_" + name)
                .filter(ROLES::contains).distinct()
                .<GrantedAuthority>map(SimpleGrantedAuthority::new).toList();
    }

    private AuthenticationEntryPoint authenticationEntryPoint() {
        BearerTokenAuthenticationEntryPoint bearer = new BearerTokenAuthenticationEntryPoint();
        return (request, response, exception) -> {
            bearer.commence(request, response, exception);
            writeProblem(request, response, "Authentication is required.");
        };
    }

    private AccessDeniedHandler accessDeniedHandler() {
        BearerTokenAccessDeniedHandler bearer = new BearerTokenAccessDeniedHandler();
        return (request, response, exception) -> {
            bearer.handle(request, response, exception);
            writeProblem(request, response, "Access is denied.");
        };
    }

    private void writeProblem(HttpServletRequest request, HttpServletResponse response, String detail)
            throws IOException {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatusCode.valueOf(response.getStatus()), detail);
        problem.setProperty(CorrelationIdFilter.MDC_KEY, request.getAttribute(CorrelationIdFilter.REQUEST_ATTRIBUTE));
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        json.writeValue(response.getOutputStream(), problem);
    }
}
