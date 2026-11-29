package com.example.help_bridge.notification.scheduling;

import com.example.help_bridge.notification.entity.MailingStatus;
import com.example.help_bridge.notification.entity.RecipientStatus;
import com.example.help_bridge.notification.repository.MailingRecipientRepository;
import com.example.help_bridge.notification.repository.MailingTaskJpaRepository;
import com.example.help_bridge.notification.service.impl.MailingDeliveryService;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.core.LockAssert;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

@Slf4j
@Component
@ConditionalOnProperty(prefix = "helpbridge.mailing", name = "enabled", havingValue = "true")
public class MailingDeliveryJob {

    private final MailingTaskJpaRepository tasks;
    private final MailingRecipientRepository recipients;
    private final MailingDeliveryService deliveryService;
    private final String instanceId;

    MailingDeliveryJob(MailingTaskJpaRepository tasks, MailingRecipientRepository recipients, MailingDeliveryService deliveryService,
                       @Value("${helpbridge.scheduling.instance-id:${HOSTNAME:localhost}:${server.port:8080}}")
                       String instanceId) {
        this.tasks = tasks;
        this.recipients = recipients;
        this.deliveryService = deliveryService;
        this.instanceId = instanceId;
    }

    @Scheduled(cron = "${helpbridge.scheduling.mailing-delivery.cron:0 */10 * * * *}", zone = "UTC")
    @SchedulerLock(name = "mailing-delivery",
            lockAtLeastFor = "${helpbridge.scheduling.mailing-delivery.lock-at-least-for:PT30S}")
    public void deliver() {
        LockAssert.assertLocked();
        int emptyTasks = tasks.completeEmptyTasks(MailingStatus.PENDING, MailingStatus.COMPLETED, LocalDateTime.now());
        var candidates = recipients.findDeliveryCandidates(RecipientStatus.PENDING, RecipientStatus.ERROR,
                MailingDeliveryService.MAX_RETRIES, PageRequest.of(0, 20));

        int processed = 0;
        for (var candidate : candidates) {
            if (deliveryService.deliver(candidate)) {
                processed++;
            }
        }
        log.info("job=mailing-delivery instance={} processedCount={} emptyTasksCompleted={}",
                instanceId, processed, emptyTasks);
    }
}
