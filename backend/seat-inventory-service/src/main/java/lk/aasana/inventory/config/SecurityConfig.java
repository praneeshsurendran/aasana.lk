package lk.aasana.inventory.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lk.aasana.common.security.AasanaSecurity;
import lk.aasana.common.security.ResourceServerSecurityConfig;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Configuration(proxyBeanMethods = false)
@Import(ResourceServerSecurityConfig.class)
public class SecurityConfig {
    @Bean
    @Order(1)
    SecurityFilterChain bookingStatusSecurity(HttpSecurity http, JwtDecoder decoder,
                                               ObjectMapper json, BookingAccess bookingAccess) throws Exception {
        var status = PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, BookingAccess.STATUS_PATH);
        http.securityMatcher(status)
                .addFilterBefore(new BookingCredentialFilter(bookingAccess), AnonymousAuthenticationFilter.class);
        return new AasanaSecurity(json).bearerSecurity(http, decoder,
                routes -> routes.requestMatchers(status).hasAuthority(BookingAccess.AUTHORITY));
    }

    private static final class BookingCredentialFilter extends OncePerRequestFilter {
        private final BookingAccess bookingAccess;

        private BookingCredentialFilter(BookingAccess bookingAccess) {
            this.bookingAccess = bookingAccess;
        }

        @Override
        protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws ServletException, IOException {
            if (bookingAccess.accepts(request.getHeader(BookingAccess.HEADER))) {
                var context = SecurityContextHolder.createEmptyContext();
                context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated("booking-service", null,
                        AuthorityUtils.createAuthorityList(BookingAccess.AUTHORITY)));
                SecurityContextHolder.setContext(context);
            }
            chain.doFilter(request, response);
        }
    }
}
