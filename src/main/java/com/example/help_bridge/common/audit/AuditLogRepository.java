package com.example.help_bridge.common.audit;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface AuditLogRepository extends JpaRepository<AuditLogEntity, Long> {

    @Query("""
            SELECT a FROM AuditLogEntity a
            WHERE (:action = '' OR a.action = :action)
              AND (:username = '' OR LOWER(a.username) LIKE LOWER(CONCAT('%', :username, '%')))
              AND (:failedOnly = false OR a.successful = false)
            ORDER BY a.occurredAt DESC, a.id DESC
            """)
    Page<AuditLogEntity> search(@Param("action") String action, @Param("username") String username,
                                @Param("failedOnly") boolean failedOnly, Pageable pageable);

    @Query("SELECT DISTINCT a.action FROM AuditLogEntity a ORDER BY a.action")
    List<String> findDistinctActions();

    long countBySuccessfulFalseAndOccurredAtAfter(Instant since);

    long countByActionAndSuccessfulAndOccurredAtAfter(String action, boolean successful, Instant since);
}
