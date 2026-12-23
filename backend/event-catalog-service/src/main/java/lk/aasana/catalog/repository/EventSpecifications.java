package lk.aasana.catalog.repository;

import lk.aasana.catalog.dto.EventQuery;
import lk.aasana.catalog.entity.Event;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class EventSpecifications {
    private EventSpecifications() {
    }

    public static Specification<Event> matching(EventQuery filters, String organizerId) {
        return (event, query, builder) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (organizerId != null) {
                predicates.add(builder.equal(event.get("organizerId"), organizerId));
            }
            if (filters.status() != null) {
                predicates.add(builder.equal(event.get("status"), filters.status()));
            }
            if (filters.venueId() != null) {
                predicates.add(builder.equal(event.get("venue").get("id"), filters.venueId()));
            }
            if (StringUtils.hasText(filters.search())) {
                predicates.add(builder.like(builder.lower(event.get("title")), titlePattern(filters.search()), '!'));
            }
            if (filters.from() != null) {
                predicates.add(builder.greaterThanOrEqualTo(event.<Instant>get("eventDate"), filters.from()));
            }
            if (filters.to() != null) {
                predicates.add(builder.lessThan(event.<Instant>get("eventDate"), filters.to()));
            }
            return builder.and(predicates.toArray(Predicate[]::new));
        };
    }

    private static String titlePattern(String search) {
        String literal = search.strip().toLowerCase(Locale.ROOT)
                .replace("!", "!!")
                .replace("%", "!%")
                .replace("_", "!_");
        return "%" + literal + "%";
    }
}
