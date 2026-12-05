package com.example.help_bridge.fundraising.fund.spi;

import com.example.help_bridge.fundraising.fund.dto.response.FundRepresentativeSummary;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface FundRepresentativeDirectory {

    Map<Long, List<FundRepresentativeSummary>> findByFundIds(Collection<Long> fundIds);

    Optional<Long> findFundIdByEmail(String email);

    void removeFromFund(Long fundId, Long representativeId);

    void removeAllOfFund(Long fundId);
}
