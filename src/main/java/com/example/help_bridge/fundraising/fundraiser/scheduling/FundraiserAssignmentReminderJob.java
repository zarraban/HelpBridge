package com.example.help_bridge.fundraising.fundraiser.scheduling;

import com.example.help_bridge.fundraising.fundraiser.entity.AssignmentStatus;
import com.example.help_bridge.fundraising.fundraiser.entity.FundraiserStatus;
import com.example.help_bridge.fundraising.fundraiser.repository.FundraiserRepository;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.core.LockAssert;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

@Slf4j
@Component
public class FundraiserAssignmentReminderJob {

    private final FundraiserRepository fundraiserRepository;
    private final Duration pendingAge;
    private final String instanceId;

    FundraiserAssignmentReminderJob(FundraiserRepository fundraiserRepository,
                                    @Value("${helpbridge.scheduling.fundraiser-reminder.pending-age:PT24H}")
                                    Duration pendingAge,
                                    @Value("${helpbridge.scheduling.instance-id:${HOSTNAME:localhost}:${server.port:8080}}")
                                    String instanceId) {
        this.fundraiserRepository = fundraiserRepository;
        this.pendingAge = pendingAge;
        this.instanceId = instanceId;
    }

    @Scheduled(cron = "${helpbridge.scheduling.fundraiser-reminder.cron:0 15 * * * *}", zone = "UTC")
    @SchedulerLock(name = "fundraiser-assignment-reminder",
            lockAtLeastFor = "${helpbridge.scheduling.fundraiser-reminder.lock-at-least-for:PT30S}")
    public void remind() {
        LockAssert.assertLocked();
        LocalDateTime cutoff = LocalDateTime.ofInstant(Instant.now().minus(pendingAge), ZoneId.systemDefault());
        long overdueCount = fundraiserRepository.countAwaitingAssignmentSinceBefore(
                FundraiserStatus.PENDING_ASSIGNMENT, AssignmentStatus.RETURNED, cutoff);

        if (overdueCount > 0) {
            log.info("job=fundraiser-assignment-reminder instance={} overdueCount={} cutoff={} reviewPath=/fundraisers",
                    instanceId, overdueCount, cutoff);
        } else {
            log.debug("job=fundraiser-assignment-reminder instance={} overdueCount=0 cutoff={}", instanceId, cutoff);
        }
    }
}
