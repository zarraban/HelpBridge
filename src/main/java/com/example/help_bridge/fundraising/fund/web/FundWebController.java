package com.example.help_bridge.fundraising.fund.web;

import com.example.help_bridge.common.web.ManagementPages;
import com.example.help_bridge.fundraising.fund.dto.request.FundCreateRequest;
import com.example.help_bridge.fundraising.fund.dto.request.FundDescriptUpdateRequest;
import com.example.help_bridge.fundraising.fund.dto.request.FundStatusUpdateRequest;
import com.example.help_bridge.fundraising.fund.dto.request.FundUpdateRequest;
import com.example.help_bridge.fundraising.fund.entity.FundStatus;
import com.example.help_bridge.fundraising.fund.exception.DuplicateFundException;
import com.example.help_bridge.fundraising.fund.exception.FundHasRequestsException;
import com.example.help_bridge.fundraising.fund.exception.FundDescriptionNotAllowedException;
import com.example.help_bridge.fundraising.fund.exception.InvalidFundStatusTransitionException;
import com.example.help_bridge.fundraising.fund.service.FundService;
import com.example.help_bridge.fundraising.request.security.RequestAccessPolicy;
import com.example.help_bridge.fundraising.fund.spi.FundReviewRegistry;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Arrays;
import java.util.Map;

import static com.example.help_bridge.common.web.ManagementPages.field;

@Controller
@RequestMapping("/funds")
@PreAuthorize("hasAnyRole('SYSTEM_ADMIN', 'FUND_REPRESENTATIVE')")
@RequiredArgsConstructor
public class FundWebController {

    private static final String TEXTAREA_TYPE = "textarea";
    private static final String EMAIL_LABEL = "Електронна пошта";
    private static final String REGISTERED_ADDRESS_FIELD = "registeredAddress";
    private static final String PHONE_LABEL = "Телефон";
    private static final String WEBSITE_LABEL = "Вебсайт";
    private static final String CORPORATE_EMAIL_FIELD = "corpEmail";
    private static final String PHONE_NUMBER_FIELD = "phoneNumber";
    private static final String FUND_NAME_FIELD = "fundName";
    private static final String STATUS_ATTRIBUTE = "status";
    private static final String ACTUAL_ADDRESS_FIELD = "actualAddress";
    private static final String ERROR_ATTRIBUTE = "error";
    private static final String ACTUAL_ADDRESS_LABEL = "Фактична адреса";
    private static final String REDIRECT_TO_FUND = "redirect:/funds/";
    private static final String EDRPOU_FIELD = "edrpou";
    private static final String EMAIL_TYPE = "email";
    private static final String WEBSITE_FIELD = "website";
    private static final String FUND_PATH_PREFIX = "/funds/";
    private static final String REGISTERED_ADDRESS_LABEL = "Юридична адреса";
    private static final String FUND_NAME_LABEL = "Назва фонду";

    private final FundService funds;
    private final RequestAccessPolicy access;
    private final FundReviewRegistry reviews;

    @InitBinder("form")
    void bindForm(WebDataBinder binder) {
        binder.setDisallowedFields("socialMediaUrls", "socialMediaUrls[*]");
    }

    @GetMapping
    public String list(Model model, @org.springframework.web.bind.annotation.RequestParam(required = false) FundStatus status,
                       @org.springframework.web.bind.annotation.RequestParam(defaultValue = "") String q) {
        var viewer = access.currentViewer();
        if (!viewer.isAdmin()) {
            if (viewer.fundId() == null) throw new AccessDeniedException("No fund assigned");
            return REDIRECT_TO_FUND + viewer.fundId();
        }
        var all = funds.getAllFunds();
        String needle = q.trim().toLowerCase(java.util.Locale.ROOT);
        var shown = all.stream()
                .filter(f -> status == null || f.status() == status)
                .filter(f -> needle.isEmpty() || f.fundName().toLowerCase(java.util.Locale.ROOT).contains(needle)
                        || f.edrpou().contains(needle))
                .sorted(java.util.Comparator.<com.example.help_bridge.fundraising.fund.dto.response.FundResponse, Boolean>comparing(
                                f -> f.status() != FundStatus.PENDING_APPROVAL)
                        .thenComparing(f -> f.fundName(), String.CASE_INSENSITIVE_ORDER))
                .toList();
        model.addAttribute("funds", shown);
        model.addAttribute(STATUS_ATTRIBUTE, status);
        model.addAttribute("q", q);
        model.addAttribute("pendingCount", all.stream().filter(f -> f.status() == FundStatus.PENDING_APPROVAL).count());
        model.addAttribute("statuses", FundStatus.values());
        return "funds/list";
    }

    @GetMapping("/{id}")
    public String details(@PathVariable Long id, Model model) {
        access.currentViewer().requireBookingFund(id);
        var fund = funds.getFundById(id);
        model.addAttribute("fund", fund);
        reviews.latestComment(id).ifPresent(comment -> model.addAttribute("decisionComment", comment));
        model.addAttribute("canChangeStatus", Arrays.stream(FundStatus.values()).anyMatch(fund.status()::canTransitionTo));
        return "funds/details";
    }

    @GetMapping("/new")
    @PreAuthorize("hasRole('SYSTEM_ADMIN')")
    public String createForm(Model model) {
        model.addAttribute("form", new FundCreateRequest(null, null, null, null, null, null, null, null, Map.of()));
        return createPage(model);
    }

    @PostMapping("/new")
    @PreAuthorize("hasRole('SYSTEM_ADMIN')")
    public String create(@Valid @ModelAttribute("form") FundCreateRequest form, BindingResult errors,
                         Model model, RedirectAttributes redirect) {
        if (errors.hasErrors()) return createPage(model);
        try {
            return saved(funds.createFund(form).id(), redirect, "Фонд створено.");
        } catch (DuplicateFundException exception) {
            errors.rejectValue(EDRPOU_FIELD, "duplicate", "Фонд із цим кодом ЄДРПОУ вже існує.");
            return createPage(model);
        }
    }

    private String createPage(Model model) {
        return ManagementPages.form(model, "Додати фонд", "/funds/new", "/funds",
                field(FUND_NAME_FIELD, FUND_NAME_LABEL), field(EDRPOU_FIELD, "Код ЄДРПОУ"),
                field("bankDetail", "Банківські реквізити", TEXTAREA_TYPE),
                field(REGISTERED_ADDRESS_FIELD, REGISTERED_ADDRESS_LABEL), field(ACTUAL_ADDRESS_FIELD, ACTUAL_ADDRESS_LABEL),
                field(PHONE_NUMBER_FIELD, PHONE_LABEL, "tel"), field(CORPORATE_EMAIL_FIELD, EMAIL_LABEL, EMAIL_TYPE),
                field(WEBSITE_FIELD, WEBSITE_LABEL, "url"));
    }

    @GetMapping("/{id}/resubmit")
    public String resubmitForm(@PathVariable Long id, Model model, RedirectAttributes redirect) {
        access.currentViewer().requireBookingFund(id);
        var fund = funds.getFundById(id);
        if (fund.status() != FundStatus.REJECTED) {
            redirect.addFlashAttribute(ERROR_ATTRIBUTE, "Повторно подати можна лише відхилений фонд.");
            return REDIRECT_TO_FUND + id;
        }
        model.addAttribute("form", new FundCreateRequest(fund.fundName(), fund.edrpou(), fund.bankDetail(),
                fund.registeredAddress(), fund.actualAddress(), fund.phoneNumber(), fund.corpEmail(),
                fund.website(), fund.socialMediaUrls()));
        return resubmitPage(id, model);
    }

    @PostMapping("/{id}/resubmit")
    public String resubmit(@PathVariable Long id, @Valid @ModelAttribute("form") FundCreateRequest form,
                           BindingResult errors, Model model, RedirectAttributes redirect) {
        access.currentViewer().requireBookingFund(id);
        if (errors.hasErrors()) return resubmitPage(id, model);
        try {
            var current = funds.getFundById(id);
            funds.resubmitFund(id, new FundCreateRequest(form.fundName(), form.edrpou(), form.bankDetail(),
                    form.registeredAddress(), form.actualAddress(), form.phoneNumber(), form.corpEmail(),
                    form.website(), current.socialMediaUrls()));
            return saved(id, redirect, "Дані виправлено й подано повторно. Адміністратор розгляне їх знову.");
        } catch (DuplicateFundException exception) {
            errors.rejectValue(EDRPOU_FIELD, "duplicate", "Фонд із цим кодом ЄДРПОУ вже існує.");
            return resubmitPage(id, model);
        } catch (InvalidFundStatusTransitionException exception) {
            redirect.addFlashAttribute(ERROR_ATTRIBUTE, "Повторно подати можна лише відхилений фонд.");
            return REDIRECT_TO_FUND + id;
        }
    }

    private String resubmitPage(Long id, Model model) {
        return ManagementPages.form(model, "Виправити дані й подати повторно", FUND_PATH_PREFIX + id + "/resubmit", FUND_PATH_PREFIX + id,
                field(FUND_NAME_FIELD, FUND_NAME_LABEL), field(EDRPOU_FIELD, "Код ЄДРПОУ"),
                field("bankDetail", "Банківські реквізити (IBAN)", TEXTAREA_TYPE),
                field(REGISTERED_ADDRESS_FIELD, REGISTERED_ADDRESS_LABEL), field(ACTUAL_ADDRESS_FIELD, ACTUAL_ADDRESS_LABEL),
                field(PHONE_NUMBER_FIELD, PHONE_LABEL, "tel"), field(CORPORATE_EMAIL_FIELD, EMAIL_LABEL, EMAIL_TYPE),
                field(WEBSITE_FIELD, WEBSITE_LABEL, "url"));
    }

    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable Long id, Model model) {
        access.currentViewer().requireFundView(id);
        var fund = funds.getFundById(id);
        model.addAttribute("form", new FundUpdateRequest(fund.fundName(), fund.registeredAddress(),
                fund.actualAddress(), fund.phoneNumber(), fund.corpEmail(), fund.website(), fund.socialMediaUrls()));
        return editPage(id, model);
    }

    @PostMapping("/{id}/edit")
    public String edit(@PathVariable Long id, @Valid @ModelAttribute("form") FundUpdateRequest form,
                       BindingResult errors, Model model, RedirectAttributes redirect) {
        access.currentViewer().requireFundView(id);
        if (errors.hasErrors()) return editPage(id, model);
        var current = funds.getFundById(id);
        funds.updateFund(id, new FundUpdateRequest(form.fundName(), form.registeredAddress(), form.actualAddress(),
                form.phoneNumber(), form.corpEmail(), form.website(), current.socialMediaUrls()));
        return saved(id, redirect, "Дані фонду оновлено.");
    }

    private String editPage(Long id, Model model) {
        return ManagementPages.form(model, "Редагувати фонд", FUND_PATH_PREFIX + id + "/edit", FUND_PATH_PREFIX + id,
                field(FUND_NAME_FIELD, FUND_NAME_LABEL), field(REGISTERED_ADDRESS_FIELD, REGISTERED_ADDRESS_LABEL),
                field(ACTUAL_ADDRESS_FIELD, ACTUAL_ADDRESS_LABEL), field(PHONE_NUMBER_FIELD, PHONE_LABEL, "tel"),
                field(CORPORATE_EMAIL_FIELD, EMAIL_LABEL, EMAIL_TYPE), field(WEBSITE_FIELD, WEBSITE_LABEL, "url"));
    }

    @GetMapping("/{id}/description")
    public String descriptionForm(@PathVariable Long id, Model model) {
        access.currentViewer().requireFundView(id);
        model.addAttribute("form", new FundDescriptUpdateRequest(funds.getFundById(id).description()));
        return descriptionPage(id, model);
    }

    @PostMapping("/{id}/description")
    public String description(@PathVariable Long id, @Valid @ModelAttribute("form") FundDescriptUpdateRequest form,
                              BindingResult errors, Model model, RedirectAttributes redirect) {
        access.currentViewer().requireFundView(id);
        if (errors.hasErrors()) return descriptionPage(id, model);
        try {
            funds.updateFundDescription(id, form);
            return saved(id, redirect, "Опис фонду оновлено.");
        } catch (FundDescriptionNotAllowedException exception) {
            errors.reject(STATUS_ATTRIBUTE, "Опис можна змінювати після схвалення фонду.");
            return descriptionPage(id, model);
        }
    }

    private String descriptionPage(Long id, Model model) {
        return ManagementPages.form(model, "Змінити опис фонду", FUND_PATH_PREFIX + id + "/description", FUND_PATH_PREFIX + id,
                field("description", "Опис", TEXTAREA_TYPE));
    }

    @GetMapping("/{id}/status")
    @PreAuthorize("hasRole('SYSTEM_ADMIN')")
    public String statusForm(@PathVariable Long id, Model model) {
        model.addAttribute("form", new StatusForm(null, null));
        return statusPage(id, model);
    }

    @PostMapping("/{id}/status")
    @PreAuthorize("hasRole('SYSTEM_ADMIN')")
    public String status(@PathVariable Long id, @Valid @ModelAttribute("form") StatusForm form,
                         BindingResult errors, Authentication authentication, Model model, RedirectAttributes redirect) {
        if (errors.hasErrors()) return statusPage(id, model);
        String username = authentication.getName();
        Long adminId = reviews.findAdminIdByEmail(username.substring(username.indexOf(':') + 1))
                .orElseThrow(() -> new AccessDeniedException("Administrator account unavailable"));
        try {
            funds.updateFundStatus(id, new FundStatusUpdateRequest(form.status(), adminId, form.comment()));
            return saved(id, redirect, "Статус фонду оновлено.");
        } catch (InvalidFundStatusTransitionException exception) {
            errors.reject(STATUS_ATTRIBUTE, "Такий перехід статусу вже недоступний.");
            return statusPage(id, model);
        }
    }

    private String statusPage(Long id, Model model) {
        var fund = funds.getFundById(id);
        model.addAttribute("fund", fund);
        model.addAttribute("statuses", Arrays.stream(FundStatus.values()).filter(fund.status()::canTransitionTo).toList());
        return "funds/status";
    }

    @GetMapping("/{id}/delete")
    @PreAuthorize("hasRole('SYSTEM_ADMIN')")
    public String deleteConfirmation(@PathVariable Long id, Model model) {
        return ManagementPages.delete(model, funds.getFundById(id).fundName(), FUND_PATH_PREFIX + id + "/delete", FUND_PATH_PREFIX + id);
    }

    @PostMapping("/{id}/delete")
    @PreAuthorize("hasRole('SYSTEM_ADMIN')")
    public String delete(@PathVariable Long id, RedirectAttributes redirect) {
        try {
            funds.deleteFundById(id);
            redirect.addFlashAttribute("message", "Фонд видалено.");
            return "redirect:/funds";
        } catch (FundHasRequestsException exception) {
            redirect.addFlashAttribute(ERROR_ATTRIBUTE, "Фонд має пов’язані заявки і не може бути видалений.");
            return REDIRECT_TO_FUND + id;
        }
    }

    private static String saved(Long id, RedirectAttributes redirect, String message) {
        redirect.addFlashAttribute("message", message);
        return REDIRECT_TO_FUND + id;
    }

    public record StatusForm(@NotNull FundStatus status, @Size(max = 1000) String comment) {}
}
