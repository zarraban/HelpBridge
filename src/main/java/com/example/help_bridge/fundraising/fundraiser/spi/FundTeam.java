package com.example.help_bridge.fundraising.fundraiser.spi;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/** The volunteers of a fund as the fundraiser pages need them; implemented by the users module. */
public interface FundTeam {

    record Member(Long id, String firstName, String lastName, String email) {}

    List<Member> activeMembers(Long fundId);

    /** Display names, removed volunteers included (marked as inactive). */
    Map<Long, String> names(Long fundId, Collection<Long> volunteerIds);
}
