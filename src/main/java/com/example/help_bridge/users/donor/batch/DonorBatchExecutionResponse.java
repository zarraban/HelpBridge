package com.example.help_bridge.users.donor.batch;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Статус та метрики пакетного імпорту донорів")
public record DonorBatchExecutionResponse(
        @Schema(example = "1") long executionId,
        @Schema(example = "donorCsvImportJob") String jobName,
        @Schema(example = "COMPLETED") String status,
        @Schema(example = "10") Long fundraiserId,
        @Schema(example = "5") long readCount,
        @Schema(example = "3") long writeCount,
        @Schema(example = "1") long filterCount,
        @Schema(example = "1") long skipCount
) {
}
