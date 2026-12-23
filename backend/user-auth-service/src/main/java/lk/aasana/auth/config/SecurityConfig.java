package lk.aasana.auth.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import lk.aasana.auth.security.AccessTokens;
import lk.aasana.common.security.AasanaSecurity;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

import java.time.Clock;

import static lk.aasana.common.constants.SecurityRoleConstants.ROLE_ADMIN;

@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
class SecurityConfig {
    @Bean
    SecurityFilterChain authSecurity(HttpSecurity http, AccessTokens tokens, ObjectMapper json) throws Exception {
        return new AasanaSecurity(json).bearerSecurity(http, tokens.decoder(), routes -> routes
                .requestMatchers(HttpMethod.GET, "/.well-known/jwks.json", "/.well-known/openid-configuration").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/auth/register", "/api/auth/login", "/api/auth/google",
                        "/api/auth/refresh", "/api/auth/logout").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/users/me").authenticated()
                .requestMatchers(HttpMethod.PATCH, "/api/users/me").authenticated()
                .requestMatchers(HttpMethod.GET, "/api/admin/users").hasAuthority(ROLE_ADMIN)
                .requestMatchers(HttpMethod.PATCH, "/api/admin/users/{id}/role").hasAuthority(ROLE_ADMIN));
    }

    @Bean
    Clock authClock() {
        return Clock.systemUTC();
    }

    @Bean
    PasswordEncoder authPasswordEncoder() {
        return new BCryptPasswordEncoder(12);
    }
}
