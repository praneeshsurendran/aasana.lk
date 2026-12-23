package lk.aasana.booking.config;

import io.github.resilience4j.common.retry.configuration.RetryConfigCustomizer;
import org.springframework.boot.web.client.RestClientCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.concurrent.ThreadLocalRandom;

@Configuration(proxyBeanMethods = false)
class RestClientConfig {
    @Bean
    RestClientCustomizer inventoryTimeouts() {
        JdkClientHttpRequestFactory requests = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(750)).build());
        requests.setReadTimeout(Duration.ofSeconds(3));
        return builder -> builder.requestFactory(requests);
    }

    @Bean
    RetryConfigCustomizer inventoryJitter() {
        return RetryConfigCustomizer.of("seatInventory", config -> config.intervalFunction(
                attempt -> ThreadLocalRandom.current().nextLong(1 + (100L << Math.min(attempt - 1, 4)))));
    }
}
