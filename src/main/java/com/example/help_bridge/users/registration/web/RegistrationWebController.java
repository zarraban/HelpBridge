package com.example.help_bridge.users.registration.web;

import com.example.help_bridge.fundraising.fund.exception.DuplicateFundException;
import com.example.help_bridge.users.registration.command.RegisterApplicantCommand;
import com.example.help_bridge.users.registration.command.RegisterFundCommand;
import com.example.help_bridge.users.registration.exception.DuplicateEmailException;
import com.example.help_bridge.users.registration.exception.InvalidSocialLinksException;
import com.example.help_bridge.users.registration.service.RegistrationService;
import com.example.help_bridge.users.registration.service.SocialLinksParser;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;

/** Public self-registration. Authentication happens afterwards on /login, where the role is chosen. */
@Controller
@RequestMapping("/register")
@RequiredArgsConstructor
public class RegistrationWebController {

    private final RegistrationService registration;

    @GetMapping
    public String choose() {
        return "register/choose";
    }

    @GetMapping("/applicant")
    public String applicantForm(Model model) {
        model.addAttribute("form", ApplicantRegistrationForm.empty());
        return "register/applicant";
    }

    @PostMapping("/applicant")
    public String registerApplicant(@Valid @ModelAttribute("form") ApplicantRegistrationForm form,
                                    BindingResult errors, HttpServletResponse response) {
        if (errors.hasErrors()) {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            return "register/applicant";
        }
        try {
            registration.registerApplicant(new RegisterApplicantCommand(
                    form.firstName(), form.lastName(), form.email(), form.phone(), form.password()));
        } catch (DuplicateEmailException exception) {
            errors.rejectValue("email", "email.duplicate", "Обліковий запис з таким email уже існує. Увійдіть або вкажіть іншу пошту.");
            response.setStatus(HttpServletResponse.SC_CONFLICT);
            return "register/applicant";
        }
        return "redirect:/login?registered";
    }

    @GetMapping("/fund")
    public String fundForm(Model model) {
        model.addAttribute("form", FundRegistrationForm.empty());
        return "register/fund";
    }

    @PostMapping("/fund")
    public String registerFund(@Valid @ModelAttribute("form") FundRegistrationForm form,
                               BindingResult errors, HttpServletResponse response) {
        if (!errors.hasFieldErrors("socialMediaLinks")) {
            try {
                SocialLinksParser.parse(form.socialMediaLinks());
            } catch (InvalidSocialLinksException exception) {
                errors.rejectValue("socialMediaLinks", "socialMediaLinks.invalid", exception.getMessage());
            }
        }
        if (errors.hasErrors()) {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            return "register/fund";
        }
        try {
            registration.registerFund(new RegisterFundCommand(form.firstName(), form.lastName(), form.password(),
                    form.fundName(), form.edrpou(), form.iban(), form.registeredAddress(), form.actualAddress(),
                    form.email(), form.phone(), form.website(), form.socialMediaLinks()));
        } catch (DuplicateEmailException exception) {
            errors.rejectValue("email", "email.duplicate", "Обліковий запис з таким email уже існує. Увійдіть або вкажіть іншу пошту.");
            response.setStatus(HttpServletResponse.SC_CONFLICT);
            return "register/fund";
        } catch (DuplicateFundException exception) {
            errors.rejectValue("edrpou", "edrpou.duplicate", "Фонд з таким кодом ЄДРПОУ уже зареєстровано.");
            response.setStatus(HttpServletResponse.SC_CONFLICT);
            return "register/fund";
        }
        return "redirect:/login?registeredFund";
    }
}
