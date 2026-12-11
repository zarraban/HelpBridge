package com.example.help_bridge.fundraising.fund.service.impl;

import com.example.help_bridge.common.audit.AuditAction;
import com.example.help_bridge.common.cache.CacheNames;
import com.example.help_bridge.fundraising.fund.dto.request.FundCreateRequest;
import com.example.help_bridge.fundraising.fund.dto.request.FundDescriptUpdateRequest;
import com.example.help_bridge.fundraising.fund.dto.request.FundStatusUpdateRequest;
import com.example.help_bridge.fundraising.fund.dto.response.FundResponse;
import com.example.help_bridge.fundraising.fund.entity.Fund;
import com.example.help_bridge.fundraising.fund.entity.FundStatus;
import com.example.help_bridge.fundraising.fund.event.FundReviewedEvent;
import com.example.help_bridge.fundraising.fund.event.FundStatusChangedEvent;
import com.example.help_bridge.fundraising.fund.exception.*;
import com.example.help_bridge.fundraising.request.repository.RequestRepository;
import com.example.help_bridge.fundraising.fund.repository.FundRepository;
import com.example.help_bridge.fundraising.fund.service.FundService;
import com.example.help_bridge.fundraising.fund.strategy.FundStatusTransitionHandler;
import com.example.help_bridge.fundraising.fund.dto.response.FundRepresentativeSummary;
import com.example.help_bridge.fundraising.fund.spi.FundRepresentativeDirectory;
import com.example.help_bridge.fundraising.fund.spi.FundReviewRegistry;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.example.help_bridge.fundraising.fund.dto.request.FundUpdateRequest;

import java.util.HashMap;
import java.util.List;


@Service
public class FundServiceImpl implements FundService {

    private final FundRepository fundRepository;
    private final List<FundStatusTransitionHandler> transitionHandlers;
    private final ApplicationEventPublisher eventPublisher;
    private final RequestRepository requestRepository;
    private final FundReviewRegistry reviews;
    private final FundRepresentativeDirectory representatives;

    public FundServiceImpl(FundRepository fundRepository,
                           List<FundStatusTransitionHandler> transitionHandlers,
                           ApplicationEventPublisher eventPublisher,
                           RequestRepository requestRepository,
                           FundReviewRegistry reviews,
                           FundRepresentativeDirectory representatives) {
        this.fundRepository = fundRepository;
        this.transitionHandlers = transitionHandlers;
        this.eventPublisher = eventPublisher;
        this.requestRepository = requestRepository;
        this.reviews = reviews;
        this.representatives = representatives;
    }

    @Override
    @Transactional(readOnly = true)
    public List<FundResponse> getAllFunds() {
        List<Fund> all = fundRepository.findAll();
        var byFund = representatives.findByFundIds(all.stream().map(Fund::getId).toList());
        return all.stream()
                .map(fund -> mapFundToDto(fund, byFund.getOrDefault(fund.getId(), List.of())))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public FundResponse getFundById(Long id) {
        return mapFundToDto(getFundOrThrow(id));
    }

    @Override
    @Transactional
    @AuditAction("FUND_CREATED")
    public FundResponse createFund(FundCreateRequest request) {
        if (fundRepository.existsByEdrpou(request.edrpou())) {
            throw new DuplicateFundException(request.edrpou());
        }
        Fund saved = fundRepository.save(mapRequestDtoToFund(request));
        return mapFundToDto(saved);
    }

    @Override
    @Transactional
    @AuditAction("FUND_STATUS_UPDATED")
    public FundResponse updateFundStatus(Long id, FundStatusUpdateRequest request) {
        Fund fund = getFundOrThrow(id);
        FundStatus currentStatus = fund.getStatus();
        FundStatus targetStatus = request.status();

        if (!currentStatus.canTransitionTo(targetStatus)) {
            throw new InvalidFundStatusTransitionException(currentStatus, targetStatus);
        }

        fund.setStatus(targetStatus);

        reviews.recordDecision(fund.getId(), request.adminId(), targetStatus, request.comment());

        transitionHandlers.stream()
                .filter(handler -> handler.supports(targetStatus))
                .forEach(handler -> handler.handle(fund));

        eventPublisher.publishEvent(new FundStatusChangedEvent(fund.getId(), currentStatus, targetStatus));
        eventPublisher.publishEvent(new FundReviewedEvent(fund.getId(), fund.getFundName(),
                java.util.stream.Stream.concat(java.util.stream.Stream.of(fund.getCorpEmail()),
                                currentRepresentatives(fund).stream().map(FundRepresentativeSummary::email))
                        .filter(java.util.Objects::nonNull).distinct().toList(),
                targetStatus, request.comment()));

        return mapFundToDto(fund);
    }

    @Override
    @Transactional
    @AuditAction("FUND_DESCRIPTION_UPDATED")
    public FundResponse updateFundDescription(Long id, FundDescriptUpdateRequest request) {
        Fund fund = getFundOrThrow(id);
        if (fund.getStatus() != FundStatus.APPROVED) {
            throw new FundDescriptionNotAllowedException(id);
        }
        fund.setDescription(request.description());
        return mapFundToDto(fund);
    }

    @Override
    @Transactional
    @AuditAction("FUND_UPDATED")
    @CacheEvict(cacheNames = CacheNames.FUND_REPORTS, allEntries = true)
    public FundResponse updateFund(Long id, FundUpdateRequest request) {
        Fund fund = getFundOrThrow(id);
        fund.setFundName(request.fundName());
        fund.setRegisteredAddress(request.registeredAddress());
        fund.setActualAddress(resolveActualAddress(request.actualAddress(), request.registeredAddress()));
        fund.setPhoneNumber(request.phoneNumber());
        fund.setCorpEmail(request.corpEmail());
        fund.setWebsite(request.website());
        fund.getSocialMediaUrls().clear();
        if (request.socialMediaUrls() != null) {
            fund.getSocialMediaUrls().putAll(request.socialMediaUrls());
        }
        return mapFundToDto(fund);
    }

    @Override
    @Transactional
    @AuditAction("FUND_RESUBMITTED")
    @CacheEvict(cacheNames = CacheNames.FUND_REPORTS, allEntries = true)
    public FundResponse resubmitFund(Long id, FundCreateRequest request) {
        Fund fund = getFundOrThrow(id);
        if (fund.getStatus() != FundStatus.REJECTED) {
            throw new InvalidFundStatusTransitionException(fund.getStatus(), FundStatus.PENDING_APPROVAL);
        }
        fundRepository.findByEdrpou(request.edrpou())
                .filter(other -> !other.getId().equals(id))
                .ifPresent(other -> { throw new DuplicateFundException(request.edrpou()); });
        fund.setFundName(request.fundName());
        fund.setEdrpou(request.edrpou());
        fund.setBankDetail(request.bankDetail());
        fund.setRegisteredAddress(request.registeredAddress());
        fund.setActualAddress(resolveActualAddress(request.actualAddress(), request.registeredAddress()));
        fund.setPhoneNumber(request.phoneNumber());
        fund.setCorpEmail(request.corpEmail());
        fund.setWebsite(request.website());
        fund.getSocialMediaUrls().clear();
        if (request.socialMediaUrls() != null) {
            fund.getSocialMediaUrls().putAll(request.socialMediaUrls());
        }
        fund.setStatus(FundStatus.PENDING_APPROVAL);
        return mapFundToDto(fund);
    }

    @Override
    @Transactional
    @AuditAction("FUND_DELETED")
    @CacheEvict(cacheNames = CacheNames.FUND_REPORTS, allEntries = true)
    public void deleteFundById(Long id) {
        Fund fund = getFundOrThrow(id);
        if (requestRepository.existsByFundId(id)) {
            throw new FundHasRequestsException(id);
        }
        reviews.removeAllOfFund(id);
        representatives.removeAllOfFund(id);
        fundRepository.delete(fund);
    }

    private Fund getFundOrThrow(Long id) {
        return fundRepository.findById(id)
                .orElseThrow(() -> new FundNotFoundException(id));
    }

    private List<FundRepresentativeSummary> currentRepresentatives(Fund fund) {
        return representatives.findByFundIds(List.of(fund.getId())).getOrDefault(fund.getId(), List.of());
    }

    private FundResponse mapFundToDto(Fund fund) {
        return mapFundToDto(fund, currentRepresentatives(fund));
    }

    private FundResponse mapFundToDto(Fund fund, List<FundRepresentativeSummary> fundRepresentatives) {
        return new FundResponse(
                fund.getId(),
                fund.getFundName(),
                fund.getEdrpou(),
                fund.getPhoneNumber(),
                fund.getBankDetail(),
                fund.getRegisteredAddress(),
                fund.getActualAddress(),
                fund.getCorpEmail(),
                fund.getWebsite(),
                fund.getSocialMediaUrls() == null ? new HashMap<>() : new HashMap<>(fund.getSocialMediaUrls()),
                fund.getDescription(),
                fund.getStatus(),
                fundRepresentatives
        );
    }


    private Fund mapRequestDtoToFund(FundCreateRequest request) {
        return new Fund(
                request.fundName(),
                request.edrpou(),
                request.bankDetail(),
                request.registeredAddress(),
                resolveActualAddress(request.actualAddress(), request.registeredAddress()),
                request.phoneNumber(),
                request.corpEmail(),
                request.website(),
                request.socialMediaUrls()
        );
    }

    @Override
    @Transactional
    @AuditAction("FUND_REPRESENTATIVE_REMOVED")
    public void removeRepresentative(Long fundId, Long representativeId) {
        if (!fundRepository.existsById(fundId)) {
            throw new FundNotFoundException(fundId);
        }
        representatives.removeFromFund(fundId, representativeId);
    }

    private String resolveActualAddress(String actualAddress, String registeredAddress) {
        return actualAddress == null || actualAddress.isBlank() ? registeredAddress : actualAddress;
    }
}
