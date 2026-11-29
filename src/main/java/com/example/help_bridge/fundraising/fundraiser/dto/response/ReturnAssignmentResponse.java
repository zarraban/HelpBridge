package com.example.help_bridge.fundraising.fundraiser.dto.response;

import com.example.help_bridge.fundraising.fundraiser.entity.AssignmentStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record ReturnAssignmentResponse(
        Long assignmentId,
        Long fundraiserId,
        AssignmentStatus status,
        LocalDateTime finishedAt,
        String returnReason,
        BigDecimal shortfallAmount
) {
    public ReturnAssignmentResponse(Long assignmentId, Long fundraiserId, AssignmentStatus status,
                                    LocalDateTime finishedAt, String returnReason) {
        this(assignmentId, fundraiserId, status, finishedAt, returnReason, null);
    }
}
