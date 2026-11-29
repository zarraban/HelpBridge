package com.example.help_bridge.users.volunteer.service;

import com.example.help_bridge.fundraising.fundraiser.spi.FundTeam;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
class FundTeamImpl implements FundTeam {

    private final VolunteerService volunteers;

    @Override
    public List<Member> activeMembers(Long fundId) {
        return volunteers.getFundVolunteers(fundId).stream()
                .map(v -> new Member(v.id(), v.firstName(), v.lastName(), v.email()))
                .toList();
    }

    @Override
    public Map<Long, String> names(Long fundId, Collection<Long> volunteerIds) {
        return volunteers.getVolunteerNames(fundId, volunteerIds);
    }
}
