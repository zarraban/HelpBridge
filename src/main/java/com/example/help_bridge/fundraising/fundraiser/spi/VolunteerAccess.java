package com.example.help_bridge.fundraising.fundraiser.spi;

public interface VolunteerAccess {

    boolean isVolunteer();

    Long currentVolunteerId();

    void requireActiveInFund(Long volunteerId, Long fundId);

    void requireReadVolunteer(Long volunteerId);
}
