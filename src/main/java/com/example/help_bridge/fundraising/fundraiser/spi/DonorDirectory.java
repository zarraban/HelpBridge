package com.example.help_bridge.fundraising.fundraiser.spi;

/** Donors a fundraiser mailing would go to; implemented by the users module. */
public interface DonorDirectory {

    boolean hasDonors(Long fundraiserId);
}
