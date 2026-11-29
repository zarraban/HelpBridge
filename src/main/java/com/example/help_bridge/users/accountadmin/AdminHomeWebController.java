package com.example.help_bridge.users.accountadmin;

import com.example.help_bridge.common.audit.AuditLogRepository;
import com.example.help_bridge.fundraising.fund.entity.FundStatus;
import com.example.help_bridge.fundraising.fund.repository.FundRepository;
import com.example.help_bridge.fundraising.request.entity.RequestStatus;
import com.example.help_bridge.fundraising.request.repository.RequestRepository;
import com.example.help_bridge.fundraising.user.repository.UserRepository;
import com.example.help_bridge.users.fundrepresentative.repository.FundRepresentativeRepository;
import com.example.help_bridge.users.volunteer.repository.VolunteerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

/** The administrator's cabinet: what is waiting for a decision and where to look next. */
@Controller
@RequestMapping("/admin")
@PreAuthorize("hasRole('SYSTEM_ADMIN')")
@RequiredArgsConstructor
public class AdminHomeWebController {

    private final FundRepository funds;
    private final RequestRepository requests;
    private final UserRepository users;
    private final FundRepresentativeRepository representatives;
    private final VolunteerRepository volunteers;
    private final AuditLogRepository audit;

    @GetMapping
    @Transactional(readOnly = true)
    public String home(Model model) {
        model.addAttribute("pendingFunds", funds.countByStatus(FundStatus.PENDING_APPROVAL));
        model.addAttribute("pendingRequests", requests.countByStatus(RequestStatus.PENDING_VERIFICATION));
        model.addAttribute("blockedAccounts", users.countByBlockedTrue() + representatives.countByBlockedTrue()
                + volunteers.countByBlockedTrue());
        model.addAttribute("failedOperations", audit.countBySuccessfulFalseAndOccurredAtAfter(
                Instant.now().minus(24, ChronoUnit.HOURS)));
        return "admin/home";
    }
}
