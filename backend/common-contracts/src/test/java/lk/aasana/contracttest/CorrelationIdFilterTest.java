package lk.aasana.contracttest;

import lk.aasana.common.web.CorrelationIdFilter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.io.IOException;
import java.util.UUID;

import static lk.aasana.common.web.CorrelationIdFilter.HEADER_NAME;
import static lk.aasana.common.web.CorrelationIdFilter.MDC_KEY;
import static lk.aasana.common.web.CorrelationIdFilter.REQUEST_ATTRIBUTE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CorrelationIdFilterTest {
    private final CorrelationIdFilter filter = new CorrelationIdFilter();

    @ParameterizedTest
    @ValueSource(strings = {"", "contains spaces", "one,two", ".leading-dot"})
    void replacesInvalidClientIds(String invalid) throws Exception {
        var request = new MockHttpServletRequest();
        request.addHeader(HEADER_NAME, invalid);
        var response = new MockHttpServletResponse();

        filter.doFilter(request, response, (incoming, outgoing) -> {
            String correlationId = MDC.get(MDC_KEY);
            assertThat(correlationId).isEqualTo(UUID.fromString(correlationId).toString());
            assertThat(incoming.getAttribute(REQUEST_ATTRIBUTE)).isEqualTo(correlationId);
            assertThat(response.getHeader(HEADER_NAME)).isEqualTo(correlationId);
        });
        assertThat(MDC.get(MDC_KEY)).isNull();
    }

    @Test
    void restoresThePreviousMdcValueWhenTheDownstreamRequestThrows() {
        var request = new MockHttpServletRequest();
        request.addHeader(HEADER_NAME, "incoming-request");
        var response = new MockHttpServletResponse();
        try (var previous = MDC.putCloseable(MDC_KEY, "outer-request")) {
            assertThatThrownBy(() -> filter.doFilter(request, response, (incoming, outgoing) -> {
                assertThat(MDC.get(MDC_KEY)).isEqualTo("incoming-request");
                throw new IOException("connection closed");
            })).isInstanceOf(IOException.class);
            assertThat(MDC.get(MDC_KEY)).isEqualTo("outer-request");
        }
    }
}
