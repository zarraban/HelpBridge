package com.example.help_bridge.users.profile;

import com.example.help_bridge.users.profile.ProfileForms.DetailsForm;
import com.example.help_bridge.users.profile.ProfileForms.EmailForm;
import com.example.help_bridge.users.profile.ProfileForms.PasswordForm;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/profile")
@RequiredArgsConstructor
public class ProfileWebController {

    private static final String VIEW = "profile/profile";
    private static final String REDIRECT_TO_PROFILE = "redirect:/profile";
    private static final String DETAILS_ATTRIBUTE = "details";
    private static final String PASSWORD_FORM_ATTRIBUTE = "passwordForm";
    private static final String EMAIL_FORM_ATTRIBUTE = "emailForm";

    private final ProfileService profile;

    @GetMapping
    public String show(Model model) {
        var current = profile.current();
        model.addAttribute(DETAILS_ATTRIBUTE, new DetailsForm(current.firstName(), current.lastName(), current.phone() == null ? "" : current.phone()));
        model.addAttribute(PASSWORD_FORM_ATTRIBUTE, new PasswordForm("", ""));
        model.addAttribute(EMAIL_FORM_ATTRIBUTE, new EmailForm("", ""));
        return page(model);
    }

    @PostMapping("/details")
    public String updateDetails(@Valid @ModelAttribute(DETAILS_ATTRIBUTE) DetailsForm form, BindingResult errors,
                                Model model, HttpServletResponse response, RedirectAttributes redirect) {
        if (!errors.hasErrors()) {
            try {
                profile.updateDetails(form.firstName(), form.lastName(), form.phone());
                redirect.addFlashAttribute("message", "Дані збережено.");
                return REDIRECT_TO_PROFILE;
            } catch (ProfileService.PhoneAlreadyUsedException exception) {
                errors.rejectValue("phone", "phone.duplicate", "Цей телефон уже належить іншому волонтеру вашого фонду.");
            }
        }
        response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
        model.addAttribute(PASSWORD_FORM_ATTRIBUTE, new PasswordForm("", ""));
        model.addAttribute(EMAIL_FORM_ATTRIBUTE, new EmailForm("", ""));
        return page(model);
    }

    @PostMapping("/password")
    public String changePassword(@Valid @ModelAttribute(PASSWORD_FORM_ATTRIBUTE) PasswordForm form, BindingResult errors,
                                 Model model, HttpServletResponse response, RedirectAttributes redirect) {
        if (!errors.hasErrors()) {
            try {
                profile.changePassword(form.currentPassword(), form.newPassword());
                redirect.addFlashAttribute("message", "Пароль змінено.");
                return REDIRECT_TO_PROFILE;
            } catch (ProfileService.WrongPasswordException exception) {
                errors.rejectValue("currentPassword", "password.wrong", "Поточний пароль введено неправильно.");
            }
        }
        response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
        var current = profile.current();
        model.addAttribute(DETAILS_ATTRIBUTE, new DetailsForm(current.firstName(), current.lastName(), current.phone() == null ? "" : current.phone()));
        model.addAttribute(EMAIL_FORM_ATTRIBUTE, new EmailForm("", ""));
        return page(model);
    }

    @PostMapping("/email")
    public String changeEmail(@Valid @ModelAttribute(EMAIL_FORM_ATTRIBUTE) EmailForm form, BindingResult errors,
                              Model model, HttpServletRequest request, HttpServletResponse response,
                              RedirectAttributes redirect) throws jakarta.servlet.ServletException {
        if (!errors.hasErrors()) {
            try {
                profile.changeEmail(form.currentPassword(), form.newEmail());
                request.logout();
                return "redirect:/login?emailChanged";
            } catch (ProfileService.WrongPasswordException exception) {
                errors.rejectValue("currentPassword", "password.wrong", "Поточний пароль введено неправильно.");
            } catch (ProfileService.EmailAlreadyUsedException exception) {
                errors.rejectValue("newEmail", "email.duplicate", "Обліковий запис з таким email уже існує.");
            } catch (AccessDeniedException exception) {
                redirect.addFlashAttribute("error", "Email цього облікового запису змінює адміністратор або представник вашого фонду.");
                return REDIRECT_TO_PROFILE;
            }
        }
        response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
        var current = profile.current();
        model.addAttribute(DETAILS_ATTRIBUTE, new DetailsForm(current.firstName(), current.lastName(), current.phone() == null ? "" : current.phone()));
        model.addAttribute(PASSWORD_FORM_ATTRIBUTE, new PasswordForm("", ""));
        return page(model);
    }

    private String page(Model model) {
        model.addAttribute("profile", profile.current());
        return VIEW;
    }
}
