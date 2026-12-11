package com.example.help_bridge.users.donor.web;

import com.example.help_bridge.users.donor.exception.DuplicateDonorException;
import com.example.help_bridge.common.web.ManagementPages;
import com.example.help_bridge.common.web.ManagementPages.Row;
import com.example.help_bridge.fundraising.fundraiser.dto.request.SendMailingRequest;
import com.example.help_bridge.fundraising.fundraiser.exception.FundraiserNotFoundException;
import com.example.help_bridge.fundraising.fundraiser.service.FundraiserService;
import com.example.help_bridge.users.donor.batch.DonorBatchExecutionResponse;
import com.example.help_bridge.users.donor.batch.DonorBatchLauncherService;
import com.example.help_bridge.users.donor.exception.DonorNotFoundException;
import com.example.help_bridge.users.donor.service.FundraiserDonorService;
import com.example.help_bridge.users.donor.service.FundraiserDonorService.DonorDetails;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

import static com.example.help_bridge.common.web.ManagementPages.field;

@Controller
@RequestMapping("/my/fundraisers/{fundraiserId}")
@PreAuthorize("hasRole('VOLUNTEER')")
@RequiredArgsConstructor
public class VolunteerDonorWebController {

    private static final String FUNDRAISER_PATH_PREFIX = "/my/fundraisers/";
    private static final String REDIRECT_PREFIX = "redirect:";
    private static final String MESSAGE_ATTRIBUTE = "message";
    private static final String ERROR_ATTRIBUTE = "error";
    private static final String EDIT_SUFFIX = "/edit";
    private static final String ADD_DONOR_TITLE = "Додати донора";
    private static final String EDIT_DONOR_TITLE = "Редагувати донора";
    private static final String EMAIL_FIELD = "email";

    private final FundraiserDonorService donors;
    private final FundraiserService fundraisers;
    private final DonorBatchLauncherService batchLauncher;

    public record DonorForm(
            @NotBlank(message = "Вкажіть ім’я") @Size(min = 2, max = 100, message = "Ім’я має містити від 2 до 100 символів") String firstName,
            @NotBlank(message = "Вкажіть прізвище") @Size(min = 2, max = 100, message = "Прізвище має містити від 2 до 100 символів") String lastName,
            @NotBlank(message = "Вкажіть email") @Email(message = "Вкажіть коректний email") String email,
            @Pattern(regexp = "^$|^\\+?[0-9]{10,15}$", message = "Вкажіть коректний телефон") String phone) {
        DonorDetails details() {
            return new DonorDetails(firstName, lastName, email, phone);
        }
    }

    public record MailForm(@NotBlank @Size(max = 150) String subject, @NotBlank @Size(max = 5000) String message) {}

    @GetMapping("/donors")
    public String list(@PathVariable Long fundraiserId, Model model, RedirectAttributes redirect) {
        try {
            var rows = donors.list(fundraiserId).stream()
                    .map(d -> new Row(d.id(), List.of(d.firstName(), d.lastName(), d.email(), d.phone() == null ? "" : d.phone())))
                    .toList();
            model.addAttribute("backUrl", FUNDRAISER_PATH_PREFIX + fundraiserId);
            model.addAttribute("importUrl", path(fundraiserId) + "/import");
            model.addAttribute("mailUrl", FUNDRAISER_PATH_PREFIX + fundraiserId + "/mail");
            return ManagementPages.list(model, "Донори збору №" + fundraiserId, path(fundraiserId),
                    List.of("Ім’я", "Прізвище", "Email", "Телефон"), rows);
        } catch (FundraiserNotFoundException | AccessDeniedException e) {
            return unavailable(redirect);
        }
    }

    @GetMapping("/donors/new")
    public String newForm(@PathVariable Long fundraiserId, Model model, RedirectAttributes redirect) {
        try {
            donors.list(fundraiserId);
        } catch (FundraiserNotFoundException | AccessDeniedException e) {
            return unavailable(redirect);
        }
        model.addAttribute("form", new DonorForm("", "", "", ""));
        return formPage(ADD_DONOR_TITLE, path(fundraiserId) + "/new", fundraiserId, model);
    }

    @PostMapping("/donors/new")
    public String create(@PathVariable Long fundraiserId, @Valid @ModelAttribute("form") DonorForm form,
                         BindingResult errors, Model model, RedirectAttributes redirect) {
        if (errors.hasErrors()) return formPage(ADD_DONOR_TITLE, path(fundraiserId) + "/new", fundraiserId, model);
        try {
            donors.add(fundraiserId, form.details());
        } catch (FundraiserNotFoundException | AccessDeniedException e) {
            return unavailable(redirect);
        } catch (DuplicateDonorException e) {
            errors.rejectValue(EMAIL_FIELD, "duplicate", DuplicateDonorException.MESSAGE);
            return formPage(ADD_DONOR_TITLE, path(fundraiserId) + "/new", fundraiserId, model);
        }
        redirect.addFlashAttribute(MESSAGE_ATTRIBUTE, "Донора додано.");
        return REDIRECT_PREFIX + path(fundraiserId);
    }

    @GetMapping("/donors/{id}/edit")
    public String editForm(@PathVariable Long fundraiserId, @PathVariable Long id, Model model, RedirectAttributes redirect) {
        try {
            var d = donors.get(fundraiserId, id);
            model.addAttribute("form", new DonorForm(d.firstName(), d.lastName(), d.email(), d.phone() == null ? "" : d.phone()));
            return formPage(EDIT_DONOR_TITLE, path(fundraiserId) + "/" + id + EDIT_SUFFIX, fundraiserId, model);
        } catch (DonorNotFoundException | FundraiserNotFoundException | AccessDeniedException e) {
            return unavailable(redirect);
        }
    }

    @PostMapping("/donors/{id}/edit")
    public String edit(@PathVariable Long fundraiserId, @PathVariable Long id,
                       @Valid @ModelAttribute("form") DonorForm form, BindingResult errors,
                       Model model, RedirectAttributes redirect) {
        if (errors.hasErrors()) return formPage(EDIT_DONOR_TITLE, path(fundraiserId) + "/" + id + EDIT_SUFFIX, fundraiserId, model);
        try {
            donors.update(fundraiserId, id, form.details());
        } catch (DonorNotFoundException | FundraiserNotFoundException | AccessDeniedException e) {
            return unavailable(redirect);
        } catch (DuplicateDonorException e) {
            errors.rejectValue(EMAIL_FIELD, "duplicate", DuplicateDonorException.MESSAGE);
            return formPage(EDIT_DONOR_TITLE, path(fundraiserId) + "/" + id + EDIT_SUFFIX, fundraiserId, model);
        }
        redirect.addFlashAttribute(MESSAGE_ATTRIBUTE, "Зміни збережено.");
        return REDIRECT_PREFIX + path(fundraiserId);
    }

    @GetMapping("/donors/{id}/delete")
    public String deleteConfirmation(@PathVariable Long fundraiserId, @PathVariable Long id, Model model, RedirectAttributes redirect) {
        try {
            var d = donors.get(fundraiserId, id);
            return ManagementPages.delete(model, d.firstName() + " " + d.lastName(),
                    path(fundraiserId) + "/" + id + "/delete", path(fundraiserId));
        } catch (DonorNotFoundException | FundraiserNotFoundException | AccessDeniedException e) {
            return unavailable(redirect);
        }
    }

    @PostMapping("/donors/{id}/delete")
    public String delete(@PathVariable Long fundraiserId, @PathVariable Long id, RedirectAttributes redirect) {
        try {
            donors.delete(fundraiserId, id);
        } catch (DonorNotFoundException | FundraiserNotFoundException | AccessDeniedException e) {
            return unavailable(redirect);
        }
        redirect.addFlashAttribute(MESSAGE_ATTRIBUTE, "Донора видалено.");
        return REDIRECT_PREFIX + path(fundraiserId);
    }

    @GetMapping("/donors/import")
    public String importForm(@PathVariable Long fundraiserId, Model model, RedirectAttributes redirect) {
        try {
            donors.list(fundraiserId);
        } catch (FundraiserNotFoundException | AccessDeniedException e) {
            return unavailable(redirect);
        }
        return renderImportPage(fundraiserId, model);
    }

    @PostMapping("/donors/import")
    public String importCsv(@PathVariable Long fundraiserId,
                            @RequestParam("file") MultipartFile file,
                            Model model,
                            RedirectAttributes redirect) {
        try {
            DonorBatchExecutionResponse result = batchLauncher.triggerImport(fundraiserId, file);
            if (!"COMPLETED".equals(result.status())) {
                model.addAttribute(ERROR_ATTRIBUTE, "Пакетний імпорт не завершився (статус " + result.status()
                        + "). Перевірте файл і спробуйте ще раз.");
                return renderImportPage(fundraiserId, model);
            }
            redirect.addFlashAttribute(MESSAGE_ATTRIBUTE,
                    "Пакетний імпорт завершено: збережено %d, відфільтровано дублікатів — %d, у карантині — %d."
                            .formatted(result.writeCount(), result.filterCount(), result.skipCount()));
            return REDIRECT_PREFIX + path(fundraiserId);
        } catch (FundraiserNotFoundException | AccessDeniedException e) {
            return unavailable(redirect);
        } catch (ResponseStatusException e) {
            model.addAttribute(ERROR_ATTRIBUTE, e.getReason() == null ? "Не вдалося імпортувати CSV-файл." : e.getReason());
            return renderImportPage(fundraiserId, model);
        }
    }

    private String renderImportPage(Long fundraiserId, Model model) {
        model.addAttribute("title", "Імпорт донорів збору №" + fundraiserId);
        model.addAttribute("actionUrl", path(fundraiserId) + "/import");
        model.addAttribute("backUrl", path(fundraiserId));
        return "donors/import";
    }

    @GetMapping("/mail")
    public String mailForm(@PathVariable Long fundraiserId, Model model, RedirectAttributes redirect) {
        try {
            boolean noRecipients = donors.list(fundraiserId).isEmpty();
            model.addAttribute("form", new MailForm(null, null));
            return mailPage(fundraiserId, noRecipients, model);
        } catch (FundraiserNotFoundException | AccessDeniedException e) {
            return unavailable(redirect);
        }
    }

    @PostMapping("/mail")
    public String send(@PathVariable Long fundraiserId, @Valid @ModelAttribute("form") MailForm form,
                       BindingResult errors, Model model, RedirectAttributes redirect) {
        try {
            boolean noRecipients = donors.list(fundraiserId).isEmpty();
            if (noRecipients || errors.hasErrors()) return mailPage(fundraiserId, noRecipients, model);
            fundraisers.sendMailToDonors(new SendMailingRequest(fundraiserId, form.subject(), form.message()));
        } catch (FundraiserNotFoundException | AccessDeniedException e) {
            return unavailable(redirect);
        }
        redirect.addFlashAttribute(MESSAGE_ATTRIBUTE, "Розсилку поставлено в чергу.");
        return "redirect:/my/fundraisers/" + fundraiserId;
    }

    private String mailPage(Long fundraiserId, boolean noRecipients, Model model) {
        model.addAttribute("noRecipients", noRecipients);
        model.addAttribute("submitLabel", "Поставити в чергу");
        return ManagementPages.form(model, "Розсилка донорам збору №" + fundraiserId,
                FUNDRAISER_PATH_PREFIX + fundraiserId + "/mail", path(fundraiserId),
                field("subject", "Тема"), field(MESSAGE_ATTRIBUTE, "Повідомлення", "textarea"));
    }

    private String formPage(String title, String action, Long fundraiserId, Model model) {
        return ManagementPages.form(model, title, action, path(fundraiserId),
                field("firstName", "Ім’я"), field("lastName", "Прізвище"),
                field(EMAIL_FIELD, "Електронна пошта", EMAIL_FIELD), field("phone", "Телефон", "tel"));
    }

    private static String path(Long fundraiserId) {
        return FUNDRAISER_PATH_PREFIX + fundraiserId + "/donors";
    }

    private static String unavailable(RedirectAttributes redirect) {
        redirect.addFlashAttribute(ERROR_ATTRIBUTE, "Збір або донор недоступні. Перевірте свої призначення.");
        return "redirect:/my/assignments";
    }
}
