package lk.aasana.ticketaudit.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "aasana.audit.replay-enabled", havingValue = "true", matchIfMissing = true)
class DlqReplayJob {
    private final DlqReplayService replay;

    DlqReplayJob(DlqReplayService replay) {
        this.replay = replay;
    }

    @Scheduled(fixedDelayString = "${aasana.audit.replay-delay:1s}")
    void publish() {
        for (int sent = 0; sent < 10; sent++) {
            if (!replay.publishNext()) {
                return;
            }
        }
    }
}
