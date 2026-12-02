package com.example.help_bridge.fundraising.fund.spi;

import com.example.help_bridge.fundraising.fund.entity.FundStatus;

import java.util.Optional;

public interface FundReviewRegistry {

    void recordDecision(Long fundId, Long adminId, FundStatus decision, String comment);

    Optional<String> latestComment(Long fundId);

    void removeAllOfFund(Long fundId);

    Optional<Long> findAdminIdByEmail(String email);
}
