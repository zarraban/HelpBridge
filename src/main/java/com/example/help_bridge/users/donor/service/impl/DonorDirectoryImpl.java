package com.example.help_bridge.users.donor.service.impl;

import com.example.help_bridge.fundraising.fundraiser.spi.DonorDirectory;
import com.example.help_bridge.users.donor.service.DonorService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class DonorDirectoryImpl implements DonorDirectory {

    private final DonorService donors;

    @Override
    public boolean hasDonors(Long fundraiserId) {
        return !donors.getDonorsByFundraiserId(fundraiserId).isEmpty();
    }

    @Override
    public int countDonors(Long fundraiserId) {
        return donors.getDonorsByFundraiserId(fundraiserId).size();
    }
}
