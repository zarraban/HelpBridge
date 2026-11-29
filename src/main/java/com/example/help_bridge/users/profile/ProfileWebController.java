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

/** Personal profile: name and phone, password, and (for applicants and representatives) the e-mail address. */
@Controller
@RequestMapping("/profile")
@RequiredArgsConstructor
public class ProfileWebController {

    private static final String VIEW = "profile/profile";

    private final ProfileService profile;

    @GetMapping
    public String show(Model model) {
        var current = profile.current();
        model.addAttribute("details", new DetailsForm(current.firstName(), current.lastName(), current.phone() == null ? "" : current.phone()));
        model.addAttribute("passwordForm", new PasswordForm("", ""));
        model.addAttribute("emailForm", new EmailForm("", ""));
        return page(model);
    }

    @PostMapping("/details")
    public String updateDetails(@Valid @ModelAttribute("details") DetailsForm form, BindingResult errors,
                                Model model, HttpServletResponse response, RedirectAttributes redirect) {
        if (!errors.hasErrors()) {
            try {
                profile.updateDetails(form.firstName(), form.lastName(), form.phone());
                redirect.addFlashAttribute("message", "Дані збережено.");
                return "redirect:/profile";
            } catch (ProfileService.PhoneAlreadyUsedException exception) {
                errors.rejectValue("phone", "phone.duplicate", "Цей телефон уже належить іншому волонтеру вашого фонду.");
            }
        }
        response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
        model.addAttribute("passwordForm", new PasswordForm("", ""));
        model.addAttribute("emailForm", new EmailForm("", ""));
        return page(model);
    }

    @PostMapping("/password")
    public String changePassword(@Valid @ModelAttribute("passwordForm") PasswordForm form, BindingResult errors,
                                 Model model, HttpServletResponse response, RedirectAttributes redirect) {
        if (!errors.hasErrors()) {
            try {
                profile.changePassword(form.currentPassword(), form.newPassword());
                redirect.addFlashAttribute("message", "Пароль змінено.");
                return "redirect:/profile";
            } catch (ProfileService.WrongPasswordException exception) {
                errors.rejectValue("currentPassword", "password.wrong", "Поточний пароль введено неправильно.");
            }
        }
        response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
        var current = profile.current();
        model.addAttribute("details", new DetailsForm(current.firstName(), current.lastName(), current.phone() == null ? "" : current.phone()));
        model.addAttribute("emailForm", new EmailForm("", ""));
        return page(model);
    }

    @PostMapping("/email")
    public String changeEmail(@Valid @ModelAttribute("emailForm") EmailForm form, BindingResult errors,
                              Model model, HttpServletRequest request, HttpServletResponse response,
                              RedirectAttributes redirect) throws jakarta.servlet.ServletException {
        if (!errors.hasErrors()) {
            try {
                profile.changeEmail(form.currentPassword(), form.newEmail());
                // The account is locked until the new address is confirmed, so the session ends here.
                request.logout();
                return "redirect:/login?emailChanged";
            } catch (ProfileService.WrongPasswordException exception) {
                errors.rejectValue("currentPassword", "password.wrong", "Поточний пароль введено неправильно.");
            } catch (ProfileService.EmailAlreadyUsedException exception) {
                errors.rejectValue("newEmail", "email.duplicate", "Обліковий запис з таким email уже існує.");
            } catch (AccessDeniedException exception) {
                redirect.addFlashAttribute("error", "Email цього облікового запису змінює адміністратор або представник вашого фонду.");
                return "redirect:/profile";
            }
        }
        response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
        var current = profile.current();
        model.addAttribute("details", new DetailsForm(current.firstName(), current.lastName(), current.phone() == null ? "" : current.phone()));
        model.addAttribute("passwordForm", new PasswordForm("", ""));
        return page(model);
    }

    private String page(Model model) {
        model.addAttribute("profile", profile.current());
        return VIEW;
    }
}
