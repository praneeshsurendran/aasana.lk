package lk.aasana.inventory;

import com.fasterxml.jackson.databind.ObjectMapper;
import lk.aasana.common.autoconfigure.CommonWebAutoConfiguration;
import lk.aasana.inventory.config.BookingAccess;
import lk.aasana.inventory.config.SecurityConfig;
import lk.aasana.inventory.controller.SeatInventoryController;
import lk.aasana.inventory.dto.SeatHoldRequest;
import lk.aasana.inventory.service.SeatInventoryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = SeatInventoryController.class, properties = "aasana.inventory.booking-token=test-booking-token")
@Import({SecurityConfig.class, BookingAccess.class})
@ImportAutoConfiguration(CommonWebAutoConfiguration.class)
@ActiveProfiles({"aws", "dev"})
class AwsInventorySecurityIT {
    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper json;
    @MockitoBean
    private JwtDecoder decoder;
    @MockitoBean
    private SeatInventoryService service;

    @Test
    void requiresBothAnAttendeeJwtAndTheBookingCredentialToConfirm() throws Exception {
        SeatHoldRequest request = new SeatHoldRequest(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
        when(decoder.decode("attendee-token")).thenReturn(Jwt.withTokenValue("attendee-token")
                .header("alg", "RS256").subject("93bdc051-ab7a-4c18-8aea-bc1b24f1ff60").expiresAt(Instant.now().plusSeconds(600))
                .claim("roles", List.of("ROLE_ATTENDEE")).build());

        mvc.perform(confirm(request).header("Authorization", "Bearer attendee-token"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.correlationId").isString());
        mvc.perform(confirm(request).header("Authorization", "Bearer attendee-token")
                        .header(BookingAccess.HEADER, "wrong-credential"))
                .andExpect(status().isForbidden());
        mvc.perform(confirm(request).header(BookingAccess.HEADER, "test-booking-token")
                        .header("X-Dev-User", "local-attendee").header("X-Dev-Roles", "ATTENDEE"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(service);

        mvc.perform(confirm(request).header("Authorization", "Bearer attendee-token")
                        .header(BookingAccess.HEADER, "test-booking-token"))
                .andExpect(status().isOk());
        verify(service).confirm(request, "93bdc051-ab7a-4c18-8aea-bc1b24f1ff60");
    }

    private MockHttpServletRequestBuilder confirm(SeatHoldRequest request) throws Exception {
        return post("/api/seats/confirm").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(request));
    }
}
