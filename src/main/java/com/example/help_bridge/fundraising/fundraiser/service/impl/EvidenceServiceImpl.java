package com.example.help_bridge.fundraising.fundraiser.service.impl;

import com.example.help_bridge.common.audit.AuditAction;
import com.example.help_bridge.fundraising.fundraiser.exception.FundraiserNotFoundException;
import com.example.help_bridge.fundraising.fundraiser.exception.EvidenceNotFoundException;
import com.example.help_bridge.fundraising.fundraiser.entity.FundraiserStatus;
import com.example.help_bridge.fundraising.fundraiser.exception.InvalidEvidenceException;
import com.example.help_bridge.fundraising.fundraiser.exception.InvalidFundraiserStateException;
import com.example.help_bridge.fundraising.fundraiser.dto.request.AddEvidenceRequest;
import com.example.help_bridge.fundraising.fundraiser.dto.response.EvidenceResponse;
import com.example.help_bridge.fundraising.fundraiser.entity.Evidence;
import com.example.help_bridge.fundraising.fundraiser.entity.Fundraiser;
import com.example.help_bridge.fundraising.fundraiser.repository.EvidenceRepository;
import com.example.help_bridge.fundraising.fundraiser.repository.FundraiserRepository;
import com.example.help_bridge.fundraising.fundraiser.service.EvidenceService;
import com.example.help_bridge.fundraising.fundraiser.strategy.EvidenceValidatorStrategy;
import com.example.help_bridge.fundraising.fundraiser.security.FundraiserAccessPolicy;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Service
@Transactional
@RequiredArgsConstructor
public class EvidenceServiceImpl implements EvidenceService {

    private final EvidenceRepository evidenceRepository;
    private final FundraiserRepository fundraiserRepository;
    private final List<EvidenceValidatorStrategy> strategies;
    private final FundraiserAccessPolicy access;

    @Override
    @AuditAction("EVIDENCE_ADDED")
    public EvidenceResponse addEvidenceToFundraiser(Long fundraiserId, AddEvidenceRequest request) {
        Fundraiser fundraiser = fundraiserRepository.findById(fundraiserId)
                .orElseThrow(() -> new FundraiserNotFoundException("Fundraiser with ID " + fundraiserId + " not found"));

        access.requireAddEvidence(fundraiser);

        if (fundraiser.getStatus() == FundraiserStatus.CLOSED || fundraiser.getStatus() == FundraiserStatus.CANCELLED) {
            throw new InvalidFundraiserStateException("Cannot add evidence to a closed fundraiser");
        }

        Evidence evidence = new Evidence();
        evidence.setFundraiser(fundraiser);
        evidence.setReceiptNumber(request.receiptNumber());
        evidence.setAttachmentUrl(request.attachmentUrl());
        evidence.setRecipientFeedback(request.recipientFeedback());
        evidence.setReportTitle(blankToNull(request.reportTitle()));
        evidence.setReportDescription(blankToNull(request.reportDescription()));
        evidence.setReportUrl(blankToNull(request.reportUrl()));
        evidence.setCreatedAt(LocalDateTime.now());

        boolean isValid = false;
        for (EvidenceValidatorStrategy strategy : strategies) {
            if (strategy.supports(evidence)) {
                strategy.validate(evidence);
                isValid = true;
            }
        }

        if (!isValid) {
            throw new InvalidEvidenceException("Provided evidence does not match any known format");
        }

        Evidence saved = evidenceRepository.save(evidence);
        return mapToResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<EvidenceResponse> getEvidencesByFundraiserId(Long fundraiserId) {
        Fundraiser fundraiser = fundraiserRepository.findById(fundraiserId)
                .orElseThrow(() -> new FundraiserNotFoundException("Fundraiser with ID " + fundraiserId + " not found"));
        access.requireView(fundraiser);
        return evidenceRepository.findAllByFundraiserIdOrderByCreatedAtAsc(fundraiserId).stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    @Override
    @AuditAction("EVIDENCE_DELETED")
    public String deleteEvidenceById(Long evidenceId) {
        Evidence evidence = evidenceRepository.findById(evidenceId)
                .orElseThrow(() -> new EvidenceNotFoundException(evidenceId));
        access.requireRepresentative(evidence.getFundraiser());
        evidenceRepository.delete(evidence);
        return "Deleted successfully";
    }

    private EvidenceResponse mapToResponse(Evidence e) {
        return new EvidenceResponse(
                e.getId(),
                e.getFundraiser().getId(),
                e.getReceiptNumber(),
                e.getRecipientFeedback(),
                e.getAttachmentUrl(),
                e.getCreatedAt(),
                e.getReportTitle(),
                e.getReportDescription(),
                e.getReportUrl()
        );
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
