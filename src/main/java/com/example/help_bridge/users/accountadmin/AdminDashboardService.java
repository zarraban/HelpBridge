package com.example.help_bridge.users.accountadmin;

import com.example.help_bridge.common.audit.AuditLogRepository;
import com.example.help_bridge.common.audit.LoginAuditAspect;
import com.example.help_bridge.fundraising.fund.entity.FundStatus;
import com.example.help_bridge.fundraising.fund.repository.FundRepository;
import com.example.help_bridge.fundraising.fundraiser.entity.FundraiserStatus;
import com.example.help_bridge.fundraising.fundraiser.repository.FundraiserRepository;
import com.example.help_bridge.fundraising.request.entity.RequestStatus;
import com.example.help_bridge.fundraising.request.repository.RequestRepository;
import com.example.help_bridge.fundraising.user.repository.UserRepository;
import com.example.help_bridge.users.fundrepresentative.repository.FundRepresentativeRepository;
import com.example.help_bridge.users.volunteer.repository.VolunteerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

@Service
@RequiredArgsConstructor
public class AdminDashboardService {

    public record Summary(long pendingFunds, long pendingRequests, long failedOperations, long blockedAccounts,
                          long successfulLogins, long failedLogins, long closedFundraisers) {
    }

    private final FundRepository funds;
    private final RequestRepository requests;
    private final UserRepository users;
    private final FundRepresentativeRepository representatives;
    private final VolunteerRepository volunteers;
    private final AuditLogRepository audit;
    private final FundraiserRepository fundraisers;

    @Transactional(readOnly = true)
    public Summary summary() {
        Instant dayAgo = Instant.now().minus(24, ChronoUnit.HOURS);
        Instant weekAgo = Instant.now().minus(7, ChronoUnit.DAYS);
        return new Summary(
                funds.countByStatus(FundStatus.PENDING_APPROVAL),
                requests.countByStatus(RequestStatus.PENDING_VERIFICATION),
                audit.countBySuccessfulFalseAndOccurredAtAfter(dayAgo),
                users.countByBlockedTrue() + representatives.countByBlockedTrue() + volunteers.countByBlockedTrue(),
                audit.countByActionAndSuccessfulAndOccurredAtAfter(LoginAuditAspect.LOGIN_ACTION, true, weekAgo),
                audit.countByActionAndSuccessfulAndOccurredAtAfter(LoginAuditAspect.LOGIN_ACTION, false, weekAgo),
                fundraisers.countByStatusAndClosedAtAfter(FundraiserStatus.CLOSED, LocalDateTime.now().minusDays(7)));
    }
}
