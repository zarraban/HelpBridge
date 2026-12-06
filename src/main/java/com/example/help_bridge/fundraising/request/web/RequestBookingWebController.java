package com.example.help_bridge.fundraising.request.web;

import com.example.help_bridge.fundraising.fund.exception.FundNotFoundException;
import com.example.help_bridge.fundraising.fund.repository.FundRepository;
import com.example.help_bridge.fundraising.request.exception.FundNotApprovedForBookingException;
import com.example.help_bridge.fundraising.request.exception.InvalidRequestStateException;
import com.example.help_bridge.fundraising.request.exception.RequestNotFoundException;
import com.example.help_bridge.fundraising.request.security.RequestAccessPolicy;
import com.example.help_bridge.fundraising.request.service.RequestBookingService;
import com.example.help_bridge.fundraising.request.service.RequestService;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/requests/{id}/book")
@PreAuthorize("hasRole('FUND_REPRESENTATIVE')")
public class RequestBookingWebController {

    private static final String ERROR_ATTRIBUTE = "error";
    private static final String REDIRECT_TO_REQUESTS = "redirect:/requests";

    private final RequestAccessPolicy access;
    private final RequestService requests;
    private final RequestBookingService booking;
    private final FundRepository funds;

    public RequestBookingWebController(RequestAccessPolicy access, RequestService requests,
                                       RequestBookingService booking, FundRepository funds) {
        this.access = access;
        this.requests = requests;
        this.booking = booking;
        this.funds = funds;
    }

    @GetMapping
    public String confirmation(@PathVariable Long id, Model model, RedirectAttributes redirect) {
        var viewer = access.currentViewer();
        try {
            var request = requests.getRequestById(id);
            if (!viewer.permissions(request).book()) {
                if (viewer.permissions(request).ownFundInProgress()) {
                    redirect.addFlashAttribute("message", "Ваш фонд уже взяв цю заявку в роботу.");
                    return "redirect:/requests/" + id;
                }
                redirect.addFlashAttribute(ERROR_ATTRIBUTE, "Бронювання недоступне: перевірте актуальний стан заявки та схвалення вашого фонду.");
                return REDIRECT_TO_REQUESTS;
            }
            var fund = funds.findById(viewer.fundId()).orElseThrow(() -> new FundNotFoundException(viewer.fundId()));
            model.addAttribute("request", request);
            model.addAttribute("fundName", fund.getFundName());
            return "requests/booking-confirmation";
        } catch (RequestNotFoundException e) {
            redirect.addFlashAttribute(ERROR_ATTRIBUTE, "Заявку видалено або її не знайдено. Список оновлено.");
        } catch (AccessDeniedException e) {
            redirect.addFlashAttribute(ERROR_ATTRIBUTE, "Заявка вже недоступна для вашого фонду. Перевірте оновлений список.");
        } catch (FundNotFoundException e) {
            redirect.addFlashAttribute(ERROR_ATTRIBUTE, "Бронювання недоступне: ваш фонд не знайдено.");
        }
        return REDIRECT_TO_REQUESTS;
    }

    @PostMapping
    public String book(@PathVariable Long id, RedirectAttributes redirect) {
        var viewer = access.currentViewer();
        try {
            booking.bookRequest(id, viewer.fundId());
            redirect.addFlashAttribute("message", "Заявку заброньовано. Ваш фонд узяв її в роботу.");
            return "redirect:/requests/" + id;
        } catch (RequestNotFoundException e) {
            redirect.addFlashAttribute(ERROR_ATTRIBUTE, "Заявку видалено або її не знайдено. Список оновлено.");
        } catch (FundNotApprovedForBookingException | FundNotFoundException e) {
            redirect.addFlashAttribute(ERROR_ATTRIBUTE, "Бронювання недоступне: ваш фонд має бути схвалений та доступний у системі.");
        } catch (InvalidRequestStateException | ObjectOptimisticLockingFailureException e) {
            redirect.addFlashAttribute(ERROR_ATTRIBUTE, "Заявка вже не доступна для бронювання: її міг узяти в роботу інший фонд. Перевірте оновлений список.");
        }
        return REDIRECT_TO_REQUESTS;
    }
}
