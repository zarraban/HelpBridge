package com.example.help_bridge.users.accountadmin;

import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;


@Controller
@RequestMapping("/admin")
@PreAuthorize("hasRole('SYSTEM_ADMIN')")
@RequiredArgsConstructor
public class AdminHomeWebController {

    private final AdminDashboardService dashboard;

    @GetMapping
    public String home(Model model) {
        model.addAttribute("dashboard", dashboard.summary());
        return "admin/home";
    }
}
