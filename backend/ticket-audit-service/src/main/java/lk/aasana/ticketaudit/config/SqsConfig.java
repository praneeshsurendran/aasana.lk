package lk.aasana.ticketaudit.config;

import io.awspring.cloud.sqs.config.SqsMessageListenerContainerFactory;
import io.awspring.cloud.sqs.listener.QueueNotFoundStrategy;
import io.awspring.cloud.sqs.listener.acknowledgement.handler.AcknowledgementMode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.Assert;
import software.amazon.awssdk.services.sqs.SqsAsyncClient;

@Configuration(proxyBeanMethods = false)
class SqsConfig {
    @Bean
    SqsMessageListenerContainerFactory<Object> ticketListenerFactory(SqsAsyncClient sqs) {
        return SqsMessageListenerContainerFactory.builder().sqsAsyncClient(sqs)
                .configure(options -> options.queueNotFoundStrategy(QueueNotFoundStrategy.FAIL)
                        .acknowledgementMode(AcknowledgementMode.ON_SUCCESS))
                .build();
    }

    @Bean
    QueueSettings ticketQueues(@Value("${aasana.audit.booking-queue-url}") String bookingQueue,
                                @Value("${aasana.audit.dlq-url}") String dlq) {
        Assert.hasText(bookingQueue, "BOOKING_EVENTS_QUEUE_URL is required.");
        Assert.hasText(dlq, "BOOKING_DLQ_URL is required.");
        Assert.isTrue(!bookingQueue.equals(dlq), "The booking queue and DLQ must be distinct.");
        return new QueueSettings(bookingQueue, dlq);
    }
}
