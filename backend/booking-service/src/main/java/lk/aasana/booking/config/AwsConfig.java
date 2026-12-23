package lk.aasana.booking.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.core.client.config.ClientOverrideConfiguration;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.eventbridge.EventBridgeClient;
import software.amazon.awssdk.services.sqs.SqsClient;

import java.time.Clock;
import java.time.Duration;

@Configuration(proxyBeanMethods = false)
class AwsConfig {
    private static final ClientOverrideConfiguration REQUEST_LIMITS = ClientOverrideConfiguration.builder()
            .apiCallAttemptTimeout(Duration.ofSeconds(2)).apiCallTimeout(Duration.ofSeconds(5)).build();

    @Bean
    DynamoDbClient dynamoDbClient() {
        return DynamoDbClient.builder().overrideConfiguration(REQUEST_LIMITS).build();
    }

    @Bean
    EventBridgeClient eventBridgeClient() {
        return EventBridgeClient.builder().overrideConfiguration(REQUEST_LIMITS).build();
    }

    @Bean
    SqsClient sqsClient() {
        return SqsClient.builder().overrideConfiguration(REQUEST_LIMITS).build();
    }

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
