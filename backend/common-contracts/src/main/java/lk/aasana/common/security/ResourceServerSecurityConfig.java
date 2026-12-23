package lk.aasana.common.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;

@Configuration(proxyBeanMethods = false)
@EnableWebSecurity
@EnableMethodSecurity
public class ResourceServerSecurityConfig {
    @Bean
    SecurityFilterChain resourceServerSecurity(HttpSecurity http, JwtDecoder decoder, ObjectMapper json,
                                               ObjectProvider<DevelopmentAuthentication> development) throws Exception {
        AasanaSecurity security = new AasanaSecurity(json);
        security.configure(http, routes -> routes
                .requestMatchers(HttpMethod.GET, "/api/events/**", "/api/venues", "/api/venues/{id}").permitAll()
                .requestMatchers(HttpMethod.HEAD, "/api/events/**", "/api/venues", "/api/venues/{id}").permitAll()
                .anyRequest().authenticated());
        security.configureBearer(http, decoder);
        development.ifAvailable(auth -> auth.configure(http));
        return http.build();
    }

    @Bean
    JwtDecoder jwtDecoder(@Value("${app.security.expected-issuer}") String issuer,
                          @Value("${spring.security.oauth2.resourceserver.jwt.jwk-set-uri}") String jwksUri,
                          @Value("${aasana.auth.audience}") String audience) {
        return AasanaSecurity.jwtDecoder(issuer, jwksUri, audience);
    }

    @Configuration(proxyBeanMethods = false)
    @Profile("dev")
    static class DevelopmentConfiguration {
        @Bean
        @Profile("!aws & !prod & !production")
        DevelopmentAuthentication developmentAuthentication() {
            return new DevelopmentAuthentication();
        }
    }

    static class DevelopmentAuthentication {
        void configure(HttpSecurity http) {
            http.addFilterBefore(new DevAuthenticationFilter(), AnonymousAuthenticationFilter.class);
        }
    }
}
