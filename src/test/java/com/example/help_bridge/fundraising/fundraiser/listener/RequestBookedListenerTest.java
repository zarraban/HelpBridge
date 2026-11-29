package com.example.help_bridge.fundraising.fundraiser.listener;

import com.example.help_bridge.fundraising.fundraiser.entity.Fundraiser;
import com.example.help_bridge.fundraising.fundraiser.entity.FundraiserStatus;
import com.example.help_bridge.fundraising.fundraiser.repository.FundraiserRepository;
import com.example.help_bridge.fundraising.request.event.RequestBookedEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RequestBookedListenerTest {

    @Mock
    private FundraiserRepository fundraiserRepository;

    @InjectMocks
    private RequestBookedListener listener;

    @Test
    void onRequestBooked_createsPendingFundraiser() {
        listener.onRequestBooked(new RequestBookedEvent(10L, 2L));

        ArgumentCaptor<Fundraiser> captor = ArgumentCaptor.forClass(Fundraiser.class);
        verify(fundraiserRepository).save(captor.capture());
        assertEquals(10L, captor.getValue().getRequestId());
        assertEquals(FundraiserStatus.PENDING_ASSIGNMENT, captor.getValue().getStatus());
    }

    @Test
    void onRequestBooked_isIdempotent() {
        Fundraiser existing = new Fundraiser();
        existing.setStatus(FundraiserStatus.IN_PROGRESS);
        when(fundraiserRepository.findFirstByRequestIdOrderByIdAsc(10L)).thenReturn(java.util.Optional.of(existing));

        listener.onRequestBooked(new RequestBookedEvent(10L, 2L));

        verify(fundraiserRepository, never()).save(any());
        assertEquals(FundraiserStatus.IN_PROGRESS, existing.getStatus());
    }

    @Test
    void onRequestBooked_reopensTheCancelledFundraiserOfARequestThatWasGivenBack() {
        Fundraiser cancelled = new Fundraiser();
        cancelled.setStatus(FundraiserStatus.CANCELLED);
        when(fundraiserRepository.findFirstByRequestIdOrderByIdAsc(10L)).thenReturn(java.util.Optional.of(cancelled));

        listener.onRequestBooked(new RequestBookedEvent(10L, 3L));

        assertEquals(FundraiserStatus.PENDING_ASSIGNMENT, cancelled.getStatus());
        verify(fundraiserRepository).save(cancelled);
    }
}
