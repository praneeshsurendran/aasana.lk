package lk.aasana.ticketaudit.mapper;

import lk.aasana.ticketaudit.dto.AuditLogDto;
import lk.aasana.ticketaudit.dto.DlqRecordDto;
import lk.aasana.ticketaudit.dto.TicketDto;
import lk.aasana.ticketaudit.entity.AuditLog;
import lk.aasana.ticketaudit.entity.DlqRecord;
import lk.aasana.ticketaudit.entity.Ticket;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface TicketAuditMapper {
    @Mapping(target = "qrCodeUrl", expression = "java(\"/api/tickets/\" + ticket.getId() + \"/qr\")")
    TicketDto toDto(Ticket ticket);

    AuditLogDto toDto(AuditLog log);

    DlqRecordDto toDto(DlqRecord record);
}
