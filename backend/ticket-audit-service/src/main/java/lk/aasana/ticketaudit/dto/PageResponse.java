package lk.aasana.ticketaudit.dto;

import lk.aasana.common.exception.DomainExceptions.InvalidRequestException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import java.util.List;

public record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages) {
    public PageResponse {
        content = List.copyOf(content);
    }

    public static PageRequest request(int page, int size) {
        PageRequest request = PageRequest.of(page, size, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
        if (request.getOffset() > Integer.MAX_VALUE) {
            throw new InvalidRequestException("The requested page offset is too large.");
        }
        return request;
    }

    public static <T> PageResponse<T> from(Page<T> result) {
        return new PageResponse<>(result.getContent(), result.getNumber(), result.getSize(),
                result.getTotalElements(), result.getTotalPages());
    }
}
