package com.example.help_bridge.ai.controller;

import com.example.help_bridge.ai.service.PhotoAnalysisResponse;
import com.example.help_bridge.ai.service.PhotoAnalysisService;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/ai/analyses")
@PreAuthorize("hasRole('VOLUNTEER')")
@RequiredArgsConstructor
@SecurityScheme(name = "bearerAuth", type = SecuritySchemeType.HTTP, scheme = "bearer", bearerFormat = "JWT")
@SecurityRequirement(name = "bearerAuth")
public class AiRestController {
    private static final int MAX_PAGE_SIZE = 50;
    private final PhotoAnalysisService analyses;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public PhotoAnalysisResponse analyze(@RequestPart("file") MultipartFile file) {
        return analyses.analyze(file);
    }

    @GetMapping
    public History history(@RequestParam(defaultValue = "0") @Min(0) @Max(Integer.MAX_VALUE / MAX_PAGE_SIZE) int page,
                           @RequestParam(defaultValue = "10") @Min(1) @Max(MAX_PAGE_SIZE) int size) {
        var history = analyses.history(page, size);
        return new History(history.getContent(), history.getTotalElements(), history.getTotalPages(),
                history.getNumber(), history.getSize());
    }

    public record History(List<PhotoAnalysisResponse> content, long totalElements, int totalPages, int page, int size) {
    }
}
