package com.example.help_bridge.notification.listener;

import com.example.help_bridge.fundraising.fund.entity.FundStatus;
import com.example.help_bridge.fundraising.fund.event.FundReviewedEvent;
import com.example.help_bridge.fundraising.request.entity.RequestStatus;
import com.example.help_bridge.fundraising.request.event.RequestStatusChangedEvent;
import com.example.help_bridge.notification.service.NotificationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class StatusNotificationListenerTest {

    @Mock
    private NotificationService notifications;
    @Mock
    private com.example.help_bridge.users.volunteer.repository.VolunteerRepository volunteers;

    private StatusNotificationListener listener;

    @org.junit.jupiter.api.BeforeEach
    void setUp() {
        listener = new StatusNotificationListener(notifications, volunteers, "https://helpbridge.example.org/");
    }

    @Test
    void assignedVolunteerGetsALinkToTheirAssignments() {
        var volunteer = new com.example.help_bridge.users.volunteer.entity.Volunteer();
        volunteer.setFirstName("Вера");
        volunteer.setEmail("vera@fund.org");
        org.mockito.Mockito.when(volunteers.findById(5L)).thenReturn(java.util.Optional.of(volunteer));

        listener.onVolunteerAssigned(new com.example.help_bridge.fundraising.fundraiser.event.VolunteerAssignedEvent(1L, 9L, 5L));

        var text = ArgumentCaptor.forClass(String.class);
        verify(notifications).scheduleEmails(org.mockito.ArgumentMatchers.eq(List.of("vera@fund.org")),
                org.mockito.ArgumentMatchers.eq("Вам призначено збір №9"), text.capture());
        assertThat(text.getValue()).contains("Вера").contains("https://helpbridge.example.org/my/assignments");
    }

    @Test
    void rejectedFund_isToldWhyWithAdminsComment() {
        listener.onFundReviewed(new FundReviewedEvent(1L, "Фонд", List.of("a@fund.org", "b@fund.org"),
                FundStatus.REJECTED, "ЄДРПОУ не збігається з витягом"));

        var text = ArgumentCaptor.forClass(String.class);
        verify(notifications).scheduleEmails(org.mockito.ArgumentMatchers.eq(List.of("a@fund.org", "b@fund.org")),
                org.mockito.ArgumentMatchers.eq("Заявку на реєстрацію фонду відхилено"), text.capture());
        assertThat(text.getValue()).contains("відхилив").contains("ЄДРПОУ не збігається з витягом");
    }

    @Test
    void approvedFund_isToldItCanUseThePool() {
        listener.onFundReviewed(new FundReviewedEvent(1L, "Фонд", List.of("a@fund.org"), FundStatus.APPROVED, null));

        var text = ArgumentCaptor.forClass(String.class);
        verify(notifications).scheduleEmails(org.mockito.ArgumentMatchers.eq(List.of("a@fund.org")),
                org.mockito.ArgumentMatchers.eq("Фонд схвалено у HelpBridge"), text.capture());
        assertThat(text.getValue()).contains("схвалив").doesNotContain("Пояснення");
    }

    @Test
    void applicantIsToldAboutApprovalRejectionBookingAndClosing() {
        for (RequestStatus status : List.of(RequestStatus.NEW, RequestStatus.REJECTED,
                RequestStatus.IN_PROGRESS, RequestStatus.CLOSED)) {
            listener.onRequestStatusChanged(new RequestStatusChangedEvent(5L, "ivan@test.org", "Ivan P", status, null));
        }
        verify(notifications, org.mockito.Mockito.times(4)).scheduleEmails(
                org.mockito.ArgumentMatchers.eq(List.of("ivan@test.org")), anyString(), anyString());
    }

    @Test
    void pendingStatusSendsNothing() {
        listener.onRequestStatusChanged(new RequestStatusChangedEvent(5L, "ivan@test.org", "Ivan P",
                RequestStatus.PENDING_VERIFICATION, null));
        verifyNoInteractions(notifications);
    }
}
