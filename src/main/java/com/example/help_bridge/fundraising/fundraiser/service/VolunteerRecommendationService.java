package com.example.help_bridge.fundraising.fundraiser.service;

import com.example.help_bridge.fundraising.fundraiser.repository.FundraiserAssignmentRepository;
import com.example.help_bridge.fundraising.fundraiser.spi.FundTeam;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class VolunteerRecommendationService {
    private final FundraiserAssignmentRepository assignments;

    public record Candidate(Long id, String firstName, String lastName, String email,
                            long activeAssignments, boolean recommended) {}

    @Transactional(readOnly = true)
    public List<Candidate> rank(List<FundTeam.Member> candidates) {
        if (candidates.isEmpty()) return List.of();

        Map<Long, Long> workload = new HashMap<>();
        for (Object[] row : assignments.countActiveFundraisersByVolunteerIds(
                candidates.stream().map(FundTeam.Member::id).toList())) {
            workload.put((Long) row[0], ((Number) row[1]).longValue());
        }
        long minimum = candidates.stream().mapToLong(v -> workload.getOrDefault(v.id(), 0L)).min().orElse(0);

        return candidates.stream().map(v -> {
                    long count = workload.getOrDefault(v.id(), 0L);
                    return new Candidate(v.id(), v.firstName(), v.lastName(), v.email(), count, count == minimum);
                })
                .sorted(Comparator.comparingLong(Candidate::activeAssignments))
                .toList();
    }
}
