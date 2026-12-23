package lk.aasana.ticketaudit.consumer;

public class InvalidBookingEventException extends RuntimeException {
    public InvalidBookingEventException(String message) {
        super(message);
    }

    public InvalidBookingEventException(String message, Throwable cause) {
        super(message, cause);
    }
}
