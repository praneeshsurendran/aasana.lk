package lk.aasana.ticketaudit.repository;

import lk.aasana.ticketaudit.entity.DlqRecord;
import lk.aasana.ticketaudit.entity.DlqStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface DlqRepository extends JpaRepository<DlqRecord, UUID> {
    Page<DlqRecord> findByStatus(DlqStatus status, Pageable pageable);
}
