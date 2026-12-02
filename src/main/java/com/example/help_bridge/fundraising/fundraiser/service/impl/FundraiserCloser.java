package com.example.help_bridge.fundraising.fundraiser.service.impl;

import com.example.help_bridge.fundraising.fundraiser.entity.AssignmentStatus;
import com.example.help_bridge.fundraising.fundraiser.entity.Fundraiser;
import com.example.help_bridge.fundraising.fundraiser.entity.FundraiserStatus;
import com.example.help_bridge.fundraising.fundraiser.event.FundraiserClosedEvent;
import com.example.help_bridge.fundraising.fundraiser.exception.InvalidFundraiserStateException;
import com.example.help_bridge.fundraising.fundraiser.repository.FundraiserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

@Component
@RequiredArgsConstructor
public class FundraiserCloser {

    private final FundraiserRepository fundraiserRepository;
    private final ApplicationEventPublisher eventPublisher;

    public static boolean hasEvidence(Fundraiser fundraiser) {
        return fundraiser.getEvidences() != null && !fundraiser.getEvidences().isEmpty();
    }

    public void close(Fundraiser fundraiser) {
        if (fundraiser.getStatus() == FundraiserStatus.CLOSED) {
            throw new InvalidFundraiserStateException("This fundraiser is already closed!");
        }
        if (!hasEvidence(fundraiser)) {
            throw new InvalidFundraiserStateException("Cannot close a fundraiser without attached evidence!");
        }
        LocalDateTime now = LocalDateTime.now();
        fundraiser.setStatus(FundraiserStatus.CLOSED);
        fundraiser.setClosedAt(now);
        if (fundraiser.getAssignments() != null) {
            fundraiser.getAssignments().stream()
                    .filter(assignment -> assignment.getStatus() == AssignmentStatus.ACTIVE)
                    .forEach(assignment -> {
                        assignment.setStatus(AssignmentStatus.COMPLETED);
                        assignment.setFinishedAt(now);
                    });
        }
        fundraiserRepository.save(fundraiser);
        eventPublisher.publishEvent(new FundraiserClosedEvent(fundraiser.getId(), fundraiser.getRequestId()));
    }
}
