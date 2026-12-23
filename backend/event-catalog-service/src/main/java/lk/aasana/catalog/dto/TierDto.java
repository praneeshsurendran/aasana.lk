package lk.aasana.catalog.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record TierDto(UUID id, String name, BigDecimal price, String sectionCode) {
}
