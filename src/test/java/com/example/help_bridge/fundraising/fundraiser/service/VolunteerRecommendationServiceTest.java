package com.example.help_bridge.fundraising.fundraiser.service;

import com.example.help_bridge.fundraising.fundraiser.repository.FundraiserAssignmentRepository;
import com.example.help_bridge.fundraising.fundraiser.spi.FundTeam;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class VolunteerRecommendationServiceTest {
    private final FundraiserAssignmentRepository assignments = mock(FundraiserAssignmentRepository.class);
    private final VolunteerRecommendationService service = new VolunteerRecommendationService(assignments);

    private FundTeam.Member member(long id) {
        return new FundTeam.Member(id, "Волонтер", "№" + id, id + "@example.test");
    }

    @Test
    void recommendsAllZeroLoadCandidatesBeforeBusyVolunteers() {
        when(assignments.countActiveFundraisersByVolunteerIds(List.of(1L, 2L, 3L)))
                .thenReturn(List.<Object[]>of(new Object[]{2L, 4L}));

        var result = service.rank(List.of(member(1), member(2), member(3)));

        assertThat(result).extracting(VolunteerRecommendationService.Candidate::id).containsExactly(1L, 3L, 2L);
        assertThat(result).extracting(VolunteerRecommendationService.Candidate::activeAssignments).containsExactly(0L, 0L, 4L);
        assertThat(result).extracting(VolunteerRecommendationService.Candidate::recommended).containsExactly(true, true, false);
    }

    @Test
    void recommendsAllTiedMinimumCandidatesWhenEveryoneIsBusy() {
        when(assignments.countActiveFundraisersByVolunteerIds(List.of(1L, 2L, 3L)))
                .thenReturn(List.of(new Object[]{1L, 3L}, new Object[]{2L, 1L}, new Object[]{3L, 1L}));

        var result = service.rank(List.of(member(1), member(2), member(3)));

        assertThat(result).extracting(VolunteerRecommendationService.Candidate::id).containsExactly(2L, 3L, 1L);
        assertThat(result).extracting(VolunteerRecommendationService.Candidate::recommended).containsExactly(true, true, false);
    }

    @Test
    void emptyTeamNeedsNoDatabaseQuery() {
        assertThat(service.rank(List.of())).isEmpty();
        verifyNoInteractions(assignments);
    }
}
