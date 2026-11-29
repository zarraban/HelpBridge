package com.example.help_bridge.fundraising.fundraiser.event;

/** A volunteer was assigned to a fundraiser (also when the assignment is a re-assignment after a return). */
public record VolunteerAssignedEvent(Long assignmentId, Long fundraiserId, Long volunteerId) {}
