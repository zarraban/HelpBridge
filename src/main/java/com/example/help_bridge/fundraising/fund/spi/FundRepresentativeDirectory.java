package com.example.help_bridge.fundraising.fund.spi;

import com.example.help_bridge.fundraising.fund.dto.response.FundRepresentativeSummary;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** What the fund side needs to know about a fund's representatives; implemented by the users module. */
public interface FundRepresentativeDirectory {

    /** Representatives grouped by fund id; funds without representatives are simply absent. */
    Map<Long, List<FundRepresentativeSummary>> findByFundIds(Collection<Long> fundIds);

    /** Id of the fund the representative with this e-mail belongs to. */
    Optional<Long> findFundIdByEmail(String email);

    /** Removes one representative from the fund; throws if the fund has no such representative. */
    void removeFromFund(Long fundId, Long representativeId);

    void removeAllOfFund(Long fundId);
}
