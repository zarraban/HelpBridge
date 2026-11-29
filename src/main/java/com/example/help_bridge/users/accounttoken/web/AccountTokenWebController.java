package com.example.help_bridge.users.accounttoken.web;

import com.example.help_bridge.users.accounttoken.exception.InvalidAccountTokenException;
import com.example.help_bridge.users.accounttoken.service.AccountTokenService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** Public pages behind the one-time e-mailed links: e-mail confirmation and password reset. */
@Controller
@RequiredArgsConstructor
public class AccountTokenWebController {

    private static final String RESEND = "account/resend-verification";
    private static final String FORGOT = "account/forgot-password";
    private static final String RESET = "account/reset-password";
    private static final String RESULT = "account/link-result";

    private final AccountTokenService tokens;

    @GetMapping("/verify-email")
    public String verifyEmail(@RequestParam(required = false) String token, Model model, HttpServletResponse response) {
        try {
            tokens.verifyEmail(token);
            model.addAttribute("success", true);
        } catch (InvalidAccountTokenException exception) {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            model.addAttribute("success", false);
        }
        model.addAttribute("kind", "verify");
        return RESULT;
    }

    @GetMapping("/resend-verification")
    public String resendForm(Model model) {
        model.addAttribute("form", AccountLookupForm.empty());
        model.addAttribute("onlyConfirmable", true);
        return RESEND;
    }

    @PostMapping("/resend-verification")
    public String resend(@Valid @ModelAttribute("form") AccountLookupForm form, BindingResult errors,
                         Model model, HttpServletResponse response) {
        model.addAttribute("onlyConfirmable", true);
        if (errors.hasErrors()) {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            return RESEND;
        }
        tokens.resendEmailVerification(form.accountType(), form.email());
        model.addAttribute("sent", true);
        return RESEND;
    }

    @GetMapping("/forgot-password")
    public String forgotForm(Model model) {
        model.addAttribute("form", AccountLookupForm.empty());
        return FORGOT;
    }

    @PostMapping("/forgot-password")
    public String forgot(@Valid @ModelAttribute("form") AccountLookupForm form, BindingResult errors,
                         Model model, HttpServletResponse response) {
        if (errors.hasErrors()) {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            return FORGOT;
        }
        // Same answer whether or not the account exists, so the form cannot be used to find accounts.
        tokens.requestPasswordReset(form.accountType(), form.email());
        model.addAttribute("sent", true);
        return FORGOT;
    }

    @GetMapping("/reset-password")
    public String resetForm(@RequestParam(required = false) String token, Model model, HttpServletResponse response) {
        if (!tokens.isPasswordResetTokenValid(token)) {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            model.addAttribute("success", false);
            model.addAttribute("kind", "reset");
            return RESULT;
        }
        model.addAttribute("form", new ResetPasswordForm(token, ""));
        return RESET;
    }

    @PostMapping("/reset-password")
    public String reset(@Valid @ModelAttribute("form") ResetPasswordForm form, BindingResult errors,
                        Model model, HttpServletResponse response) {
        if (errors.hasErrors()) {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            return RESET;
        }
        try {
            tokens.resetPassword(form.token(), form.password());
        } catch (InvalidAccountTokenException exception) {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            model.addAttribute("success", false);
            model.addAttribute("kind", "reset");
            return RESULT;
        }
        return "redirect:/login?passwordReset";
    }
}
