package lk.aasana.ticketaudit;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class TicketAuditApplication {
    public static void main(String[] args) {
        SpringApplication.run(TicketAuditApplication.class, args);
    }
}
