package com.example.help_bridge.users.fundrepresentative.report;

import com.example.help_bridge.fundraising.request.security.RequestAccessPolicy;
import com.example.help_bridge.users.volunteer.dto.request.VolunteerStatisticsRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;

import java.time.LocalDate;

@Controller
@PreAuthorize("hasAnyRole('FUND_REPRESENTATIVE', 'SYSTEM_ADMIN')")
@RequiredArgsConstructor
public class FundReportWebController {

    private static final String FUND_ID_ATTRIBUTE = "fundId";

    private final FundReportService reports;
    private final RequestAccessPolicy access;

    @GetMapping("/report")
    @PreAuthorize("hasRole('FUND_REPRESENTATIVE')")
    public String ownReport() {
        Long fundId = access.currentViewer().fundId();
        if (fundId == null) throw new AccessDeniedException("No fund assigned");
        return "redirect:/funds/" + fundId + "/report";
    }

    @GetMapping("/funds/{fundId}/report")
    public String form(@PathVariable Long fundId, Model model) {
        access.currentViewer().requireFundView(fundId);
        model.addAttribute(FUND_ID_ATTRIBUTE, fundId);
        model.addAttribute("form", new VolunteerStatisticsRequest(null, null));
        model.addAttribute("today", LocalDate.now());
        return "funds/report";
    }

    @GetMapping("/funds/{fundId}/report/volunteers/{volunteerId}")
    public String volunteerReport(@PathVariable Long fundId, @PathVariable Long volunteerId,
                                  @Valid @ModelAttribute("form") VolunteerStatisticsRequest form,
                                  BindingResult errors, Model model) {
        access.currentViewer().requireFundView(fundId);
        model.addAttribute(FUND_ID_ATTRIBUTE, fundId);
        if (errors.hasErrors()) {
            return "redirect:/funds/" + fundId + "/report";
        }
        model.addAttribute("report", reports.getVolunteerReport(fundId, volunteerId, form));
        return "funds/volunteer-report";
    }

    @GetMapping(value = "/funds/{fundId}/report", params = "show")
    public String results(@PathVariable Long fundId, @Valid @ModelAttribute("form") VolunteerStatisticsRequest form,
                          BindingResult errors, Model model) {
        access.currentViewer().requireFundView(fundId);
        model.addAttribute(FUND_ID_ATTRIBUTE, fundId);
        model.addAttribute("today", LocalDate.now());
        if (!errors.hasErrors()) {
            model.addAttribute("report", reports.getReport(fundId, form));
        }
        return "funds/report";
    }
}
