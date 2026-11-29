package com.example.help_bridge.fundraising.request.listener;

import com.example.help_bridge.fundraising.fundraiser.event.FundraiserClosedEvent;
import com.example.help_bridge.fundraising.request.entity.Request;
import com.example.help_bridge.fundraising.request.entity.RequestStatus;
import com.example.help_bridge.fundraising.request.repository.RequestRepository;
import com.example.help_bridge.fundraising.request.event.RequestStatusChangedEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
public class FundraiserClosedListener {

    private static final Logger log = LoggerFactory.getLogger(FundraiserClosedListener.class);

    private final RequestRepository requestRepository;
    private final ApplicationEventPublisher eventPublisher;

    public FundraiserClosedListener(RequestRepository requestRepository, ApplicationEventPublisher eventPublisher) {
        this.requestRepository = requestRepository;
        this.eventPublisher = eventPublisher;
    }

    /** Runs in the closing transaction, so the fundraiser and its request are closed atomically. */
    @EventListener
    public void onFundraiserClosed(FundraiserClosedEvent event) {
        if (event.requestId() == null) {
            return;
        }
        requestRepository.findById(event.requestId()).ifPresentOrElse(this::close,
                () -> log.warn("Fundraiser {} closed but request {} was not found",
                        event.fundraiserId(), event.requestId()));
    }

    private void close(Request request) {
        if (request.getStatus() == RequestStatus.CLOSED) {
            return;
        }
        request.close();
        requestRepository.save(request);
        eventPublisher.publishEvent(RequestStatusChangedEvent.of(request, null));
    }
}
