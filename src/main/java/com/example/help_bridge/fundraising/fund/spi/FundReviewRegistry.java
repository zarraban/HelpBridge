package com.example.help_bridge.fundraising.fund.spi;

import com.example.help_bridge.fundraising.fund.entity.FundStatus;

import java.util.Optional;

/** Keeps the administrators' decisions about funds; implemented by the users module. */
public interface FundReviewRegistry {

    /** Records the decision; throws if no administrator has this id. */
    void recordDecision(Long fundId, Long adminId, FundStatus decision, String comment);

    Optional<String> latestComment(Long fundId);

    void removeAllOfFund(Long fundId);

    Optional<Long> findAdminIdByEmail(String email);
}
