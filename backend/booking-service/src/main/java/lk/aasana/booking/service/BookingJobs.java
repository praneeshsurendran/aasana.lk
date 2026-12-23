package lk.aasana.booking.service;

import lk.aasana.booking.messaging.BookingOutbox;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "aasana.booking.jobs-enabled", havingValue = "true", matchIfMissing = true)
class BookingJobs {
    private final BookingOutbox outbox;
    private final BookingService bookings;

    BookingJobs(BookingOutbox outbox, BookingService bookings) {
        this.outbox = outbox;
        this.bookings = bookings;
    }

    @Scheduled(fixedDelayString = "${aasana.booking.outbox-delay:1s}")
    void publishEvents() {
        for (int batch = 0; batch < 10; batch++) {
            if (!outbox.publishNext()) {
                return;
            }
        }
    }

    @Scheduled(fixedDelayString = "${aasana.booking.recovery-delay:5s}")
    void reconcile() {
        bookings.reconcilePending();
    }
}
