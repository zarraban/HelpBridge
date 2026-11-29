package com.example.help_bridge.users.systemadmin.service.impl;

import com.example.help_bridge.fundraising.fund.entity.FundStatus;
import com.example.help_bridge.fundraising.fund.exception.FundNotFoundException;
import com.example.help_bridge.fundraising.fund.repository.FundRepository;
import com.example.help_bridge.fundraising.fund.spi.FundReviewRegistry;
import com.example.help_bridge.users.systemadmin.exception.SystemAdminNotFoundException;
import com.example.help_bridge.users.systemadmin.repository.SystemAdminRepository;
import com.example.help_bridge.users.verification.entity.VerificationAct;
import com.example.help_bridge.users.verification.repository.VerificationActRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Optional;

@Component
@RequiredArgsConstructor
@Transactional
class FundReviewRegistryImpl implements FundReviewRegistry {

    private final VerificationActRepository acts;
    private final SystemAdminRepository admins;
    private final FundRepository funds;

    @Override
    public void recordDecision(Long fundId, Long adminId, FundStatus decision, String comment) {
        var admin = admins.findById(adminId).orElseThrow(() -> new SystemAdminNotFoundException(adminId));
        var fund = funds.findById(fundId).orElseThrow(() -> new FundNotFoundException(fundId));
        acts.save(new VerificationAct(fund, admin, LocalDate.now(), decision, comment));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<String> latestComment(Long fundId) {
        return acts.findFirstByFundIdOrderByIdDesc(fundId).map(VerificationAct::getComment);
    }

    @Override
    public void removeAllOfFund(Long fundId) {
        acts.deleteByFundId(fundId);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Long> findAdminIdByEmail(String email) {
        return admins.findByEmail(email).map(admin -> admin.getId());
    }
}
