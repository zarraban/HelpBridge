package com.example.help_bridge.common.web;

import com.example.help_bridge.common.audit.AuditLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** Read-only view of the audit log for administrators. */
@Controller
@RequestMapping("/admin/audit")
@PreAuthorize("hasRole('SYSTEM_ADMIN')")
@RequiredArgsConstructor
public class AuditLogWebController {

    static final int PAGE_SIZE = 50;

    private final AuditLogRepository audit;

    @GetMapping
    public String list(@RequestParam(defaultValue = "") String action,
                       @RequestParam(defaultValue = "") String username,
                       @RequestParam(defaultValue = "false") boolean failedOnly,
                       @RequestParam(defaultValue = "1") int page, Model model) {
        var result = audit.search(action.trim(), username.trim(), failedOnly,
                PageRequest.of(Math.max(page, 1) - 1, PAGE_SIZE));
        model.addAttribute("entries", result.getContent());
        model.addAttribute("actions", audit.findDistinctActions());
        model.addAttribute("action", action);
        model.addAttribute("username", username);
        model.addAttribute("failedOnly", failedOnly);
        model.addAttribute("page", result.getNumber() + 1);
        model.addAttribute("totalPages", Math.max(1, result.getTotalPages()));
        model.addAttribute("totalCount", result.getTotalElements());
        return "admin/audit";
    }
}
