package com.example.help_bridge.ai.service;

import com.example.help_bridge.ai.entity.PhotoAnalysis;
import com.example.help_bridge.ai.entity.PhotoAnalysisResult;

import java.time.Instant;

public record PhotoAnalysisResponse(Long id, String fileName, String contentType, PhotoAnalysisResult result,
                                    PhotoAnalysis.Status status, Instant processedAt) {
    static PhotoAnalysisResponse from(PhotoAnalysis analysis) {
        return new PhotoAnalysisResponse(analysis.getId(), analysis.getFileName(), analysis.getContentType(),
                analysis.getResult(), analysis.getStatus(), analysis.getProcessedAt());
    }
}
