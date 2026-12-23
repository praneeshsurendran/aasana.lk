package lk.aasana.catalog.repository;

import lk.aasana.catalog.dto.EventQuery;
import lk.aasana.catalog.entity.Event;
import lk.aasana.catalog.entity.EventCategory;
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
                String pattern = containsPattern(filters.search());
                var venue = event.join("venue");
                predicates.add(builder.or(
                        builder.like(builder.lower(event.get("title")), pattern, '!'),
                        builder.like(builder.lower(event.get("description")), pattern, '!'),
                        builder.like(builder.lower(venue.get("name")), pattern, '!'),
                        builder.like(builder.lower(venue.get("city")), pattern, '!')));
            }
            if (filters.category() != null) {
                var title = builder.lower(event.<String>get("title"));
                var category = builder.<String>selectCase();
                for (var option : EventCategory.values()) {
                    if (option == EventCategory.OTHER) {
                        continue;
                    }
                    var keywords = option.keywords().stream()
                            .map(keyword -> builder.like(title, containsPattern(keyword), '!'))
                            .toArray(Predicate[]::new);
                    category.when(builder.or(keywords), option.name());
                }
                predicates.add(builder.equal(category.otherwise(EventCategory.OTHER.name()), filters.category().name()));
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

    private static String containsPattern(String search) {
        String literal = search.strip().toLowerCase(Locale.ROOT)
                .replace("!", "!!")
                .replace("%", "!%")
                .replace("_", "!_");
        return "%" + literal + "%";
    }
}
