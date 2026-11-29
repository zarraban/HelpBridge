package com.example.help_bridge.fundraising.fundraiser.web;

import com.example.help_bridge.fundraising.fundraiser.service.FundraiserService;
import com.example.help_bridge.fundraising.fundraiser.dto.response.FundraiserResponse;
import com.example.help_bridge.fundraising.fundraiser.entity.FundraiserStatus;
import com.example.help_bridge.fundraising.fundraiser.exception.FundraiserNotFoundException;
import com.example.help_bridge.fundraising.fundraiser.exception.InvalidFundraiserStateException;
import com.example.help_bridge.fundraising.request.service.RequestService;
import com.example.help_bridge.fundraising.request.exception.RequestNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import com.example.help_bridge.fundraising.fundraiser.service.FundraiserAssignmentService;
import com.example.help_bridge.fundraising.fundraiser.spi.FundTeam;

@Controller
@RequestMapping("/fundraisers")
@PreAuthorize("hasAnyRole('SYSTEM_ADMIN', 'FUND_REPRESENTATIVE')")
@RequiredArgsConstructor
public class FundraiserWebController {
    private final FundraiserService fundraisers;
    private final RequestService requests;
    private final FundraiserAssignmentService assignments;
    private final FundTeam volunteers;

    @GetMapping("/{id}")
    public String details(@PathVariable Long id, Model model) {
        var fundraiser = fundraisers.getFundraiserById(id);
        addClosingState(fundraiser, model);
        model.addAttribute("assignments", assignments.getFundraiserAssignments(id));
        model.addAttribute("volunteerNames", Map.of());
        model.addAttribute("canAssign", false);
        model.addAttribute("evidences", fundraiser.evidences().stream().map(EvidenceLink::from).toList());
        if (fundraiser.requestId() != null) {
            try {
                var request = requests.getRequestById(fundraiser.requestId());
                model.addAttribute("request", request);
                if (request.fundId() != null) {
                    var team = volunteers.activeMembers(request.fundId());
                    Map<Long, String> names = new java.util.HashMap<>(team.stream().collect(Collectors.toMap(
                            v -> v.id(), v -> v.firstName() + " " + v.lastName())));
                    // Volunteers removed from the team still appear in the history, marked as inactive.
                    var historical = assignments.getFundraiserAssignments(id).stream()
                            .map(a -> a.volunteerId()).filter(java.util.Objects::nonNull)
                            .filter(volunteerId -> !names.containsKey(volunteerId)).toList();
                    if (!historical.isEmpty()) {
                        volunteers.names(request.fundId(), historical).forEach(names::putIfAbsent);
                    }
                    model.addAttribute("volunteerNames", names);
                    model.addAttribute("canAssign", fundraiser.status() != FundraiserStatus.CLOSED);
                }
                model.addAttribute("assistanceTypes", requests.getAssistanceTypes());
            } catch (RequestNotFoundException exception) {
                model.addAttribute("requestUnavailable", true);
            }
        }
        return "fundraisers/details";
    }


    @GetMapping("/{id}/close")
    public String closeConfirmation(@PathVariable Long id, Model model) {
        addClosingState(fundraisers.getFundraiserById(id), model);
        return "fundraisers/close-confirmation";
    }

    @PostMapping("/{id}/close")
    public String close(@PathVariable Long id, RedirectAttributes redirect) {
        try {
            fundraisers.closeFundraiser(id);
            redirect.addFlashAttribute("message", "Збір успішно закрито. Дату закриття збережено.");
        } catch (FundraiserNotFoundException exception) {
            redirect.addFlashAttribute("error", "Збір видалено або його не знайдено. Перевірте актуальний список.");
            return "redirect:/fundraisers";
        } catch (InvalidFundraiserStateException exception) {
            redirect.addFlashAttribute("error", "Закриття недоступне: збір уже закрито або він не має доказів. Перевірте актуальний стан нижче.");
        }
        return "redirect:/fundraisers/" + id;
    }

    private static void addClosingState(FundraiserResponse fundraiser, Model model) {
        boolean closed = fundraiser.status() == FundraiserStatus.CLOSED;
        boolean hasEvidence = !fundraiser.evidences().isEmpty();
        model.addAttribute("fundraiser", fundraiser);
        model.addAttribute("closed", closed);
        model.addAttribute("hasEvidence", hasEvidence);
        model.addAttribute("canClose", !closed && hasEvidence);
    }

    @GetMapping
    public String list(@RequestParam(defaultValue = "createdAt") String sortBy,
                       @RequestParam(defaultValue = "asc") String sort,
                       @RequestParam(defaultValue = "1") Long page,
                       @RequestParam(defaultValue = "5") Long size,
                       Model model, RedirectAttributes redirect) {
        var result = fundraisers.getFundraisers(sortBy, sort, page, size);
        int lastPage = Math.max(1, result.getTotalPages());
        if (page > lastPage) {
            redirect.addFlashAttribute("message", "Сторінка більше не містить зборів. Показано актуальний список.");
            return "redirect:" + UriComponentsBuilder.fromPath("/fundraisers")
                    .queryParam("sortBy", sortBy).queryParam("sort", sort)
                    .queryParam("size", size).queryParam("page", lastPage).build().encode().toUriString();
        }
        model.addAttribute("fundraisers", result);
        model.addAttribute("sortBy", sortBy);
        model.addAttribute("sort", sort.toLowerCase(java.util.Locale.ROOT));
        model.addAttribute("page", page);
        model.addAttribute("size", size);
        model.addAttribute("pageSizes", List.of(5L, 10L, 20L, 50L, 100L));
        return "fundraisers/list";
    }
}
