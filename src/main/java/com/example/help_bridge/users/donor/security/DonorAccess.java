package com.example.help_bridge.users.donor.security;

import com.example.help_bridge.fundraising.fundraiser.repository.FundraiserRepository;
import com.example.help_bridge.fundraising.fundraiser.security.FundraiserAccessPolicy;
import com.example.help_bridge.users.donor.repository.DonorRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

@Component("donorAccess")
@RequiredArgsConstructor
public class DonorAccess {

    private final FundraiserRepository fundraisers;
    private final FundraiserAccessPolicy access;
    private final DonorRepository donors;

    public boolean canWork(Long fundraiserId) {
        if (fundraiserId == null) return false;
        return fundraisers.findById(fundraiserId).map(fundraiser -> {
            try {
                access.requireDonorWork(fundraiser);
                return true;
            } catch (AccessDeniedException e) {
                return false;
            }
        }).orElse(false);
    }

    public boolean canWorkWithDonor(Long donorId) {
        return donorId != null && donors.findById(donorId)
                .map(donor -> canWork(donor.getFundraiser().getId())).orElse(false);
    }
}
