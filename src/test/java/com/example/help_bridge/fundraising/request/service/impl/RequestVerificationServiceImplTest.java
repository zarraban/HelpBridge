package com.example.help_bridge.fundraising.request.service.impl;

import com.example.help_bridge.fundraising.request.dto.request.RequestVerificationDto;
import com.example.help_bridge.fundraising.request.entity.AssistanceType;
import com.example.help_bridge.fundraising.request.entity.Request;
import com.example.help_bridge.fundraising.request.entity.RequestStatus;
import com.example.help_bridge.fundraising.request.exception.InvalidRequestStateException;
import com.example.help_bridge.fundraising.request.exception.RequestNotFoundException;
import com.example.help_bridge.fundraising.request.repository.RequestRepository;
import com.example.help_bridge.fundraising.request.service.RequestVerificationServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RequestVerificationServiceImplTest {

    @Mock
    private RequestRepository requestRepository;

    @Mock
    private org.springframework.context.ApplicationEventPublisher eventPublisher;

    private RequestVerificationServiceImpl verificationService;
    private Request pendingRequest;

    @BeforeEach
    void setUp() {
        verificationService = new RequestVerificationServiceImpl(requestRepository, eventPublisher);
        pendingRequest = new Request(new com.example.help_bridge.fundraising.user.entity.User("Ivan", "Petrenko", "ivan@test.org", "hash"), new AssistanceType("MEDICAL", "Лікування", 2), BigDecimal.TEN,
                LocalDate.now().plusDays(5), "s", "n", "inst", "A-1", true);
    }

    @Test
    void reviewRequest_whenApproved_transitionsToNewAndSaves() {
        when(requestRepository.findById(1L)).thenReturn(Optional.of(pendingRequest));

        verificationService.reviewRequest(1L, new RequestVerificationDto(true, "ok"));

        assertThat(pendingRequest.getStatus()).isEqualTo(RequestStatus.NEW);
        verify(requestRepository).save(pendingRequest);
        verify(eventPublisher).publishEvent(new com.example.help_bridge.fundraising.request.event.RequestStatusChangedEvent(
                null, "ivan@test.org", "Ivan Petrenko", RequestStatus.NEW, "ok"));
    }

    @Test
    void reviewRequest_whenRejected_marksRejectedAndSaves() {
        when(requestRepository.findById(1L)).thenReturn(Optional.of(pendingRequest));

        verificationService.reviewRequest(1L, new RequestVerificationDto(false, "fraud"));

        assertThat(pendingRequest.getStatus()).isEqualTo(RequestStatus.REJECTED);
        verify(requestRepository).save(pendingRequest);
        verify(requestRepository, never()).deleteById(any());
    }

    @Test
    void reviewRequest_whenRejectingAlreadyBookedRequest_throwsAndKeepsIt() {
        pendingRequest.approve();
        pendingRequest.transitionTo(RequestStatus.IN_PROGRESS);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(pendingRequest));

        assertThatThrownBy(() ->
                verificationService.reviewRequest(1L, new RequestVerificationDto(false, "late")))
                .isInstanceOf(InvalidRequestStateException.class);

        assertThat(pendingRequest.getStatus()).isEqualTo(RequestStatus.IN_PROGRESS);
        verify(requestRepository, never()).deleteById(any());
        verify(requestRepository, never()).save(any());
    }

    @Test
    void reviewRequest_whenApprovingAlreadyApprovedRequest_throwsInvalidState() {
        pendingRequest.approve();
        when(requestRepository.findById(1L)).thenReturn(Optional.of(pendingRequest));

        assertThatThrownBy(() ->
                verificationService.reviewRequest(1L, new RequestVerificationDto(true, null)))
                .isInstanceOf(InvalidRequestStateException.class);

        verify(requestRepository, never()).save(any());
    }

    @Test
    void reviewRequest_whenRequestMissing_throwsNotFound() {
        when(requestRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> verificationService.reviewRequest(99L, new RequestVerificationDto(true, null)))
                .isInstanceOf(RequestNotFoundException.class);
    }
}