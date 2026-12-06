package com.example.help_bridge.users.accountadmin;

import com.example.help_bridge.common.web.ManagementPages;
import com.example.help_bridge.users.auth.AccountType;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.NoSuchElementException;

@Controller
@RequestMapping("/admin/accounts")
@PreAuthorize("hasRole('SYSTEM_ADMIN')")
@RequiredArgsConstructor
public class AccountAdminWebController {

    private static final String ERROR_ATTRIBUTE = "error";
    private static final String ACCOUNT_NOT_FOUND_MESSAGE = "Обліковий запис не знайдено.";

    private final AccountAdminService accounts;

    @GetMapping
    public String list(@RequestParam(defaultValue = "APPLICANT") AccountType type,
                       @RequestParam(defaultValue = "") String q, Model model) {
        AccountType shown = type == AccountType.SYSTEM_ADMIN ? AccountType.APPLICANT : type;
        model.addAttribute("type", shown);
        model.addAttribute("q", q);
        model.addAttribute("rows", accounts.search(shown, q));
        model.addAttribute("limit", AccountAdminService.LIMIT);
        return "admin/accounts";
    }

    @PostMapping("/{type}/{id}/block")
    public String block(@PathVariable AccountType type, @PathVariable Long id, RedirectAttributes redirect) {
        return change(type, id, true, redirect, "Обліковий запис заблоковано: увійти він більше не зможе.");
    }

    @PostMapping("/{type}/{id}/unblock")
    public String unblock(@PathVariable AccountType type, @PathVariable Long id, RedirectAttributes redirect) {
        return change(type, id, false, redirect, "Обліковий запис розблоковано.");
    }

    @GetMapping("/APPLICANT/{id}/delete")
    public String deleteConfirmation(@PathVariable Long id, Model model, RedirectAttributes redirect) {
        try {
            var row = accounts.find(AccountType.APPLICANT, id);
            return ManagementPages.delete(model, row.name() + " (" + row.email() + ")",
                    "/admin/accounts/APPLICANT/" + id + "/delete", "/admin/accounts?type=APPLICANT");
        } catch (NoSuchElementException e) {
            redirect.addFlashAttribute(ERROR_ATTRIBUTE, ACCOUNT_NOT_FOUND_MESSAGE);
            return "redirect:/admin/accounts?type=APPLICANT";
        }
    }

    @PostMapping("/APPLICANT/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes redirect) {
        try {
            accounts.deleteApplicant(id);
            redirect.addFlashAttribute("message", "Обліковий запис заявника видалено.");
        } catch (AccountAdminService.ApplicantHasRequestsException e) {
            redirect.addFlashAttribute(ERROR_ATTRIBUTE, "У заявника є заявки, тому видалити акаунт не можна. Заблокуйте його.");
        } catch (NoSuchElementException e) {
            redirect.addFlashAttribute(ERROR_ATTRIBUTE, ACCOUNT_NOT_FOUND_MESSAGE);
        }
        return "redirect:/admin/accounts?type=APPLICANT";
    }

    private String change(AccountType type, Long id, boolean blocked, RedirectAttributes redirect, String message) {
        try {
            accounts.setBlocked(type, id, blocked);
            redirect.addFlashAttribute("message", message);
        } catch (NoSuchElementException | IllegalArgumentException e) {
            redirect.addFlashAttribute(ERROR_ATTRIBUTE, ACCOUNT_NOT_FOUND_MESSAGE);
        }
        return "redirect:/admin/accounts?type=" + type;
    }
}
