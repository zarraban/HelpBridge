package com.example.help_bridge.users.donor.batch;

import org.springframework.http.HttpStatus;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/batch")
@RequiredArgsConstructor
@Tag(name = "Batch Jobs", description = "Оркестрація пакетного ETL-імпорту донорів (Spring Batch)")
public class DonorBatchController {

    private final DonorBatchLauncherService launcherService;

    @Operation(
            summary = "Запустити пакетний імпорт донорів із CSV",
            description = "Запускає Spring Batch конвеєр donorCsvImportJob для вказаного збору. "
                    + "Очікується CSV у UTF-8 із заголовком firstName,lastName,email,phone.")
    @ApiResponse(responseCode = "202", description = "Пакетне завдання виконано / прийнято до обробки")
    @ApiResponse(responseCode = "422", description = "Пакетне завдання завершилось невдало, у тілі відповіді статус і лічильники",
            content = @Content(schema = @Schema(implementation = DonorBatchExecutionResponse.class)))
    @ApiResponse(responseCode = "400", description = "Некоректний файл імпорту",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "Недостатньо прав доступу до збору",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Збір не знайдено",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @PostMapping(
            value = "/fundraisers/{fundraiserId}/donors-import",
            consumes = {MediaType.MULTIPART_FORM_DATA_VALUE, MediaType.ALL_VALUE})
    public ResponseEntity<DonorBatchExecutionResponse> startDonorImport(
            @PathVariable Long fundraiserId,
            @RequestPart(value = "file", required = false) MultipartFile file) {
        DonorBatchExecutionResponse execution = launcherService.triggerImport(fundraiserId, file);
        HttpStatus status = "COMPLETED".equals(execution.status()) ? HttpStatus.ACCEPTED : HttpStatus.UNPROCESSABLE_CONTENT;
        return ResponseEntity.status(status).body(execution);
    }

    @Operation(summary = "Перевірити статус та метрики виконання пакетного завдання за executionId")
    @ApiResponse(responseCode = "200", description = "Інформація про виконання завдання")
    @ApiResponse(responseCode = "403", description = "Недостатньо прав доступу",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Запуск не знайдено")
    @GetMapping("/executions/{executionId}")
    public ResponseEntity<DonorBatchExecutionResponse> getExecutionStatus(@PathVariable long executionId) {
        return launcherService.findExecution(executionId)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
