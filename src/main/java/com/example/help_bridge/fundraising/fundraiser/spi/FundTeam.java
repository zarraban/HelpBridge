package com.example.help_bridge.fundraising.fundraiser.spi;

import java.util.Collection;
import java.util.List;
import java.util.Map;

public interface FundTeam {

    record Member(Long id, String firstName, String lastName, String email) {}

    List<Member> activeMembers(Long fundId);

    Map<Long, String> names(Long fundId, Collection<Long> volunteerIds);
}
