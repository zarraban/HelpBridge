package com.example.help_bridge.fundraising.fundraiser.spi;

/** Who the current volunteer is and which volunteers may be used; implemented by the users module. */
public interface VolunteerAccess {

    boolean isVolunteer();

    Long currentVolunteerId();

    void requireActiveInFund(Long volunteerId, Long fundId);

    void requireReadVolunteer(Long volunteerId);
}
