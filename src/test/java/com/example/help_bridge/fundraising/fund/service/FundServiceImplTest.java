package com.example.help_bridge.fundraising.fund.service;

import com.example.help_bridge.fundraising.fund.dto.request.FundCreateRequest;
import com.example.help_bridge.fundraising.fund.dto.request.FundDescriptUpdateRequest;
import com.example.help_bridge.fundraising.fund.dto.request.FundStatusUpdateRequest;
import com.example.help_bridge.fundraising.fund.dto.response.FundResponse;
import com.example.help_bridge.fundraising.fund.entity.Fund;
import com.example.help_bridge.fundraising.fund.entity.FundStatus;
import com.example.help_bridge.fundraising.fund.event.FundStatusChangedEvent;
import com.example.help_bridge.fundraising.fund.exception.DuplicateFundException;
import com.example.help_bridge.fundraising.fund.exception.FundHasRequestsException;
import com.example.help_bridge.fundraising.fund.exception.FundNotFoundException;
import com.example.help_bridge.fundraising.request.repository.RequestRepository;
import com.example.help_bridge.fundraising.fund.exception.InvalidFundStatusTransitionException;
import com.example.help_bridge.fundraising.fund.repository.FundRepository;
import com.example.help_bridge.fundraising.fund.service.impl.FundServiceImpl;
import com.example.help_bridge.fundraising.fund.strategy.FundStatusTransitionHandler;
import com.example.help_bridge.users.fundrepresentative.exception.FundRepresentativeNotFoundException;
import com.example.help_bridge.users.systemadmin.exception.SystemAdminNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FundServiceImplTest {

    @Mock
    private FundRepository fundRepository;

    @Mock
    private FundStatusTransitionHandler approvedHandler;

    @Mock
    private FundStatusTransitionHandler rejectedHandler;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private RequestRepository requestRepository;

    private FundServiceImpl fundService;

    @Mock
    private com.example.help_bridge.fundraising.fund.spi.FundReviewRegistry reviews;

    @Mock
    private com.example.help_bridge.fundraising.fund.spi.FundRepresentativeDirectory representatives;


    @BeforeEach
    void setUp() {
        fundService = new FundServiceImpl(
                fundRepository,
                List.of(approvedHandler, rejectedHandler),
                eventPublisher,
                requestRepository,
                reviews,
                representatives
        );
    }

    private Fund pendingFund() {
        Fund fund = new Fund();
        fund.setId(1L);
        fund.setFundName("Help Bridge");
        fund.setStatus(FundStatus.PENDING_APPROVAL);
        return fund;
    }

    @Test
    void getFundById_returnsFund_whenExists() {
        when(fundRepository.findById(1L)).thenReturn(Optional.of(pendingFund()));

        FundResponse response = fundService.getFundById(1L);

        assertThat(response.id()).isEqualTo(1L);
        assertThat(response.status()).isEqualTo(FundStatus.PENDING_APPROVAL);
    }

    @Test
    void getFundById_throwsNotFound_whenMissing() {
        when(fundRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> fundService.getFundById(99L))
                .isInstanceOf(FundNotFoundException.class);
    }

    @Test
    void getAllFunds_returnsMappedFunds() {
        when(fundRepository.findAll()).thenReturn(List.of(pendingFund()));

        List<FundResponse> result = fundService.getAllFunds();

        assertThat(result).hasSize(1);
        assertThat(result.getFirst().fundName()).isEqualTo("Help Bridge");
        assertThat(result.getFirst().representatives()).isEmpty();
    }

    @Test
    void createFund_setsStatusToPendingApproval() {
        when(fundRepository.save(any(Fund.class))).thenAnswer(invocation -> {
            Fund fund = invocation.getArgument(0);
            fund.setId(1L);
            return fund;
        });

        FundCreateRequest request = new FundCreateRequest(
                "Help Bridge", "12345678",
                "UA123456", "Kyiv, 1", "Kyiv, 2", "+38000000000",
                "info@helpbridge.ua", "https://helpbridge.ua", null
        );

        FundResponse response = fundService.createFund(request);

        assertThat(response.status()).isEqualTo(FundStatus.PENDING_APPROVAL);
        verify(fundRepository).save(any(Fund.class));
    }

    @Test
    void createFund_throwsDuplicate_whenEdrpouExists() {
        when(fundRepository.existsByEdrpou("12345678")).thenReturn(true);

        FundCreateRequest request = new FundCreateRequest(
                "Help Bridge", "12345678",
                "UA123456", "Kyiv, 1", "Kyiv, 2", "+0670000000",
                "info@helpbridge.ua", "https://helpbridge.ua", null
        );

        assertThatThrownBy(() -> fundService.createFund(request))
                .isInstanceOf(DuplicateFundException.class);

        verify(fundRepository, never()).save(any());
    }

    @Test
    void updateFundStatus_approvesFund_dispatchesHandlerAndPublishesEvent() {
        Fund fund = pendingFund();
        when(fundRepository.findById(1L)).thenReturn(Optional.of(fund));
        when(approvedHandler.supports(FundStatus.APPROVED)).thenReturn(true);
        when(rejectedHandler.supports(FundStatus.APPROVED)).thenReturn(false);

        FundResponse response = fundService.updateFundStatus(1L, new FundStatusUpdateRequest(FundStatus.APPROVED, 1L, null));

        assertThat(response.status()).isEqualTo(FundStatus.APPROVED);
        verify(approvedHandler).handle(fund);
        verify(rejectedHandler, never()).handle(any());
        verify(reviews).recordDecision(1L, 1L, FundStatus.APPROVED, null);

        ArgumentCaptor<FundStatusChangedEvent> captor = ArgumentCaptor.forClass(FundStatusChangedEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertThat(captor.getValue().previousStatus()).isEqualTo(FundStatus.PENDING_APPROVAL);
        assertThat(captor.getValue().newStatus()).isEqualTo(FundStatus.APPROVED);
    }

    @Test
    void updateFundStatus_throwsInvalidTransition_whenAlreadyDecided() {
        Fund fund = pendingFund();
        fund.setStatus(FundStatus.APPROVED);
        when(fundRepository.findById(1L)).thenReturn(Optional.of(fund));

        assertThatThrownBy(() -> fundService.updateFundStatus(1L, new FundStatusUpdateRequest(FundStatus.REJECTED, 1L, null)))
                .isInstanceOf(InvalidFundStatusTransitionException.class);

        verify(eventPublisher, never()).publishEvent(any());
        verify(reviews, never()).recordDecision(any(), any(), any(), any());
    }

    @Test
    void updateFundStatus_throwsNotFound_whenFundMissing() {
        when(fundRepository.findById(42L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> fundService.updateFundStatus(42L, new FundStatusUpdateRequest(FundStatus.APPROVED, 1L, null)))
                .isInstanceOf(FundNotFoundException.class);
    }

    @Test
    void updateFundDescription_updatesDescription() {
        Fund fund = pendingFund();
        fund.setStatus(FundStatus.APPROVED);
        when(fundRepository.findById(1L)).thenReturn(Optional.of(fund));

        FundResponse response = fundService.updateFundDescription(1L, new FundDescriptUpdateRequest("New description"));

        assertThat(response.description()).isEqualTo("New description");
    }

    @Test
    void deleteFundById_deletes_whenExists() {
        Fund fund = pendingFund();
        when(fundRepository.findById(1L)).thenReturn(Optional.of(fund));

        fundService.deleteFundById(1L);

        verify(fundRepository).delete(fund);
        verify(reviews).removeAllOfFund(1L);
        verify(representatives).removeAllOfFund(1L);
    }

    @Test
    void deleteFundById_throwsConflict_whenFundHasRequests() {
        Fund fund = pendingFund();
        when(fundRepository.findById(1L)).thenReturn(Optional.of(fund));
        when(requestRepository.existsByFundId(1L)).thenReturn(true);

        assertThatThrownBy(() -> fundService.deleteFundById(1L))
                .isInstanceOf(FundHasRequestsException.class);

        verify(fundRepository, never()).delete(any());
        verify(reviews, never()).removeAllOfFund(any());
    }

    @Test
    void deleteFundById_throwsNotFound_whenMissing() {
        when(fundRepository.findById(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> fundService.deleteFundById(1L))
                .isInstanceOf(FundNotFoundException.class);

        verify(fundRepository, never()).delete(any());
    }

    @Test
    void removeRepresentative_delegatesToDirectory_withoutDeletingTheFund() {
        when(fundRepository.existsById(1L)).thenReturn(true);

        fundService.removeRepresentative(1L, 10L);

        verify(representatives).removeFromFund(1L, 10L);
        verify(fundRepository, never()).delete(any());
        verify(fundRepository, never()).deleteById(any());
    }

    @Test
    void removeRepresentative_throwsNotFound_whenFundMissing() {
        when(fundRepository.existsById(1L)).thenReturn(false);

        assertThatThrownBy(() -> fundService.removeRepresentative(1L, 10L))
                .isInstanceOf(FundNotFoundException.class);
        verify(representatives, never()).removeFromFund(any(), any());
    }

    @Test
    void removeRepresentative_throwsNotFound_whenRepresentativeMissing() {
        when(fundRepository.existsById(1L)).thenReturn(true);
        org.mockito.Mockito.doThrow(new FundRepresentativeNotFoundException(10L))
                .when(representatives).removeFromFund(1L, 10L);

        assertThatThrownBy(() -> fundService.removeRepresentative(1L, 10L))
                .isInstanceOf(FundRepresentativeNotFoundException.class);
    }

    @Test
    void updateFundStatus_throwsAdminNotFound_whenAdminMissing() {
        when(fundRepository.findById(1L)).thenReturn(Optional.of(pendingFund()));
        org.mockito.Mockito.doThrow(new SystemAdminNotFoundException(5L))
                .when(reviews).recordDecision(1L, 5L, FundStatus.APPROVED, null);

        assertThatThrownBy(() -> fundService.updateFundStatus(1L, new FundStatusUpdateRequest(FundStatus.APPROVED, 5L, null)))
                .isInstanceOf(SystemAdminNotFoundException.class);

        verify(eventPublisher, never()).publishEvent(any());
        verifyNoInteractions(approvedHandler, rejectedHandler);
    }
}