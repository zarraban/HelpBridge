package com.example.help_bridge.fundraising.request.service;

import com.example.help_bridge.fundraising.request.dto.request.RequestDocumentDto.DocumentResponse;
import com.example.help_bridge.fundraising.request.dto.request.RequestDto.RequestResponse;
import com.example.help_bridge.fundraising.request.entity.Request;
import com.example.help_bridge.fundraising.request.entity.RequestDocument;

final class RequestMapper {

    private RequestMapper() {}

    static RequestResponse toResponse(Request request) {
        return new RequestResponse(
                request.getId(),
                request.getRequester().getId(),
                request.getFund() != null ? request.getFund().getId() : null,
                request.getAssistanceType().getCode(),
                request.getAmount(),
                request.getDeadline(),
                request.getSituationDescription(),
                request.getNeedDescription(),
                request.getInstitutionName(),
                request.getApplicationNumber(),
                request.getStatus(),
                request.isExpired(),
                request.getCreatedAt(),
                request.getDocuments().stream()
                        .map(RequestMapper::toDocumentResponse)
                        .toList(),
                request.getInstitutionContact(),
                request.getAdditionalInfo()
        );
    }

    private static DocumentResponse toDocumentResponse(RequestDocument d) {
        return new DocumentResponse(d.getId(), d.getFileName(), d.getFileUrl());
    }
}