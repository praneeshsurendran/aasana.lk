package lk.aasana.ticketaudit.service;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.qrcode.QRCodeWriter;
import lk.aasana.common.exception.DomainExceptions.ResourceNotFoundException;
import lk.aasana.ticketaudit.dto.PageResponse;
import lk.aasana.ticketaudit.dto.TicketDto;
import lk.aasana.ticketaudit.mapper.TicketAuditMapper;
import lk.aasana.ticketaudit.repository.TicketRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.UUID;

@Service
public class TicketService {
    private final TicketRepository tickets;
    private final TicketAuditMapper mapper;

    public TicketService(TicketRepository tickets, TicketAuditMapper mapper) {
        this.tickets = tickets;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public PageResponse<TicketDto> list(String attendeeId, int page, int size) {
        return PageResponse.from(tickets.findByAttendeeId(attendeeId, PageResponse.request(page, size)).map(mapper::toDto));
    }

    public byte[] qrCode(UUID id, String attendeeId) {
        var ticket = tickets.findByIdAndAttendeeId(id, attendeeId)
                .orElseThrow(() -> new ResourceNotFoundException("Ticket was not found."));
        try (var output = new ByteArrayOutputStream()) {
            var matrix = new QRCodeWriter().encode(ticket.getTicketCode().toString(), BarcodeFormat.QR_CODE, 256, 256);
            MatrixToImageWriter.writeToStream(matrix, "PNG", output);
            return output.toByteArray();
        } catch (WriterException | IOException exception) {
            throw new IllegalStateException("Could not render the ticket QR code.", exception);
        }
    }
}
