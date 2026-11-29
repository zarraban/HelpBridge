package com.example.help_bridge.fundraising.request.service;

import com.example.help_bridge.common.audit.AuditAction;
import com.example.help_bridge.fundraising.request.dto.request.RequestVerificationDto;
import com.example.help_bridge.fundraising.request.entity.Request;
import com.example.help_bridge.fundraising.request.exception.RequestNotFoundException;
import com.example.help_bridge.fundraising.request.repository.RequestRepository;
import com.example.help_bridge.fundraising.request.event.RequestStatusChangedEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class RequestVerificationServiceImpl implements RequestVerificationService {

    private final RequestRepository requestRepository;
    private final ApplicationEventPublisher eventPublisher;

    public RequestVerificationServiceImpl(RequestRepository requestRepository, ApplicationEventPublisher eventPublisher) {
        this.requestRepository = requestRepository;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @AuditAction("REQUEST_REVIEWED")
    public void reviewRequest(Long id, RequestVerificationDto reviewRequest) {
        Request request = requestRepository.findById(id)
                .orElseThrow(() -> new RequestNotFoundException(id));

        if (Boolean.TRUE.equals(reviewRequest.approved())) {
            request.approve();
        } else {
            request.reject(reviewRequest.comment());
        }
        requestRepository.save(request);
        eventPublisher.publishEvent(RequestStatusChangedEvent.of(request, reviewRequest.comment()));
    }
}
