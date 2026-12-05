package com.example.help_bridge.ai.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Entity
@Table(name = "ai_photo_analyses", indexes = @Index(
        name = "idx_ai_photo_analyses_history", columnList = "volunteer_id, processed_at DESC, id DESC"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PhotoAnalysis {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private long volunteerId;

    @Column(nullable = false)
    private String fileName;

    @Column(nullable = false, length = 50)
    private String contentType;

    @Embedded
    private PhotoAnalysisResult result;

    @Column(nullable = false, length = 20)
    @Enumerated(EnumType.STRING)
    private Status status;

    @Column(nullable = false)
    private Instant processedAt;

    public PhotoAnalysis(long volunteerId, String fileName, String contentType, PhotoAnalysisResult result,
                         Status status, Instant processedAt) {
        this.volunteerId = volunteerId;
        this.fileName = fileName;
        this.contentType = contentType;
        this.result = result;
        this.status = status;
        this.processedAt = processedAt;
    }

    public enum Status {
        COMPLETED, FALLBACK
    }
}
