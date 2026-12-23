package lk.aasana.ticketaudit.consumer;

import io.awspring.cloud.sqs.annotation.SqsListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.sqs.model.Message;

@Component
@ConditionalOnProperty(name = "aasana.audit.listeners-enabled", havingValue = "true", matchIfMissing = true)
class SqsListeners {
    private final BookingEventConsumer bookings;
    private final BookingDlqConsumer dlq;

    SqsListeners(BookingEventConsumer bookings, BookingDlqConsumer dlq) {
        this.bookings = bookings;
        this.dlq = dlq;
    }

    @SqsListener(value = "${aasana.audit.booking-queue-url}", id = "ticket-bookings", factory = "ticketListenerFactory",
            maxConcurrentMessages = "6", maxMessagesPerPoll = "6")
    public void booking(String body, Message original) {
        bookings.consume(original);
    }

    @SqsListener(value = "${aasana.audit.dlq-url}", id = "ticket-booking-dlq", factory = "ticketListenerFactory",
            maxConcurrentMessages = "2", maxMessagesPerPoll = "2")
    public void deadLetter(String body, Message original) {
        dlq.consume(original);
    }
}
