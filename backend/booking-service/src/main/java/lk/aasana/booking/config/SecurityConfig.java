package lk.aasana.booking.config;

import lk.aasana.common.security.ResourceServerSecurityConfig;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

@Configuration(proxyBeanMethods = false)
@Import(ResourceServerSecurityConfig.class)
class SecurityConfig {
}
