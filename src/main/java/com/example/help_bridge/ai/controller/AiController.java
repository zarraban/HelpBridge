package com.example.help_bridge.ai.controller;

import com.example.help_bridge.ai.service.InvalidPhotoException;
import com.example.help_bridge.ai.service.PhotoAnalysisService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/my/ai/analyses")
@PreAuthorize("hasRole('VOLUNTEER')")
@RequiredArgsConstructor
public class AiController {
    private static final String VIEW = "ai/analyses";
    private static final int PAGE_SIZE = 10;
    private final PhotoAnalysisService analyses;

    @GetMapping
    public String history(@RequestParam(defaultValue = "0") @Min(0) @Max(Integer.MAX_VALUE / PAGE_SIZE) int page,
                          Model model) {
        model.addAttribute("history", analyses.history(page, PAGE_SIZE));
        return VIEW;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public String analyze(@RequestPart(value = "file", required = false) MultipartFile file,
                          RedirectAttributes redirect) {
        var result = analyses.analyze(file);
        redirect.addAttribute("id", result.id());
        return "redirect:/my/ai/analyses#analysis-{id}";
    }

    @ExceptionHandler(InvalidPhotoException.class)
    public ModelAndView invalidPhoto(InvalidPhotoException exception) {
        var view = new ModelAndView(VIEW, HttpStatus.valueOf(exception.getStatusCode().value()));
        view.addObject("error", exception.getReason());
        view.addObject("history", analyses.history(0, PAGE_SIZE));
        return view;
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ModelAndView oversizedPhoto() {
        return invalidPhoto(new InvalidPhotoException(HttpStatus.CONTENT_TOO_LARGE, "Розмір фото має бути до 5 МБ."));
    }
}
