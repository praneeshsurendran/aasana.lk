package lk.aasana.common.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

public final class DomainExceptions {
    private DomainExceptions() {
    }

    public static final class ResourceNotFoundException extends ErrorResponseException {
        public ResourceNotFoundException(String detail) {
            super(HttpStatus.NOT_FOUND, ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, detail), null);
        }
    }

    public static class ConflictException extends ErrorResponseException {
        public ConflictException(String detail) {
            super(HttpStatus.CONFLICT, ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, detail), null);
        }
    }

    public static final class SeatAlreadyTakenException extends ConflictException {
        public SeatAlreadyTakenException() {
            super("The seat is no longer available.");
        }
    }

    public static final class InvalidRequestException extends ErrorResponseException {
        public InvalidRequestException(String detail) {
            super(HttpStatus.BAD_REQUEST, ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, detail), null);
        }
    }
}
