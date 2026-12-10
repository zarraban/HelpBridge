package com.example.help_bridge.users.volunteer.service;

import com.example.help_bridge.common.audit.AuditAction;
import com.example.help_bridge.common.cache.CacheNames;
import com.example.help_bridge.users.auth.AccountEmailPolicy;
import com.example.help_bridge.users.auth.AccountType;
import com.example.help_bridge.users.volunteer.security.VolunteerAccessPolicy;
import com.example.help_bridge.fundraising.fundraiser.repository.FundraiserAssignmentRepository;
import com.example.help_bridge.fundraising.fundraiser.entity.AssignmentStatus;
import com.example.help_bridge.users.volunteer.exception.VolunteerHasActiveAssignmentsException;

import com.example.help_bridge.fundraising.fund.entity.Fund;
import com.example.help_bridge.fundraising.fund.exception.FundNotFoundException;
import com.example.help_bridge.fundraising.fund.repository.FundRepository;
import com.example.help_bridge.users.volunteer.command.RegisterVolunteerCommand;
import com.example.help_bridge.users.volunteer.command.UpdateVolunteerCommand;
import com.example.help_bridge.users.volunteer.dto.response.VolunteerResponse;
import com.example.help_bridge.users.volunteer.entity.Volunteer;
import com.example.help_bridge.users.volunteer.entity.VolunteerStatus;
import com.example.help_bridge.users.volunteer.event.VolunteerRegisteredEvent;
import com.example.help_bridge.users.volunteer.event.VolunteerRemovedEvent;
import com.example.help_bridge.users.volunteer.event.VolunteerUpdatedEmailEvent;
import com.example.help_bridge.users.volunteer.event.VolunteerUpdatedPhoneNumberEvent;
import com.example.help_bridge.users.volunteer.exception.DuplicateVolunteerException;
import com.example.help_bridge.users.volunteer.exception.VolunteerNotFoundException;
import com.example.help_bridge.users.volunteer.repository.VolunteerRepository;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Service
@Transactional
public class VolunteerServiceImpl implements VolunteerService {

    private static final String VOLUNTEER_NOT_FOUND_PREFIX = "Volunteer with ID '";
    private static final String VOLUNTEER_NOT_FOUND_SUFFIX = "' not found";

    private final VolunteerAccessPolicy access;
    private final FundraiserAssignmentRepository assignments;
    private final VolunteerRepository repository;
    private final ApplicationEventPublisher eventPublisher;
    private final FundRepository fundRepository;
    private final PasswordEncoder passwordEncoder;
    private final AccountEmailPolicy emailPolicy;

    public VolunteerServiceImpl(
            VolunteerRepository repository,
            ApplicationEventPublisher eventPublisher,
            FundRepository fundRepository,
            PasswordEncoder passwordEncoder,
            VolunteerAccessPolicy access,
            FundraiserAssignmentRepository assignments,
            AccountEmailPolicy emailPolicy) {
        this.emailPolicy = emailPolicy;
        this.access = access;
        this.assignments = assignments;
        this.repository = repository;
        this.eventPublisher = eventPublisher;
        this.fundRepository = fundRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional(readOnly = true)
    public List<VolunteerResponse> getFundVolunteers(Long fundId) {
        access.requireViewFund(fundId);
        return repository.findAllByFundWithFund(fundId, VolunteerStatus.ACTIVE).stream()
                .map(this::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public VolunteerResponse getFundVolunteer(Long fundId, Long volunteerId) {
        access.requireViewFund(fundId);
        return repository.findByFundIdAndIdAndStatus(fundId, volunteerId, VolunteerStatus.ACTIVE)
                .map(this::toResponse)
                .orElseThrow(() -> new VolunteerNotFoundException(VOLUNTEER_NOT_FOUND_PREFIX + volunteerId + VOLUNTEER_NOT_FOUND_SUFFIX));
    }

    @Override
    @AuditAction("VOLUNTEER_CREATED_OR_REACTIVATED")
    public VolunteerResponse registerVolunteer(RegisterVolunteerCommand command) {
        access.requireManageFund(command.fundId());
        String email = normalizeEmail(command.email());
        Optional<Volunteer> byEmail = repository.findByFundIdAndEmailIgnoreCase(command.fundId(), email);
        Optional<Volunteer> byPhone = repository.findByFundIdAndPhone(command.fundId(), command.phone());

        byEmail.filter(Volunteer::isActive).ifPresent(v -> {
            throw new DuplicateVolunteerException("Volunteer with email '" + email + "' already exists");
        });
        byPhone.filter(Volunteer::isActive).ifPresent(v -> {
            throw new DuplicateVolunteerException("Volunteer with phone number '" + command.phone() + "' already exists");
        });

        if (byEmail.isPresent() && byPhone.isPresent()
                && !byEmail.get().getId().equals(byPhone.get().getId())) {
            throw new DuplicateVolunteerException("Email (" + byEmail.get().getId() + ") and phone number (" + byPhone.get().getPhone() + ") belong to different volunteers");
        }

        Long restoredId = byEmail.or(() -> byPhone).map(Volunteer::getId).orElse(null);
        if (emailPolicy.isTakenByAnother(email, AccountType.VOLUNTEER, restoredId)) {
            throw new DuplicateVolunteerException("An account with email '" + email + "' already exists");
        }

        Volunteer volunteer = byEmail.or(() -> byPhone)
                .orElseGet(() -> {
                    Volunteer v = new Volunteer();
                    v.setFund(findFund(command.fundId()));
                    return v;
                });

        volunteer.setFirstName(command.firstName());
        volunteer.setLastName(command.lastName());
        volunteer.setEmail(email);
        volunteer.setPhone(command.phone());
        volunteer.setStatus(VolunteerStatus.ACTIVE);
        volunteer.setPasswordHash(passwordEncoder.encode(command.password()));

        Volunteer saved = repository.save(volunteer);
        eventPublisher.publishEvent(new VolunteerRegisteredEvent(
                saved.getFund().getId(),
                saved.getFirstName(),
                saved.getEmail()));
        return toResponse(saved);
    }

    @Override
    @AuditAction("VOLUNTEER_UPDATED")
    @CacheEvict(cacheNames = {CacheNames.FUND_REPORTS, CacheNames.VOLUNTEER_REPORTS}, allEntries = true)
    public VolunteerResponse updateVolunteer(UpdateVolunteerCommand command) {
        access.requireManageFund(command.fundId());
        Volunteer volunteer = repository.findByFundIdAndIdAndStatus(command.fundId(), command.id(), VolunteerStatus.ACTIVE)
                .orElseThrow(() -> new VolunteerNotFoundException(VOLUNTEER_NOT_FOUND_PREFIX + command.id() + VOLUNTEER_NOT_FOUND_SUFFIX));

        String email = normalizeEmail(command.email());
        repository.findByFundIdAndEmailIgnoreCase(command.fundId(), email)
                .filter(other -> !other.getId().equals(volunteer.getId()))
                .ifPresent(other -> {
                    throw new DuplicateVolunteerException("Volunteer with email '" + email + "' already exists");
                });
        if (emailPolicy.isTakenByAnother(email, AccountType.VOLUNTEER, volunteer.getId())) {
            throw new DuplicateVolunteerException("An account with email '" + email + "' already exists");
        }
        repository.findByFundIdAndPhone(command.fundId(), command.phone())
                .filter(other -> !other.getId().equals(volunteer.getId()))
                .ifPresent(other -> {
                    throw new DuplicateVolunteerException("Volunteer with phone number '" + command.phone() + "' already exists");
                });

        boolean emailChanged = !volunteer.getEmail().equals(email);
        boolean phoneChanged = !volunteer.getPhone().equals(command.phone());

        volunteer.setFirstName(command.firstName());
        volunteer.setLastName(command.lastName());
        volunteer.setEmail(email);
        volunteer.setPhone(command.phone());

        Volunteer saved = repository.save(volunteer);

        if (emailChanged) {
            eventPublisher.publishEvent(new VolunteerUpdatedEmailEvent(saved.getFirstName(), saved.getEmail()));
        }
        if (phoneChanged) {
            eventPublisher.publishEvent(new VolunteerUpdatedPhoneNumberEvent(saved.getFirstName(), saved.getPhone(), saved.getEmail()));
        }
        return toResponse(saved);
    }

    @Override
    @AuditAction("VOLUNTEER_DEACTIVATED")
    public void removeVolunteer(Long fundId, Long volunteerId) {
        access.requireManageFund(fundId);
        Volunteer volunteer = repository.findByFundIdAndIdAndStatus(fundId, volunteerId, VolunteerStatus.ACTIVE)
                .orElseThrow(() -> new VolunteerNotFoundException(VOLUNTEER_NOT_FOUND_PREFIX + volunteerId + VOLUNTEER_NOT_FOUND_SUFFIX));

        if (assignments.existsByVolunteerIdAndStatus(volunteerId, AssignmentStatus.ACTIVE)) {
            throw new VolunteerHasActiveAssignmentsException();
        }
        volunteer.setStatus(VolunteerStatus.INACTIVE);
        repository.save(volunteer);

        eventPublisher.publishEvent(new VolunteerRemovedEvent(volunteer.getFirstName(), volunteer.getEmail()));
    }

    @Override
    @Transactional(readOnly = true)
    public java.util.Map<Long, String> getVolunteerNames(Long fundId, java.util.Collection<Long> volunteerIds) {
        access.requireViewFund(fundId);
        java.util.Map<Long, String> names = new java.util.HashMap<>();
        if (volunteerIds == null || volunteerIds.isEmpty()) return names;
        repository.findAllByFundIdWithFund(fundId).stream()
                .filter(v -> volunteerIds.contains(v.getId()))
                .forEach(v -> names.put(v.getId(), v.getFirstName() + " " + v.getLastName()
                        + (v.isActive() ? "" : " (неактивний)")));
        return names;
    }

    private Fund findFund(Long fundId) {
        return fundRepository.findById(fundId)
                .orElseThrow(() -> new FundNotFoundException(fundId));
    }

    private static String normalizeEmail(String email) {
        return email.toLowerCase(Locale.ROOT);
    }

    private VolunteerResponse toResponse(Volunteer v) {
        return new VolunteerResponse(
                v.getId(),
                v.getFund().getId(),
                v.getFirstName(),
                v.getLastName(),
                v.getEmail(),
                v.getPhone()
        );
    }
}
