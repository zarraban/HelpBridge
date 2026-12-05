package com.example.help_bridge.ai.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

@Embeddable
public record PhotoAnalysisResult(
        @Column(nullable = false, length = 1000) String description,
        @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20) Clarity clarity,
        @Column(nullable = false, length = 500) String recommendation) {

    public enum Clarity {
        CLEAR, NEEDS_RETAKE, UNKNOWN
    }
}
