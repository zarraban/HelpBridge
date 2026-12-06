package com.example.help_bridge.fundraising.request.web;

import com.example.help_bridge.fundraising.fundraiser.service.FundraiserService;

import com.example.help_bridge.fundraising.request.dto.request.RequestVerificationDto;
import com.example.help_bridge.fundraising.fund.entity.FundStatus;
import com.example.help_bridge.fundraising.request.entity.RequestStatus;
import com.example.help_bridge.fundraising.request.exception.InvalidAssistanceTypeException;
import com.example.help_bridge.fundraising.request.exception.InvalidRequestStateException;
import com.example.help_bridge.fundraising.request.exception.RequestNotFoundException;
import com.example.help_bridge.fundraising.request.exception.RequesterNotFoundException;
import com.example.help_bridge.fundraising.request.dto.request.RequestDto.RequestResponse;
import com.example.help_bridge.fundraising.request.service.RequestService;
import com.example.help_bridge.fundraising.request.service.RequestVerificationService;
import com.example.help_bridge.fundraising.user.entity.User;
import com.example.help_bridge.fundraising.user.repository.UserRepository;
import jakarta.validation.Valid;
import jakarta.servlet.http.HttpServletResponse;
import com.example.help_bridge.fundraising.request.security.RequestAccessPolicy;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/requests")
public class RequestWebController {

    private static final String LIST_ROLES = "hasAnyRole('APPLICANT', 'FUND_REPRESENTATIVE', 'SYSTEM_ADMIN')";
    private static final String APPLICANT_ROLE = "hasRole('APPLICANT')";
    private static final String ADMIN_ROLE = "hasRole('SYSTEM_ADMIN')";
    private static final String REQUEST_ATTRIBUTE = "request";
    private static final String ERROR_ATTRIBUTE = "error";
    private static final String REDIRECT_TO_REQUEST = "redirect:/requests/";
    private static final String ASSISTANCE_TYPES_ATTRIBUTE = "assistanceTypes";
    private static final String MESSAGE_ATTRIBUTE = "message";
    private static final String EDIT_FORM_VIEW = "requests/edit-form";
    private static final String CREATE_FORM_VIEW = "requests/create-form";

    private final FundraiserService fundraisers;
    private final RequestAccessPolicy access;
    private final RequestService requestService;
    private final RequestVerificationService verificationService;
    private final UserRepository userRepository;

    public RequestWebController(RequestService requestService,
                                RequestVerificationService verificationService,
                                UserRepository userRepository, RequestAccessPolicy access,
                                FundraiserService fundraisers) {
        this.fundraisers = fundraisers;
        this.access = access;
        this.requestService = requestService;
        this.verificationService = verificationService;
        this.userRepository = userRepository;
    }

    @PreAuthorize(LIST_ROLES)
    @GetMapping
    public String list(Authentication authentication, Model model,
                       @RequestParam(required = false) String q,
                       @RequestParam(required = false) String type,
                       @RequestParam(defaultValue = "false") boolean hot,
                       @RequestParam(defaultValue = "1") int page) {
        boolean ownRequests = hasRole(authentication, "ROLE_APPLICANT");
        model.addAttribute("ownRequests", ownRequests);
        if (ownRequests) {
            model.addAttribute("requests", requestService.getRequestsByUser(currentUserId(authentication)));
        } else {
            addPool(model, requestService.getSharedPool(), q, type, hot, page);
        }
        if (hasRole(authentication, "ROLE_SYSTEM_ADMIN")) {
            model.addAttribute("pendingRequests",
                    requestService.getAllRequests(RequestStatus.PENDING_VERIFICATION));
        }
        model.addAttribute(ASSISTANCE_TYPES_ATTRIBUTE, requestService.getAssistanceTypes());
        return "requests/list";
    }

    static final int POOL_PAGE_SIZE = 20;

    private static void addPool(Model model, java.util.List<RequestResponse> pool, String q, String type, boolean hot, int page) {
        String needle = q == null ? "" : q.trim().toLowerCase(java.util.Locale.ROOT);
        String typeCode = type == null || type.isBlank() ? null : type;
        var filtered = pool.stream()
                .filter(r -> typeCode == null || typeCode.equals(r.assistanceType()))
                .filter(r -> !hot || r.hot())
                .filter(r -> needle.isEmpty() || contains(r.institutionName(), needle)
                        || contains(r.needDescription(), needle) || contains(r.situationDescription(), needle))
                .toList();
        int totalPages = Math.max(1, (filtered.size() + POOL_PAGE_SIZE - 1) / POOL_PAGE_SIZE);
        int current = Math.min(Math.max(page, 1), totalPages);
        model.addAttribute("requests", filtered.stream().skip((long) (current - 1) * POOL_PAGE_SIZE).limit(POOL_PAGE_SIZE).toList());
        model.addAttribute("q", q == null ? "" : q);
        model.addAttribute("type", typeCode);
        model.addAttribute("hotOnly", hot);
        model.addAttribute("page", current);
        model.addAttribute("totalPages", totalPages);
        model.addAttribute("totalCount", filtered.size());
    }

    private static boolean contains(String text, String needle) {
        return text != null && text.toLowerCase(java.util.Locale.ROOT).contains(needle);
    }

    @PreAuthorize(LIST_ROLES)
    @GetMapping("/{id}")
    public String details(@PathVariable Long id, Model model) {
        var request = requestService.getRequestById(id);
        model.addAttribute(REQUEST_ATTRIBUTE, request);
        var viewer = access.currentViewer();
        model.addAttribute("permissions", viewer.permissions(request));
        if (viewer.isAdmin() || viewer.isRepresentative()) {
            fundraisers.findFundraiserIdByRequestId(id).ifPresent(fundraiserId ->
                    model.addAttribute("fundraiserId", fundraiserId));
        }
        var permissions = viewer.permissions(request);
        if (viewer.isAdmin() || permissions.ownFundInProgress()) {
            userRepository.findById(request.requesterId())
                    .map(com.example.help_bridge.fundraising.user.entity.User::getPhone)
                    .filter(phone -> !phone.isBlank())
                    .ifPresent(phone -> model.addAttribute("requesterPhone", phone));
        }
        model.addAttribute("bookingUnavailable", viewer.isRepresentative() && request.status() == RequestStatus.NEW
                && viewer.fundStatus() != FundStatus.APPROVED);
        if (viewer.ownsUser(request.requesterId())
                && (request.status() == RequestStatus.IN_PROGRESS || request.status() == RequestStatus.CLOSED)) {
            fundraisers.getProgressForApplicant(id).ifPresent(progress -> {
                model.addAttribute("progress", progress);
                model.addAttribute("progressEvidences", progress.evidences().stream()
                        .map(com.example.help_bridge.fundraising.fundraiser.web.EvidenceLink::from).toList());
            });
        }
        if (request.status() == RequestStatus.REJECTED) {
            requestService.getRejectionComment(id).ifPresent(comment -> model.addAttribute("rejectionComment", comment));
        }
        model.addAttribute(ASSISTANCE_TYPES_ATTRIBUTE, requestService.getAssistanceTypes());
        model.addAttribute("documents", request.documents().stream().map(RequestDocumentLink::from).toList());
        return "requests/details";
    }

    @PreAuthorize("hasAnyRole('APPLICANT', 'SYSTEM_ADMIN')")
    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable Long id, Model model) {
        var request = requestService.getRequestById(id);
        var viewer = access.currentViewer();
        viewer.requireManage(request);
        if (!viewer.permissions(request).edit()) {
            throw new InvalidRequestStateException("Request is no longer pending verification");
        }
        model.addAttribute("form", EditRequestForm.from(request));
        prepareEditForm(id, model);
        return EDIT_FORM_VIEW;
    }

    @PreAuthorize("hasAnyRole('APPLICANT', 'SYSTEM_ADMIN')")
    @PostMapping("/{id}")
    public String update(@PathVariable Long id,
                         @Valid @ModelAttribute("form") EditRequestForm form,
                         BindingResult bindingResult,
                         Model model,
                         HttpServletResponse response,
                         RedirectAttributes redirectAttributes) {
        var request = requestService.getRequestById(id);
        var viewer = access.currentViewer();
        viewer.requireManage(request);
        prepareEditForm(id, model);
        if (!viewer.permissions(request).edit()) return editConflict(model, response);
        validateOtherType(form.requiresOtherText(), form.otherAssistanceType(), form.needDescription(), bindingResult);
        if (bindingResult.hasErrors()) return EDIT_FORM_VIEW;
        try {
            requestService.updateRequest(id, form.toDto());
        } catch (InvalidAssistanceTypeException exception) {
            bindingResult.rejectValue("assistanceType", "request.assistanceType.invalid", "Оберіть допустимий тип допомоги");
            return EDIT_FORM_VIEW;
        } catch (InvalidRequestStateException | ObjectOptimisticLockingFailureException exception) {
            return editConflict(model, response);
        }
        redirectAttributes.addFlashAttribute(MESSAGE_ATTRIBUTE, "Зміни до заявки збережено.");
        return REDIRECT_TO_REQUEST + id;
    }

    @PreAuthorize("hasAnyRole('APPLICANT', 'SYSTEM_ADMIN')")
    @GetMapping("/{id}/delete")
    public String deleteConfirmation(@PathVariable Long id, Model model) {
        var request = requestService.getRequestById(id);
        var viewer = access.currentViewer();
        viewer.requireManage(request);
        if (!viewer.permissions(request).delete()) {
            throw new InvalidRequestStateException("Request cannot be deleted in its current status");
        }
        model.addAttribute(REQUEST_ATTRIBUTE, request);
        model.addAttribute(ASSISTANCE_TYPES_ATTRIBUTE, requestService.getAssistanceTypes());
        return "requests/delete-confirmation";
    }

    @PreAuthorize("hasAnyRole('APPLICANT', 'SYSTEM_ADMIN')")
    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            requestService.deleteRequest(id);
            redirectAttributes.addFlashAttribute(MESSAGE_ATTRIBUTE, "Заявку №" + id + " та її документи видалено.");
        } catch (RequestNotFoundException exception) {
            redirectAttributes.addFlashAttribute(ERROR_ATTRIBUTE, "Заявку вже видалено або її не знайдено. Список оновлено.");
        } catch (InvalidRequestStateException | ObjectOptimisticLockingFailureException exception) {
            redirectAttributes.addFlashAttribute(ERROR_ATTRIBUTE, "Стан заявки змінився або її одночасно опрацювали. Видалення не виконано. Перевірте актуальний список заявок.");
        }
        return "redirect:/requests";
    }

    private void prepareEditForm(Long id, Model model) {
        model.addAttribute("requestId", id);
        model.addAttribute("conflict", false);
        model.addAttribute(ASSISTANCE_TYPES_ATTRIBUTE, requestService.getAssistanceTypes());
    }

    private String editConflict(Model model, HttpServletResponse response) {
        response.setStatus(HttpServletResponse.SC_CONFLICT);
        model.addAttribute("conflict", true);
        return EDIT_FORM_VIEW;
    }

    private void validateOtherType(boolean other, String otherText, String need, BindingResult errors) {
        if (other && (otherText == null || otherText.isBlank())) {
            errors.rejectValue("otherAssistanceType", "request.otherType.required", "Опишіть, який саме тип допомоги");
        } else if (other && need != null && ("[Інше: " + otherText.trim() + "] " + need).length() > 1000) {
            errors.rejectValue("needDescription", "request.need.tooLong", "Опис потреби разом з уточненням типу має містити не більше 1000 символів");
        }
    }

    @PreAuthorize(APPLICANT_ROLE)
    @GetMapping("/new")
    public String newForm(Model model) {
        if (!model.containsAttribute("form")) {
            model.addAttribute("form", CreateRequestForm.empty());
        }
        model.addAttribute(ASSISTANCE_TYPES_ATTRIBUTE, requestService.getAssistanceTypes());
        return CREATE_FORM_VIEW;
    }

    @PreAuthorize(APPLICANT_ROLE)
    @PostMapping
    public String create(@Valid @ModelAttribute("form") CreateRequestForm form,
                         BindingResult bindingResult,
                         Authentication authentication,
                         Model model,
                         RedirectAttributes redirectAttributes) {
        validateOtherType(form.requiresOtherText(), form.otherAssistanceType(), form.needDescription(), bindingResult);
        if (bindingResult.hasErrors()) {
            model.addAttribute(ASSISTANCE_TYPES_ATTRIBUTE, requestService.getAssistanceTypes());
            return CREATE_FORM_VIEW;
        }
        Long createdId;
        try {
            createdId = requestService.createRequest(form.toDto(currentUserId(authentication))).id();
        } catch (InvalidAssistanceTypeException e) {
            bindingResult.rejectValue("assistanceType", "request.assistanceType.invalid",
                    "Оберіть допустимий тип допомоги");
            model.addAttribute(ASSISTANCE_TYPES_ATTRIBUTE, requestService.getAssistanceTypes());
            return CREATE_FORM_VIEW;
        } catch (RequesterNotFoundException e) {
            bindingResult.reject("request.requester.notFound",
                    "Не вдалося визначити вашого користувача. Увійдіть у систему ще раз");
            model.addAttribute(ASSISTANCE_TYPES_ATTRIBUTE, requestService.getAssistanceTypes());
            return CREATE_FORM_VIEW;
        }
        redirectAttributes.addFlashAttribute(MESSAGE_ATTRIBUTE,
                "Заявку подано. Вона з'явиться у спільному пулі після підтвердження адміністратором.");
        return REDIRECT_TO_REQUEST + createdId;
    }

    @PreAuthorize(ADMIN_ROLE)
    @GetMapping("/{id}/reject")
    public String rejectConfirmation(@PathVariable Long id, Model model) {
        var request = requestService.getRequestById(id);
        if (!access.currentViewer().permissions(request).review()) {
            throw new InvalidRequestStateException("Request is no longer pending verification");
        }
        model.addAttribute(REQUEST_ATTRIBUTE, request);
        return "requests/reject-confirmation";
    }

    @PreAuthorize(ADMIN_ROLE)
    @PostMapping("/{id}/review")
    public String review(@PathVariable Long id,
                         @RequestParam boolean approved,
                         @RequestParam(defaultValue = "false") boolean fromDetails,
                         RedirectAttributes redirectAttributes) {
        try {
            verificationService.reviewRequest(id, new RequestVerificationDto(approved, null));
            redirectAttributes.addFlashAttribute(MESSAGE_ATTRIBUTE,
                    approved ? "Заявку підтверджено, вона у спільному пулі." : "Заявку відхилено. Вона зберігається зі статусом «Відхилена».");
        } catch (RequestNotFoundException e) {
            redirectAttributes.addFlashAttribute(ERROR_ATTRIBUTE, "Заявку вже видалено або її не знайдено. Список оновлено — перевірте актуальні заявки.");
            redirectAttributes.addFlashAttribute("messageSection", "verification");
            return "redirect:/requests#verification";
        } catch (InvalidRequestStateException | ObjectOptimisticLockingFailureException e) {
            redirectAttributes.addFlashAttribute(ERROR_ATTRIBUTE, fromDetails
                    ? "Стан заявки змінився або її вже опрацювали. Перевірте актуальний статус заявки."
                    : "Стан заявки змінився або її вже опрацювали. Список оновлено — перевірте доступні дії.");
        }
        if (fromDetails) return REDIRECT_TO_REQUEST + id;
        redirectAttributes.addFlashAttribute("messageSection", "verification");
        return "redirect:/requests#verification";
    }

    private static boolean hasRole(Authentication authentication, String authority) {
        return authentication.getAuthorities().stream()
                .anyMatch(a -> authority.equals(a.getAuthority()));
    }

    private Long currentUserId(Authentication authentication) {
        String username = authentication.getName();
        String email = username.substring(username.indexOf(':') + 1);
        return userRepository.findByEmailIgnoreCase(email)
                .map(User::getId)
                .orElseThrow(() -> new AccessDeniedException("Applicant account was not found"));
    }
}