package com.example.help_bridge.fundraising.request.web;

import com.example.help_bridge.fundraising.fundraiser.exception.InvalidFundraiserStateException;
import com.example.help_bridge.fundraising.request.entity.RequestStatus;
import com.example.help_bridge.fundraising.request.exception.InvalidRequestStateException;
import com.example.help_bridge.fundraising.request.exception.RequestNotFoundException;
import com.example.help_bridge.fundraising.request.security.RequestAccessPolicy;
import com.example.help_bridge.fundraising.request.service.RequestBookingService;
import com.example.help_bridge.fundraising.request.service.RequestService;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/requests/{id}/release")
@PreAuthorize("hasAnyRole('FUND_REPRESENTATIVE', 'SYSTEM_ADMIN')")
public class RequestReleaseWebController {

    private static final String ERROR_ATTRIBUTE = "error";
    private static final String REDIRECT_TO_REQUESTS = "redirect:/requests";

    private final RequestAccessPolicy access;
    private final RequestService requests;
    private final RequestBookingService booking;

    public RequestReleaseWebController(RequestAccessPolicy access, RequestService requests, RequestBookingService booking) {
        this.access = access;
        this.requests = requests;
        this.booking = booking;
    }

    @GetMapping
    public String confirmation(@PathVariable Long id, Model model, RedirectAttributes redirect) {
        try {
            var viewer = access.currentViewer();
            var request = requests.getRequestById(id);
            boolean allowed = request.status() == RequestStatus.IN_PROGRESS
                    && (viewer.isAdmin() || viewer.permissions(request).ownFundInProgress());
            if (!allowed) {
                redirect.addFlashAttribute(ERROR_ATTRIBUTE, "Повернути заявку до пулу неможливо: вона не в роботі вашого фонду.");
                return "redirect:/requests/" + id;
            }
            model.addAttribute("request", request);
            return "requests/release-confirmation";
        } catch (RequestNotFoundException e) {
            redirect.addFlashAttribute(ERROR_ATTRIBUTE, "Заявку видалено або її не знайдено.");
        } catch (AccessDeniedException e) {
            redirect.addFlashAttribute(ERROR_ATTRIBUTE, "Ця заявка недоступна для вашого фонду.");
        }
        return REDIRECT_TO_REQUESTS;
    }

    @PostMapping
    public String release(@PathVariable Long id, RedirectAttributes redirect) {
        try {
            booking.releaseRequest(id);
            redirect.addFlashAttribute("message", "Заявку повернено до спільного пулу.");
            return REDIRECT_TO_REQUESTS;
        } catch (RequestNotFoundException e) {
            redirect.addFlashAttribute(ERROR_ATTRIBUTE, "Заявку видалено або її не знайдено.");
            return REDIRECT_TO_REQUESTS;
        } catch (InvalidFundraiserStateException e) {
            redirect.addFlashAttribute(ERROR_ATTRIBUTE, "До збору вже додано докази, тож бронювання скасувати не можна. Завершіть збір.");
        } catch (InvalidRequestStateException | ObjectOptimisticLockingFailureException e) {
            redirect.addFlashAttribute(ERROR_ATTRIBUTE, "Стан заявки змінився. Перевірте актуальні дані.");
        } catch (AccessDeniedException e) {
            redirect.addFlashAttribute(ERROR_ATTRIBUTE, "Ця заявка недоступна для вашого фонду.");
            return REDIRECT_TO_REQUESTS;
        }
        return "redirect:/requests/" + id;
    }
}
