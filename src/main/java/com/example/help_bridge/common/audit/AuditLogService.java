package com.example.help_bridge.common.audit;

import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Page;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuditLogService {

    private final AuditLogRepository repository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void save(AuditLogCommand command) {
        repository.save(toEntity(command));
    }

    @Transactional(readOnly = true)
    public Page<AuditLogEntity> search(String action, String username, boolean failedOnly, Pageable pageable) {
        return repository.search(action, username, failedOnly, pageable);
    }

    @Transactional(readOnly = true)
    public List<String> findDistinctActions() {
        return repository.findDistinctActions();
    }

    private AuditLogEntity toEntity(AuditLogCommand command) {
        return new AuditLogEntity(
                command.action(),
                command.username(),
                command.methodName(),
                command.arguments(),
                command.result(),
                command.occurredAt(),
                command.successful(),
                command.exceptionType(),
                command.exceptionMessage());
    }
}
