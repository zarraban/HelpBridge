package com.example.help_bridge.fundraising.fundraiser.repository;

import com.example.help_bridge.fundraising.fundraiser.entity.AssignmentStatus;
import com.example.help_bridge.fundraising.fundraiser.entity.Fundraiser;
import com.example.help_bridge.fundraising.fundraiser.entity.FundraiserAssignment;
import com.example.help_bridge.fundraising.fundraiser.entity.FundraiserStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
class FundraiserRepositoryTest {

    @Autowired
    private FundraiserRepository repository;

    @Autowired
    private TestEntityManager em;

    @Test
    void countsOnlyFundraisersContinuouslyPendingBeforeCutoff() {
        LocalDateTime cutoff = LocalDateTime.of(2026, 11, 1, 12, 0);
        LocalDateTime earlier = cutoff.minusDays(1);
        fundraiser(FundraiserStatus.PENDING_ASSIGNMENT, earlier);
        fundraiser(FundraiserStatus.PENDING_ASSIGNMENT, cutoff);
        fundraiser(FundraiserStatus.IN_PROGRESS, earlier);
        fundraiser(FundraiserStatus.CLOSED, earlier);

        Fundraiser returnedEarlier = fundraiser(FundraiserStatus.PENDING_ASSIGNMENT, earlier);
        returnedAssignment(returnedEarlier, cutoff.minusHours(1));

        Fundraiser returnedRecently = fundraiser(FundraiserStatus.PENDING_ASSIGNMENT, earlier);
        returnedAssignment(returnedRecently, cutoff.minusHours(2));
        returnedAssignment(returnedRecently, cutoff);
        em.flush();

        assertThat(repository.countAwaitingAssignmentSinceBefore(
                FundraiserStatus.PENDING_ASSIGNMENT, AssignmentStatus.RETURNED, cutoff)).isEqualTo(2);
    }

    private Fundraiser fundraiser(FundraiserStatus status, LocalDateTime createdAt) {
        Fundraiser fundraiser = new Fundraiser();
        fundraiser.setStatus(status);
        em.persistAndFlush(fundraiser);
        em.getEntityManager().createQuery("UPDATE Fundraiser f SET f.createdAt = :createdAt WHERE f.id = :id")
                .setParameter("createdAt", createdAt)
                .setParameter("id", fundraiser.getId())
                .executeUpdate();
        return fundraiser;
    }

    private void returnedAssignment(Fundraiser fundraiser, LocalDateTime finishedAt) {
        FundraiserAssignment assignment = new FundraiserAssignment();
        assignment.setFundraiser(fundraiser);
        assignment.setStatus(AssignmentStatus.RETURNED);
        assignment.setFinishedAt(finishedAt);
        em.persist(assignment);
    }
}
