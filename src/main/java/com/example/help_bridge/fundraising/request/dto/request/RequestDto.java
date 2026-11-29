package com.example.help_bridge.fundraising.request.dto.request;

import com.example.help_bridge.fundraising.request.dto.request.RequestDocumentDto.DocumentResponse;
import com.example.help_bridge.fundraising.request.entity.RequestStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class RequestDto {

    private RequestDto() {}

    @Schema(description = "Дані для створення запиту на допомогу")
    public record CreateRequestRequest(
            @Schema(description = "Id користувача, який створює запит", example = "1")
            @NotNull(message = "User ID is mandatory")
            Long userId,

            @Schema(description = "Тип допомоги", example = "MEDICAL")
            @NotBlank(message = "Assistance type is mandatory")
            String assistanceType,

            @Schema(description = "Потрібна сума, грн", example = "15000.00")
            @NotNull(message = "Amount is mandatory")
            @Positive(message = "Amount must be greater than zero")
            @Digits(integer = 17, fraction = 2, message = "Amount must have at most 17 integer digits and 2 decimal places")
            BigDecimal amount,

            @Schema(description = "Крайній термін (у майбутньому)", example = "2027-01-15")
            @NotNull(message = "Deadline is mandatory")
            @Future(message = "Deadline must be in the future")
            LocalDate deadline,

            @Schema(description = "Опис ситуації", example = "Потрібне термінове лікування після травми")
            @NotBlank(message = "Situation description is mandatory")
            @Size(max = 1000, message = "Situation description is too long")
            String situationDescription,

            @Schema(description = "Опис потреби", example = "Оплата операції та реабілітації")
            @NotBlank(message = "Need description is mandatory")
            @Size(max = 1000, message = "Need description is too long")
            String needDescription,

            @Schema(description = "Назва закладу", example = "Київська міська лікарня №1")
            @NotBlank(message = "Institution name is mandatory")
            String institutionName,

            @Schema(description = "Номер заявки", example = "APP-2026-0001")
            @NotBlank(message = "Application number is mandatory")
            String applicationNumber,

            @Schema(description = "Згода на обробку персональних даних (має бути true)", example = "true")
            @NotNull(message = "Data processing consent is mandatory")
            @AssertTrue(message = "Consent to data processing must be given")
            Boolean dataProcessingConsent,

            @Schema(description = "Офіційний email або телефон установи, що може підтвердити обставини", example = "info@clinic.org")
            @NotBlank(message = "Institution contact is mandatory")
            @Size(max = 150, message = "Institution contact is too long")
            @Pattern(regexp = "^(\\+?[0-9][0-9 ()\\-]{5,18}[0-9]|[^@\\s]+@[^@\\s]+\\.[^@\\s]{2,})$", message = "Institution contact must be an e-mail address or a phone number")
            String institutionContact,

            @Schema(description = "Додаткова інформація для перевірки (необов'язково): дата події, номер звернення тощо")
            @Size(max = 1000, message = "Additional information is too long")
            String additionalInfo
    ) {
        public CreateRequestRequest(Long userId, String assistanceType, BigDecimal amount, LocalDate deadline,
                                    String situationDescription, String needDescription, String institutionName,
                                    String applicationNumber, Boolean dataProcessingConsent) {
            this(userId, assistanceType, amount, deadline, situationDescription, needDescription,
                    institutionName, applicationNumber, dataProcessingConsent, null, null);
        }
    }

    @Schema(description = "Дані для оновлення запиту")
    public record UpdateRequestRequest(
            @Schema(example = "MEDICAL")
            @NotBlank(message = "Assistance type is mandatory")
            String assistanceType,

            @Schema(example = "20000.00")
            @NotNull(message = "Amount is mandatory")
            @Positive(message = "Amount must be greater than zero")
            @Digits(integer = 17, fraction = 2, message = "Amount must have at most 17 integer digits and 2 decimal places")
            BigDecimal amount,

            @Schema(example = "2027-02-01")
            @NotNull(message = "Deadline is mandatory")
            @Future(message = "Deadline must be in the future")
            LocalDate deadline,

            @Schema(example = "Потрібне термінове лікування після травми")
            @NotBlank(message = "Situation description is mandatory")
            @Size(max = 1000, message = "Situation description is too long")
            String situationDescription,

            @Schema(example = "Оплата операції та реабілітації")
            @NotBlank(message = "Need description is mandatory")
            @Size(max = 1000, message = "Need description is too long")
            String needDescription,

            @Schema(example = "Київська міська лікарня №1")
            @NotBlank(message = "Institution name is mandatory")
            String institutionName,

            @Schema(example = "APP-2026-0001")
            @NotBlank(message = "Application number is mandatory")
            String applicationNumber,

            @Schema(example = "info@clinic.org")
            @NotBlank(message = "Institution contact is mandatory")
            @Size(max = 150, message = "Institution contact is too long")
            @Pattern(regexp = "^(\\+?[0-9][0-9 ()\\-]{5,18}[0-9]|[^@\\s]+@[^@\\s]+\\.[^@\\s]{2,})$", message = "Institution contact must be an e-mail address or a phone number")
            String institutionContact,

            @Size(max = 1000, message = "Additional information is too long")
            String additionalInfo
    ) {
        public UpdateRequestRequest(String assistanceType, BigDecimal amount, LocalDate deadline,
                                    String situationDescription, String needDescription, String institutionName,
                                    String applicationNumber) {
            this(assistanceType, amount, deadline, situationDescription, needDescription,
                    institutionName, applicationNumber, null, null);
        }
    }

    @Schema(description = "Інформація про запит на допомогу")
    public record RequestResponse(
            @Schema(example = "1") Long id,
            @Schema(example = "1") Long requesterId,
            @Schema(description = "Id фонду, що забронював запит (null, якщо ще ні)", example = "1") Long fundId,
            @Schema(example = "MEDICAL") String assistanceType,
            @Schema(example = "15000.00") BigDecimal amount,
            @Schema(example = "2027-01-15") LocalDate deadline,
            @Schema(example = "Потрібне термінове лікування після травми") String situationDescription,
            @Schema(example = "Оплата операції та реабілітації") String needDescription,
            @Schema(example = "Київська міська лікарня №1") String institutionName,
            @Schema(example = "APP-2026-0001") String applicationNumber,
            @Schema(description = "Поточний статус запиту") RequestStatus status,
            @Schema(description = "Прапорець «гарячого» запиту (true, якщо термін минув)", example = "false") boolean hot,
            @Schema(example = "2026-10-07T23:30:00") LocalDateTime createdAt,
            List<DocumentResponse> documents,
            @Schema(description = "Email або телефон установи") String institutionContact,
            @Schema(description = "Додаткова інформація для перевірки") String additionalInfo
    ) {
        public RequestResponse(Long id, Long requesterId, Long fundId, String assistanceType, BigDecimal amount,
                               LocalDate deadline, String situationDescription, String needDescription,
                               String institutionName, String applicationNumber, RequestStatus status, boolean hot,
                               LocalDateTime createdAt, List<DocumentResponse> documents) {
            this(id, requesterId, fundId, assistanceType, amount, deadline, situationDescription, needDescription,
                    institutionName, applicationNumber, status, hot, createdAt, documents, null, null);
        }
    }
}