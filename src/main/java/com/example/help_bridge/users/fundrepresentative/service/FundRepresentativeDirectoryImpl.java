package com.example.help_bridge.users.fundrepresentative.service;

import com.example.help_bridge.fundraising.fund.dto.response.FundRepresentativeSummary;
import com.example.help_bridge.fundraising.fund.spi.FundRepresentativeDirectory;
import com.example.help_bridge.users.fundrepresentative.entity.FundRepresentative;
import com.example.help_bridge.users.fundrepresentative.exception.FundRepresentativeNotFoundException;
import com.example.help_bridge.users.fundrepresentative.repository.FundRepresentativeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
class FundRepresentativeDirectoryImpl implements FundRepresentativeDirectory {

    private final FundRepresentativeRepository repository;

    @Override
    public Map<Long, List<FundRepresentativeSummary>> findByFundIds(Collection<Long> fundIds) {
        if (fundIds == null || fundIds.isEmpty()) {
            return Map.of();
        }
        return repository.findByFundIdIn(fundIds).stream()
                .sorted(Comparator.comparing(FundRepresentative::getId))
                .collect(Collectors.groupingBy(r -> r.getFund().getId(),
                        Collectors.mapping(r -> new FundRepresentativeSummary(
                                r.getId(), r.getFirstName(), r.getLastName(), r.getEmail(), r.getPhone()),
                                Collectors.toList())));
    }

    @Override
    public Optional<Long> findFundIdByEmail(String email) {
        return repository.findByEmailIgnoreCase(email).map(r -> r.getFund().getId());
    }

    @Override
    @Transactional
    public void removeFromFund(Long fundId, Long representativeId) {
        FundRepresentative representative = repository.findByIdWithFund(representativeId)
                .filter(r -> r.getFund().getId().equals(fundId))
                .orElseThrow(() -> new FundRepresentativeNotFoundException(representativeId));
        repository.delete(representative);
    }

    @Override
    @Transactional
    public void removeAllOfFund(Long fundId) {
        repository.findByFundIdWithFund(fundId).forEach(repository::delete);
    }
}
