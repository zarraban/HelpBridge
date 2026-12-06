package com.example.help_bridge.fundraising.fundraiser.listener;

import com.example.help_bridge.fundraising.fundraiser.entity.AssignmentStatus;
import com.example.help_bridge.fundraising.fundraiser.entity.Evidence;
import com.example.help_bridge.fundraising.fundraiser.entity.Fundraiser;
import com.example.help_bridge.fundraising.fundraiser.entity.FundraiserAssignment;
import com.example.help_bridge.fundraising.fundraiser.entity.FundraiserStatus;
import com.example.help_bridge.fundraising.fundraiser.exception.InvalidFundraiserStateException;
import com.example.help_bridge.fundraising.fundraiser.repository.FundraiserRepository;
import com.example.help_bridge.fundraising.request.event.RequestReleasedEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RequestReleasedListenerTest {

    @Mock
    private FundraiserRepository fundraiserRepository;
    @InjectMocks
    private RequestReleasedListener listener;

    private Fundraiser fundraiser() {
        Fundraiser fundraiser = new Fundraiser();
        fundraiser.setStatus(FundraiserStatus.IN_PROGRESS);
        FundraiserAssignment active = new FundraiserAssignment();
        active.setStatus(AssignmentStatus.ACTIVE);
        FundraiserAssignment done = new FundraiserAssignment();
        done.setStatus(AssignmentStatus.COMPLETED);
        fundraiser.setAssignments(new ArrayList<>(List.of(active, done)));
        return fundraiser;
    }

    @Test
    void cancelsTheFundraiserAndReturnsActiveAssignments() {
        Fundraiser fundraiser = fundraiser();
        when(fundraiserRepository.findFirstByRequestIdOrderByIdAsc(5L)).thenReturn(Optional.of(fundraiser));

        listener.onRequestReleased(new RequestReleasedEvent(5L, 2L));

        assertEquals(FundraiserStatus.CANCELLED, fundraiser.getStatus());
        var active = fundraiser.getAssignments().getFirst();
        assertEquals(AssignmentStatus.RETURNED, active.getStatus());
        assertNotNull(active.getFinishedAt());
        assertEquals(AssignmentStatus.COMPLETED, fundraiser.getAssignments().get(1).getStatus());
        verify(fundraiserRepository).save(fundraiser);
    }

    @Test
    void refusesOnceEvidenceIsAttached() {
        Fundraiser fundraiser = fundraiser();
        fundraiser.setEvidences(List.of(new Evidence()));
        when(fundraiserRepository.findFirstByRequestIdOrderByIdAsc(5L)).thenReturn(Optional.of(fundraiser));

        assertThrows(InvalidFundraiserStateException.class,
                () -> listener.onRequestReleased(new RequestReleasedEvent(5L, 2L)));

        assertEquals(FundraiserStatus.IN_PROGRESS, fundraiser.getStatus());
        verify(fundraiserRepository, never()).save(fundraiser);
    }

    @Test
    void requestWithoutFundraiserIsFine() {
        when(fundraiserRepository.findFirstByRequestIdOrderByIdAsc(5L)).thenReturn(Optional.empty());

        assertDoesNotThrow(() -> listener.onRequestReleased(new RequestReleasedEvent(5L, 2L)));
        verify(fundraiserRepository, never()).save(any());
    }
}
