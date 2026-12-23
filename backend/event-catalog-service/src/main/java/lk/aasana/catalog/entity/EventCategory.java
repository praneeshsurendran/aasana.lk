package lk.aasana.catalog.entity;

import java.util.List;
import java.util.Locale;

public enum EventCategory {
    SPORTS("cricket", "rugby", "football", "sport"),
    THEATRE("theatre", "dance", "ballet", "play"),
    FESTIVALS("festival"),
    COMEDY("comedy", "stand-up", "stand up"),
    CONCERTS("concert", "music", "orchestra", "live"),
    OTHER;

    private final List<String> keywords;

    EventCategory(String... keywords) {
        this.keywords = List.of(keywords);
    }

    public List<String> keywords() {
        return keywords;
    }

    public static EventCategory fromTitle(String title) {
        String lower = title.toLowerCase(Locale.ROOT);
        for (var category : values()) {
            if (category.keywords.stream().anyMatch(lower::contains)) {
                return category;
            }
        }
        return OTHER;
    }
}
