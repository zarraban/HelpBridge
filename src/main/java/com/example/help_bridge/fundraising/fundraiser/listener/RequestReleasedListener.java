package com.example.help_bridge.fundraising.fundraiser.listener;

import com.example.help_bridge.fundraising.fundraiser.entity.AssignmentStatus;
import com.example.help_bridge.fundraising.fundraiser.entity.FundraiserStatus;
import com.example.help_bridge.fundraising.fundraiser.exception.InvalidFundraiserStateException;
import com.example.help_bridge.fundraising.fundraiser.repository.FundraiserRepository;
import com.example.help_bridge.fundraising.request.event.RequestReleasedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/** When a fund gives a request back, its fundraiser is cancelled (never deleted, so the history stays). */
@Component
public class RequestReleasedListener {

    static final String RETURN_REASON = "Фонд скасував бронювання заявки";

    private final FundraiserRepository fundraiserRepository;

    public RequestReleasedListener(FundraiserRepository fundraiserRepository) {
        this.fundraiserRepository = fundraiserRepository;
    }

    @EventListener
    public void onRequestReleased(RequestReleasedEvent event) {
        fundraiserRepository.findFirstByRequestIdOrderByIdAsc(event.requestId()).ifPresent(fundraiser -> {
            if (fundraiser.getEvidences() != null && !fundraiser.getEvidences().isEmpty()) {
                throw new InvalidFundraiserStateException(
                        "The booking cannot be cancelled: evidence has already been attached to the fundraiser");
            }
            LocalDateTime now = LocalDateTime.now();
            if (fundraiser.getAssignments() != null) {
                fundraiser.getAssignments().stream()
                        .filter(a -> a.getStatus() == AssignmentStatus.ACTIVE)
                        .forEach(a -> {
                            a.setStatus(AssignmentStatus.RETURNED);
                            a.setReturnReason(RETURN_REASON);
                            a.setFinishedAt(now);
                        });
            }
            fundraiser.setStatus(FundraiserStatus.CANCELLED);
            fundraiserRepository.save(fundraiser);
        });
    }
}
