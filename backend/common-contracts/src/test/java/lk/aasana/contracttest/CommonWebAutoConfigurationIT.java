package lk.aasana.contracttest;

import lk.aasana.common.exception.DomainExceptions.SeatAlreadyTakenException;
import lk.aasana.common.web.CorrelationIdFilter;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "logging.level.lk.aasana.common.exception.GlobalExceptionHandler=OFF",
        "spring.mvc.problemdetails.enabled=true"
})
@AutoConfigureMockMvc
class CommonWebAutoConfigurationIT {
    @Autowired
    private MockMvc mvc;

    @Test
    void exposesCorrelationIdToControllersAndRestoresMdcAfterRequest() throws Exception {
        MDC.put(CorrelationIdFilter.MDC_KEY, "outer-context");
        try {
            mvc.perform(get("/test/correlation").header(CorrelationIdFilter.HEADER_NAME, "request-123"))
                    .andExpect(status().isOk())
                    .andExpect(header().string(CorrelationIdFilter.HEADER_NAME, "request-123"))
                    .andExpect(content().string("request-123"));

            assertThat(MDC.get(CorrelationIdFilter.MDC_KEY)).isEqualTo("outer-context");
        } finally {
            MDC.remove(CorrelationIdFilter.MDC_KEY);
        }
    }

    @Test
    void returnsCorrelatedProblemDetailForSeatConflict() throws Exception {
        mvc.perform(get("/test/seat-conflict").header(CorrelationIdFilter.HEADER_NAME, "request-456"))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(header().string(CorrelationIdFilter.HEADER_NAME, "request-456"))
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.detail").value("The seat is no longer available."))
                .andExpect(jsonPath("$.instance").value("/test/seat-conflict"))
                .andExpect(jsonPath("$.correlationId").value("request-456"));
    }

    @Test
    void replacesAmbiguousCorrelationHeaderOnMvcErrors() throws Exception {
        MvcResult result = mvc.perform(get("/test/required-header")
                        .header(CorrelationIdFilter.HEADER_NAME, "first", "second"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andReturn();

        String correlationId = result.getResponse().getHeader(CorrelationIdFilter.HEADER_NAME);
        assertThat(correlationId).isEqualTo(UUID.fromString(correlationId).toString());
        jsonPath("$.correlationId").value(correlationId).match(result);
        assertThat(MDC.get(CorrelationIdFilter.MDC_KEY)).isNull();
    }

    @Test
    void returnsSafeProblemDetailForUnexpectedErrors() throws Exception {
        mvc.perform(get("/test/unexpected"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(header().exists(CorrelationIdFilter.HEADER_NAME))
                .andExpect(jsonPath("$.detail").value("An unexpected error occurred."))
                .andExpect(jsonPath("$.correlationId").isString());
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration(exclude = SecurityAutoConfiguration.class)
    @Import(TestController.class)
    static class TestApplication {
    }

    @RestController
    static class TestController {
        @GetMapping("/test/correlation")
        String correlation() {
            return MDC.get(CorrelationIdFilter.MDC_KEY);
        }

        @GetMapping("/test/seat-conflict")
        void seatConflict() {
            throw new SeatAlreadyTakenException();
        }

        @GetMapping("/test/required-header")
        String requiredHeader(@RequestHeader("X-Required") String value) {
            return value;
        }

        @GetMapping("/test/unexpected")
        void unexpected() {
            throw new IllegalStateException("Internal diagnostic information");
        }
    }
}
