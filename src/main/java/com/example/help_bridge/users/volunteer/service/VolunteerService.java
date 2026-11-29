package com.example.help_bridge.users.volunteer.service;

import com.example.help_bridge.users.volunteer.command.RegisterVolunteerCommand;
import com.example.help_bridge.users.volunteer.command.UpdateVolunteerCommand;
import com.example.help_bridge.users.volunteer.dto.request.VolunteerRequest;
import com.example.help_bridge.users.volunteer.dto.response.VolunteerResponse;

import java.util.List;

public interface VolunteerService {

    List<VolunteerResponse> getFundVolunteers(Long fundId);
    VolunteerResponse getFundVolunteer(Long fundId, Long volunteerId);
    VolunteerResponse registerVolunteer(RegisterVolunteerCommand command);
    VolunteerResponse updateVolunteer(UpdateVolunteerCommand command);
    void removeVolunteer(Long fundId, Long volunteerId);

    /**
     * Display names of the given volunteers of a fund, removed ones included (marked as inactive), so the history
     * of who worked on a fundraiser keeps showing real names.
     */
    java.util.Map<Long, String> getVolunteerNames(Long fundId, java.util.Collection<Long> volunteerIds);
}
