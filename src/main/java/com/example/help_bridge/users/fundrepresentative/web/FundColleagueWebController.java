package com.example.help_bridge.users.fundrepresentative.web;

import com.example.help_bridge.fundraising.request.security.RequestAccessPolicy;
import com.example.help_bridge.users.fundrepresentative.exception.DuplicateFundRepresentativeException;
import com.example.help_bridge.users.fundrepresentative.service.FundColleagueService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** A representative sees the fund's other representatives and adds a colleague. */
@Controller
@RequestMapping("/team/representatives")
@PreAuthorize("hasRole('FUND_REPRESENTATIVE')")
@RequiredArgsConstructor
public class FundColleagueWebController {

    private static final String VIEW = "fund-representatives/team";

    private final FundColleagueService colleagues;
    private final RequestAccessPolicy access;

    @GetMapping
    public String list(Model model) {
        model.addAttribute("form", ColleagueForm.empty());
        return page(model);
    }

    @PostMapping
    public String add(@Valid @ModelAttribute("form") ColleagueForm form, BindingResult errors,
                      Model model, HttpServletResponse response, RedirectAttributes redirect) {
        if (errors.hasErrors()) {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            return page(model);
        }
        try {
            colleagues.addColleague(fundId(), new FundColleagueService.NewColleague(
                    form.firstName(), form.lastName(), form.email(), form.phone(), form.password()));
        } catch (DuplicateFundRepresentativeException exception) {
            errors.rejectValue("email", "email.duplicate", "Обліковий запис з таким email уже існує.");
            response.setStatus(HttpServletResponse.SC_CONFLICT);
            return page(model);
        }
        redirect.addFlashAttribute("message", "Колегу додано. Йому надіслано лист для підтвердження email.");
        return "redirect:/team/representatives";
    }

    private String page(Model model) {
        model.addAttribute("colleagues", colleagues.colleaguesOf(fundId()));
        return VIEW;
    }

    private Long fundId() {
        var viewer = access.currentViewer();
        if (!viewer.isApprovedRepresentative()) throw new AccessDeniedException("The fund is not approved");
        return viewer.fundId();
    }
}
