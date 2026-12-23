package lk.aasana.ticketaudit.consumer;

import lk.aasana.common.web.CorrelationIdFilter;
import lk.aasana.ticketaudit.service.TicketIssuanceService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.sqs.model.Message;

@Component
public class BookingEventConsumer {
    private static final Logger LOGGER = LoggerFactory.getLogger(BookingEventConsumer.class);
    private final BookingEventParser parser;
    private final TicketIssuanceService issuance;

    public BookingEventConsumer(BookingEventParser parser, TicketIssuanceService issuance) {
        this.parser = parser;
        this.issuance = issuance;
    }

    public void consume(Message message) {
        BookingEventParser.BookingMessage booking;
        try {
            booking = parser.parse(message);
        } catch (InvalidBookingEventException rejected) {
            try (var ignored = MDC.putCloseable(CorrelationIdFilter.MDC_KEY, BookingEventParser.correlationId(message, null))) {
                LOGGER.warn("Rejected booking message {}: {}", message.messageId(), rejected.getMessage());
            }
            throw rejected;
        }
        try (var ignored = MDC.putCloseable(CorrelationIdFilter.MDC_KEY, booking.correlationId())) {
            if (issuance.record(booking)) {
                LOGGER.info("Processed {} for booking {}", booking.type(), booking.bookingId());
            }
        }
    }
}
