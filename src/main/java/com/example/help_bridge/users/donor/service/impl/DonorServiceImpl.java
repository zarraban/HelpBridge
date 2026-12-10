package com.example.help_bridge.users.donor.service.impl;

import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.PageRequest;
import java.util.Locale;
import com.example.help_bridge.users.donor.exception.DuplicateDonorException;
import com.example.help_bridge.common.audit.AuditAction;
import com.example.help_bridge.fundraising.fundraiser.entity.Fundraiser;
import com.example.help_bridge.fundraising.fundraiser.exception.FundraiserNotFoundException;
import com.example.help_bridge.users.donor.dto.request.DonorRequest;
import com.example.help_bridge.users.donor.dto.response.DonorResponse;
import com.example.help_bridge.users.donor.entity.Donor;
import com.example.help_bridge.users.donor.repository.DonorRepository;
import com.example.help_bridge.users.donor.service.DonorService;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;
import com.example.help_bridge.users.donor.exception.DonorNotFoundException;

@Service
@Transactional
@RequiredArgsConstructor
public class DonorServiceImpl implements DonorService {

    private static final String DONOR_NOT_FOUND_MESSAGE = "Donor with the specified ID was not found";

    private static final int MAX_PAGE_SIZE = 100;

    private final DonorRepository donorRepository;
    private final EntityManager entityManager;

    @Override
    @AuditAction("DONOR_CREATED")
    public DonorResponse addNewDonor(DonorRequest request) {
        if (donorRepository.existsByFundraiserIdAndEmailIgnoreCase(request.fundraiserId(), normalizeEmail(request.email()))) {
            throw new DuplicateDonorException();
        }
        Donor saved = donorRepository.save(mapToEntity(request));
        return mapToResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public DonorResponse getDonorById(Long donorId) {
        Donor donor = donorRepository.findById(donorId)
                .orElseThrow(() -> new DonorNotFoundException(DONOR_NOT_FOUND_MESSAGE));
        return mapToResponse(donor);
    }

    @Override
    @Transactional(readOnly = true)
    public List<DonorResponse> getAllDonors(String sort, Long page, Long size) {
        if (page < 1 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "page must be positive and size between 1 and 100");
        }
        Sort.Direction direction = Sort.Direction.fromOptionalString(sort)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "sort must be asc or desc"));
        var pageable = PageRequest.of(Math.toIntExact(page - 1), size.intValue(), Sort.by(direction, "createdAt", "id"));
        return donorRepository.findAll(pageable).map(this::mapToResponse).getContent();
    }

    @Override
    @Transactional(readOnly = true)
    public Page<DonorResponse> getDonorPage(Pageable pageable) {
        return donorRepository.findAll(pageable).map(this::mapToResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public List<DonorResponse> getDonorsByFundraiserId(Long fundraiserId) {
        return donorRepository.findAllByFundraiserIdWithFundraiser(fundraiserId).stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    @Override
    @AuditAction("DONOR_UPDATED")
    public DonorResponse updateDonorFields(Long donorId, DonorRequest request) {
        Donor donor = donorRepository.findById(donorId)
                .orElseThrow(() -> new DonorNotFoundException(DONOR_NOT_FOUND_MESSAGE));
        if (donorRepository.existsByFundraiserIdAndEmailIgnoreCaseAndIdNot(
                request.fundraiserId(), normalizeEmail(request.email()), donorId)) {
            throw new DuplicateDonorException();
        }
        donor.setFundraiser(findFundraiser(request.fundraiserId()));
        donor.setFirstName(request.firstName());
        donor.setLastName(request.lastName());
        donor.setEmail(normalizeEmail(request.email()));
        donor.setPhone(request.phone());
        return mapToResponse(donorRepository.save(donor));
    }

    @Override
    @AuditAction("DONOR_DELETED")
    public DonorResponse deleteDonorById(Long donorId) {
        Donor donor = donorRepository.findById(donorId)
                .orElseThrow(() -> new DonorNotFoundException(DONOR_NOT_FOUND_MESSAGE));
        donorRepository.deleteById(donorId);
        return mapToResponse(donor);
    }

    private static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private Fundraiser findFundraiser(Long fundraiserId) {
        Fundraiser fundraiser = entityManager.find(Fundraiser.class, fundraiserId);
        if (fundraiser == null) {
            throw new FundraiserNotFoundException("Fundraiser with ID '" + fundraiserId + "' not found");
        }
        return fundraiser;
    }

    private DonorResponse mapToResponse(Donor donor) {
        return new DonorResponse(
                donor.getId(),
                donor.getFundraiser().getId(),
                donor.getFirstName(),
                donor.getLastName(),
                donor.getEmail(),
                donor.getPhone(),
                donor.getCreatedAt()
        );
    }

    private Donor mapToEntity(DonorRequest donorRequest){
        Donor donor = new Donor();
        donor.setFirstName(donorRequest.firstName());
        donor.setLastName(donorRequest.lastName());
        donor.setEmail(normalizeEmail(donorRequest.email()));
        donor.setPhone(donorRequest.phone());
        donor.setFundraiser(findFundraiser(donorRequest.fundraiserId()));
        donor.setCreatedAt(LocalDateTime.now());
        return donor;
    }
}
