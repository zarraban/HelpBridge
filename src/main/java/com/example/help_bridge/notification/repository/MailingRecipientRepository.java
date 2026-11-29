package com.example.help_bridge.notification.repository;

import com.example.help_bridge.notification.entity.MailingRecipient;
import com.example.help_bridge.notification.entity.RecipientStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface MailingRecipientRepository extends JpaRepository<MailingRecipient, Long> {

    interface DeliveryCandidate {
        Long getId();
        Long getTaskId();
        RecipientStatus getStatus();
        int getRetryCount();
    }

    @Query("""
            SELECT r.id AS id, r.task.id AS taskId, r.status AS status, r.retryCount AS retryCount
            FROM MailingRecipient r
            WHERE r.status = :pending OR (r.status = :error AND r.retryCount < :retryLimit)
            ORDER BY r.id
            """)
    List<DeliveryCandidate> findDeliveryCandidates(RecipientStatus pending, RecipientStatus error, int retryLimit,
                                                   Pageable pageable);

    boolean existsByTaskIdAndStatus(Long taskId, RecipientStatus status);

    boolean existsByTaskIdAndStatusAndRetryCountLessThan(Long taskId, RecipientStatus status, int retryLimit);
}
