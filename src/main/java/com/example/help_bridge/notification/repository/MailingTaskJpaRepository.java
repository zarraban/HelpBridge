package com.example.help_bridge.notification.repository;

import com.example.help_bridge.notification.entity.MailingStatus;
import com.example.help_bridge.notification.entity.MailingTask;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;

@Repository
public interface MailingTaskJpaRepository extends JpaRepository<MailingTask, Long> {

    interface QueueSnapshot {
        long getPendingCount();
        LocalDateTime getOldestCreatedAt();
    }

    @Query("""
            SELECT COUNT(t) AS pendingCount, MIN(t.createdAt) AS oldestCreatedAt
            FROM MailingTask t WHERE t.status = :status
            """)
    QueueSnapshot summarizeQueue(MailingStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM MailingTask t WHERE t.id = :id")
    Optional<MailingTask> findByIdForDelivery(Long id);

    @Modifying
    @Transactional
    @Query("""
            UPDATE MailingTask t SET t.status = :completed, t.finishedAt = :finishedAt
            WHERE t.status = :pending AND t.recipients IS EMPTY
            """)
    int completeEmptyTasks(MailingStatus pending, MailingStatus completed, LocalDateTime finishedAt);
}
