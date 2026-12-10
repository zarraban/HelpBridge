package com.example.help_bridge.users.fundrepresentative.report;

import com.example.help_bridge.fundraising.fund.entity.Fund;
import com.example.help_bridge.fundraising.fund.exception.FundNotFoundException;
import com.example.help_bridge.fundraising.fund.repository.FundRepository;
import com.example.help_bridge.fundraising.fundraiser.entity.Fundraiser;
import com.example.help_bridge.fundraising.fundraiser.entity.FundraiserStatus;
import com.example.help_bridge.fundraising.fundraiser.repository.FundraiserAssignmentRepository;
import com.example.help_bridge.fundraising.fundraiser.repository.FundraiserRepository;
import com.example.help_bridge.fundraising.request.entity.AssistanceType;
import com.example.help_bridge.fundraising.request.entity.Request;
import com.example.help_bridge.fundraising.request.repository.RequestRepository;
import com.example.help_bridge.fundraising.user.entity.User;
import com.example.help_bridge.users.volunteer.dto.request.VolunteerStatisticsRequest;
import com.example.help_bridge.users.volunteer.entity.Volunteer;
import com.example.help_bridge.users.volunteer.entity.VolunteerStatus;
import com.example.help_bridge.users.volunteer.exception.VolunteerNotFoundException;
import com.example.help_bridge.users.volunteer.repository.VolunteerRepository;
import com.example.help_bridge.users.volunteer.security.VolunteerAccessPolicy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FundReportServiceImplTest {

    private static final VolunteerStatisticsRequest PERIOD =
            new VolunteerStatisticsRequest(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30));

    @Mock
    private FundRepository funds;
    @Mock
    private FundraiserRepository fundraisers;
    @Mock
    private FundraiserAssignmentRepository assignments;
    @Mock
    private VolunteerRepository volunteers;
    @Mock
    private RequestRepository requests;
    @Mock
    private VolunteerAccessPolicy access;

    private FundReportCalculator calculator;
    private FundReportServiceImpl service;

    @BeforeEach
    void setUp() {
        calculator = new FundReportCalculator(funds, fundraisers, assignments, volunteers, requests);
        service = new FundReportServiceImpl(access, calculator);
    }

    @Test
    void getReportChecksAccessBeforeCalculatingAndBuildsRankingWithTies() {
        Fund fund = new Fund("Фонд Надії", "12345678", "UA00", "Київ", "Київ",
                "+380501112233", "fund@test.org", "https://fund.test.org", Map.of());
        fund.setId(10L);

        Volunteer v1 = new Volunteer(1L, fund, "Іван", "Бондар", "v1@test.org", "+380671112201", VolunteerStatus.ACTIVE, "h", false);
        Volunteer v2 = new Volunteer(2L, fund, "Анна", "Авраменко", "v2@test.org", "+380671112202", VolunteerStatus.ACTIVE, "h", false);
        Volunteer v3InactiveWithHistory = new Volunteer(3L, fund, "Петро", "Коваль", "v3@test.org", "+380671112203", VolunteerStatus.INACTIVE, "h", false);
        Volunteer v4InactiveIdle = new Volunteer(4L, fund, "Олег", "Сидоренко", "v4@test.org", "+380671112204", VolunteerStatus.INACTIVE, "h", false);

        when(funds.findById(10L)).thenReturn(Optional.of(fund));
        when(fundraisers.countClosedByFundBetween(eq(10L), any(), any())).thenReturn(5L);
        when(assignments.countClosedPerVolunteerByFundBetween(eq(10L), any(), any()))
                .thenReturn(List.of(new Object[]{1L, 2L}, new Object[]{2L, 2L}, new Object[]{3L, 1L}));
        when(volunteers.findAllByFundIdWithFund(10L)).thenReturn(List.of(v1, v2, v3InactiveWithHistory, v4InactiveIdle));

        FundReportResponse response = service.getReport(10L, PERIOD);

        verify(access).requireViewFund(10L);
        assertThat(response.fundId()).isEqualTo(10L);
        assertThat(response.fundName()).isEqualTo("Фонд Надії");
        assertThat(response.closedFundraisersCount()).isEqualTo(5L);
        assertThat(response.ranking()).containsExactly(
                new FundReportResponse.VolunteerRank(1, 2L, "Анна Авраменко", 2L, true),
                new FundReportResponse.VolunteerRank(1, 1L, "Іван Бондар", 2L, true),
                new FundReportResponse.VolunteerRank(3, 3L, "Петро Коваль", 1L, false)
        );
    }

    @Test
    void getReportRejectsUnauthorizedCallerWithoutQueryingRepositories() {
        doThrow(new AccessDeniedException("Forbidden")).when(access).requireViewFund(99L);

        assertThatThrownBy(() -> service.getReport(99L, PERIOD))
                .isInstanceOf(AccessDeniedException.class);

        verifyNoInteractions(funds, fundraisers, assignments, volunteers, requests);
    }

    @Test
    void getReportThrowsNotFoundWhenFundMissing() {
        when(funds.findById(77L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getReport(77L, PERIOD))
                .isInstanceOf(FundNotFoundException.class);
    }

    @Test
    void getVolunteerReportMapsClosedFundraisersWithRequestDetails() {
        Fund fund = new Fund("Фонд Надії", "12345678", "UA00", "Київ", "Київ",
                "+380501112233", "fund@test.org", "https://fund.test.org", Map.of());
        fund.setId(10L);
        Volunteer volunteer = new Volunteer(5L, fund, "Марія", "Лисенко", "m@test.org", "+380671112205", VolunteerStatus.ACTIVE, "h", false);

        LocalDateTime closedAt = LocalDateTime.of(2026, 11, 15, 14, 30);
        Fundraiser closed = new Fundraiser();
        closed.setId(100L);
        closed.setRequestId(200L);
        closed.setStatus(FundraiserStatus.CLOSED);
        closed.setClosedAt(closedAt);

        Request request = new Request(
                new User("Олег", "Заявник", "u@test.org", "hash"),
                new AssistanceType("MEDICAL", "Медична допомога", 30),
                new BigDecimal("15000.00"),
                LocalDate.of(2026, 12, 31),
                "Ситуація",
                "Потреба",
                "Міська лікарня №1",
                "APP-200",
                true);
        ReflectionTestUtils.setField(request, "id", 200L);

        when(volunteers.findAllByFundIdWithFund(10L)).thenReturn(List.of(volunteer));
        when(assignments.findClosedByVolunteerForFundBetween(eq(5L), eq(10L), any(), any()))
                .thenReturn(List.of(closed));
        when(requests.findAllById(List.of(200L))).thenReturn(List.of(request));

        VolunteerReportResponse report = service.getVolunteerReport(10L, 5L, PERIOD);

        verify(access).requireViewFund(10L);
        assertThat(report.volunteerId()).isEqualTo(5L);
        assertThat(report.name()).isEqualTo("Марія Лисенко");
        assertThat(report.closedFundraisersCount()).isEqualTo(1L);
        assertThat(report.closed()).containsExactly(
                new VolunteerReportResponse.ClosedFundraiser(100L, 200L, "Міська лікарня №1", new BigDecimal("15000.00"), closedAt)
        );
    }

    @Test
    void getVolunteerReportThrowsNotFoundWhenVolunteerNotInFund() {
        when(volunteers.findAllByFundIdWithFund(10L)).thenReturn(List.of());

        assertThatThrownBy(() -> service.getVolunteerReport(10L, 404L, PERIOD))
                .isInstanceOf(VolunteerNotFoundException.class);
        verify(assignments, never()).findClosedByVolunteerForFundBetween(any(), any(), any(), any());
    }
}
