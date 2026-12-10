package com.example.help_bridge.fundraising.fundraiser.spi;

public interface DonorDirectory {

    boolean hasDonors(Long fundraiserId);

    int countDonors(Long fundraiserId);
}
