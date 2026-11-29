package com.example.help_bridge.users.fundrepresentative.report;

import com.example.help_bridge.fundraising.fund.exception.FundNotFoundException;
import com.example.help_bridge.fundraising.fund.repository.FundRepository;
import com.example.help_bridge.fundraising.fundraiser.repository.FundraiserAssignmentRepository;
import com.example.help_bridge.fundraising.fundraiser.repository.FundraiserRepository;
import com.example.help_bridge.users.volunteer.dto.request.VolunteerStatisticsRequest;
import com.example.help_bridge.users.volunteer.entity.Volunteer;
import com.example.help_bridge.users.volunteer.repository.VolunteerRepository;
import com.example.help_bridge.users.volunteer.security.VolunteerAccessPolicy;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class FundReportServiceImpl implements FundReportService {

    private final FundRepository funds;
    private final FundraiserRepository fundraisers;
    private final FundraiserAssignmentRepository assignments;
    private final VolunteerRepository volunteers;
    private final VolunteerAccessPolicy access;
    private final com.example.help_bridge.fundraising.request.repository.RequestRepository requests;

    @Override
    @Transactional(readOnly = true)
    public FundReportResponse getReport(Long fundId, VolunteerStatisticsRequest period) {
        access.requireViewFund(fundId);
        var fund = funds.findById(fundId).orElseThrow(() -> new FundNotFoundException(fundId));
        LocalDateTime start = period.from().atStartOfDay();
        LocalDateTime end = period.to().plusDays(1).atStartOfDay();

        long closed = fundraisers.countClosedByFundBetween(fundId, start, end);

        Map<Long, Long> counts = new HashMap<>();
        for (Object[] row : assignments.countClosedPerVolunteerByFundBetween(fundId, start, end)) {
            counts.put((Long) row[0], (Long) row[1]);
        }
        // Everyone currently in the fund is ranked, also those with no closed fundraisers in the period.
        // Removed volunteers stay in the ranking if they closed fundraisers in it (marked as inactive).
        List<Volunteer> team = volunteers.findAllByFundIdWithFund(fundId).stream()
                .filter(v -> v.isActive() || counts.getOrDefault(v.getId(), 0L) > 0)
                .toList();
        List<Volunteer> sorted = new ArrayList<>(team);
        sorted.sort(Comparator.<Volunteer>comparingLong(v -> -counts.getOrDefault(v.getId(), 0L))
                .thenComparing(Volunteer::getLastName).thenComparing(Volunteer::getFirstName));

        List<FundReportResponse.VolunteerRank> ranking = new ArrayList<>();
        int place = 0;
        long previous = -1;
        for (int i = 0; i < sorted.size(); i++) {
            Volunteer volunteer = sorted.get(i);
            long count = counts.getOrDefault(volunteer.getId(), 0L);
            if (count != previous) {
                place = i + 1;
                previous = count;
            }
            ranking.add(new FundReportResponse.VolunteerRank(place, volunteer.getId(),
                    volunteer.getFirstName() + " " + volunteer.getLastName(), count, volunteer.isActive()));
        }
        return new FundReportResponse(fundId, fund.getFundName(), period.from(), period.to(), closed, ranking);
    }

    @Override
    @Transactional(readOnly = true)
    public VolunteerReportResponse getVolunteerReport(Long fundId, Long volunteerId, VolunteerStatisticsRequest period) {
        access.requireViewFund(fundId);
        Volunteer volunteer = volunteers.findAllByFundIdWithFund(fundId).stream()
                .filter(v -> v.getId().equals(volunteerId)).findFirst()
                .orElseThrow(() -> new com.example.help_bridge.users.volunteer.exception.VolunteerNotFoundException(
                        "Volunteer with ID '" + volunteerId + "' not found"));
        var closed = assignments.findClosedByVolunteerForFundBetween(volunteerId, fundId,
                period.from().atStartOfDay(), period.to().plusDays(1).atStartOfDay());
        var byRequest = new HashMap<Long, com.example.help_bridge.fundraising.request.entity.Request>();
        requests.findAllById(closed.stream().map(f -> f.getRequestId()).filter(java.util.Objects::nonNull).toList())
                .forEach(r -> byRequest.put(r.getId(), r));
        var items = closed.stream().map(f -> {
            var request = byRequest.get(f.getRequestId());
            return new VolunteerReportResponse.ClosedFundraiser(f.getId(), f.getRequestId(),
                    request == null ? null : request.getInstitutionName(),
                    request == null ? null : request.getAmount(), f.getClosedAt());
        }).toList();
        return new VolunteerReportResponse(volunteerId, volunteer.getFirstName() + " " + volunteer.getLastName(),
                volunteer.isActive(), period.from(), period.to(), items.size(), items);
    }
}
