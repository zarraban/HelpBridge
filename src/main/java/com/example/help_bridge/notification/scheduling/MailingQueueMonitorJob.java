package com.example.help_bridge.notification.scheduling;

import java.time.ZonedDateTime;
import java.time.ZoneId;
import com.example.help_bridge.notification.entity.MailingStatus;
import com.example.help_bridge.notification.repository.MailingTaskJpaRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;

@Slf4j
@Component
class MailingQueueMonitorJob {

    private final MailingTaskJpaRepository taskRepository;
    private final String instanceId;

    MailingQueueMonitorJob(MailingTaskJpaRepository taskRepository,
                           @Value("${helpbridge.scheduling.instance-id:${HOSTNAME:localhost}:${server.port:8080}}")
                           String instanceId) {
        this.taskRepository = taskRepository;
        this.instanceId = instanceId;
    }

    @Scheduled(cron = "${helpbridge.scheduling.mailing-queue.cron:0 */5 * * * *}", zone = "UTC")
    public void report() {
        var snapshot = taskRepository.summarizeQueue(MailingStatus.PENDING);
        LocalDateTime oldest = snapshot.getOldestCreatedAt();
        log.info("job=mailing-queue-monitor instance={} pendingCount={} oldestPendingSeconds={}",
                instanceId, snapshot.getPendingCount(), oldest == null ? "none"
                        : Math.max(0, Duration.between(oldest.atZone(ZoneId.systemDefault()), ZonedDateTime.now()).toSeconds()));
    }
}
