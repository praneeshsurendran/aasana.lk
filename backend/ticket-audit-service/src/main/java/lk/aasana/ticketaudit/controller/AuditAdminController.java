package lk.aasana.ticketaudit.controller;

import lk.aasana.common.web.CorrelationIdFilter;
import lk.aasana.ticketaudit.dto.AuditLogDto;
import lk.aasana.ticketaudit.dto.DlqRecordDto;
import lk.aasana.ticketaudit.dto.PageResponse;
import lk.aasana.ticketaudit.entity.DlqStatus;
import lk.aasana.ticketaudit.service.AuditQueryService;
import lk.aasana.ticketaudit.service.DlqReplayService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

import static lk.aasana.common.security.AasanaSecurity.subject;

@RestController
@RequestMapping("/api/audit")
@PreAuthorize("hasRole('ADMIN')")
@SecurityRequirement(name = "bearerAuth")
public class AuditAdminController {
    private final AuditQueryService queries;
    private final DlqReplayService replay;

    public AuditAdminController(AuditQueryService queries, DlqReplayService replay) {
        this.queries = queries;
        this.replay = replay;
    }

    @GetMapping("/logs")
    public ResponseEntity<PageResponse<AuditLogDto>> logs(@RequestParam(required = false) UUID aggregateId,
            @RequestParam(defaultValue = "0") @Min(0) int page, @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(queries.logs(aggregateId, page, size));
    }

    @GetMapping("/dlq")
    public ResponseEntity<PageResponse<DlqRecordDto>> dlq(@RequestParam(required = false) DlqStatus status,
            @RequestParam(defaultValue = "0") @Min(0) int page, @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(queries.dlq(status, page, size));
    }

    @PostMapping("/dlq/{id}/replay")
    public ResponseEntity<DlqRecordDto> replay(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt, Authentication user, HttpServletRequest request) {
        DlqRecordDto record = replay.requestReplay(id, subject(jwt, user),
                (String) request.getAttribute(CorrelationIdFilter.REQUEST_ATTRIBUTE));
        var response = record.status() == DlqStatus.REPLAYED ? ResponseEntity.ok() : ResponseEntity.accepted();
        return response.cacheControl(CacheControl.noStore()).body(record);
    }
}
