package lk.aasana.ticketaudit.service;

import lk.aasana.ticketaudit.dto.AuditLogDto;
import lk.aasana.ticketaudit.dto.DlqRecordDto;
import lk.aasana.ticketaudit.dto.PageResponse;
import lk.aasana.ticketaudit.entity.DlqStatus;
import lk.aasana.ticketaudit.mapper.TicketAuditMapper;
import lk.aasana.ticketaudit.repository.AuditLogRepository;
import lk.aasana.ticketaudit.repository.DlqRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class AuditQueryService {
    private final AuditLogRepository logs;
    private final DlqRepository dlq;
    private final TicketAuditMapper mapper;

    public AuditQueryService(AuditLogRepository logs, DlqRepository dlq, TicketAuditMapper mapper) {
        this.logs = logs;
        this.dlq = dlq;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public PageResponse<AuditLogDto> logs(UUID aggregateId, int page, int size) {
        var request = PageResponse.request(page, size);
        var result = aggregateId == null ? logs.findAll(request) : logs.findByAggregateId(aggregateId, request);
        return PageResponse.from(result.map(mapper::toDto));
    }

    @Transactional(readOnly = true)
    public PageResponse<DlqRecordDto> dlq(DlqStatus status, int page, int size) {
        var request = PageResponse.request(page, size);
        var result = status == null ? dlq.findAll(request) : dlq.findByStatus(status, request);
        return PageResponse.from(result.map(mapper::toDto));
    }
}
