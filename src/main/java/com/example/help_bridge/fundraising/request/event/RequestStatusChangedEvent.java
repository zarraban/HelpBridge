package com.example.help_bridge.fundraising.request.event;

import com.example.help_bridge.fundraising.request.entity.Request;
import com.example.help_bridge.fundraising.request.entity.RequestStatus;

public record RequestStatusChangedEvent(Long requestId, String requesterEmail, String requesterName,
                                        RequestStatus status, String comment) {

    public static RequestStatusChangedEvent of(Request request, String comment) {
        var requester = request.getRequester();
        return new RequestStatusChangedEvent(request.getId(), requester.getEmail(),
                requester.getFirstName() + " " + requester.getLastName(), request.getStatus(), comment);
    }
}
