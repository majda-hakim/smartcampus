package ma.ensa.service;

import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class WaitlistScheduler {

    private final WaitlistService waitlistService;

    @Scheduled(fixedDelayString = "${app.waitlist.process-delay-ms:30000}")
    public void processWaitingEntries() {
        waitlistService.processWaitingEntries();
    }
}
