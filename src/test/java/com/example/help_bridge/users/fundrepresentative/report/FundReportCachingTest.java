package com.example.help_bridge.users.fundrepresentative.report;

import com.example.help_bridge.common.cache.CacheNames;
import com.example.help_bridge.fundraising.fund.dto.request.FundUpdateRequest;
import com.example.help_bridge.fundraising.fund.entity.Fund;
import com.example.help_bridge.fundraising.fund.entity.FundStatus;
import com.example.help_bridge.fundraising.fund.repository.FundRepository;
import com.example.help_bridge.fundraising.fund.service.FundService;
import com.example.help_bridge.fundraising.fundraiser.event.FundraiserClosedEvent;
import com.example.help_bridge.fundraising.fundraiser.repository.FundraiserAssignmentRepository;
import com.example.help_bridge.fundraising.fundraiser.repository.FundraiserRepository;
import com.example.help_bridge.support.AsyncWorkSettledExtension;
import com.example.help_bridge.users.fundrepresentative.entity.FundRepresentative;
import com.example.help_bridge.users.fundrepresentative.repository.FundRepresentativeRepository;
import com.example.help_bridge.users.profile.ProfileService;
import com.example.help_bridge.users.volunteer.command.RegisterVolunteerCommand;
import com.example.help_bridge.users.volunteer.command.UpdateVolunteerCommand;
import com.example.help_bridge.users.volunteer.dto.request.VolunteerStatisticsRequest;
import com.example.help_bridge.users.volunteer.entity.Volunteer;
import com.example.help_bridge.users.volunteer.entity.VolunteerStatus;
import com.example.help_bridge.users.volunteer.repository.VolunteerRepository;
import com.example.help_bridge.users.volunteer.service.VolunteerService;
import io.micrometer.core.instrument.FunctionCounter;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "security.jwt.secret=test-secret-test-secret-test-secret-0123456789")
@AutoConfigureMockMvc
@ExtendWith(AsyncWorkSettledExtension.class)
class FundReportCachingTest {

    private static final VolunteerStatisticsRequest PERIOD =
            new VolunteerStatisticsRequest(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30));

    @Autowired
    private FundReportService reportService;
    @Autowired
    private FundService fundService;
    @Autowired
    private VolunteerService volunteerService;
    @Autowired
    private ProfileService profileService;
    @Autowired
    private FundRepository fundRepository;
    @Autowired
    private FundRepresentativeRepository representativeRepository;
    @Autowired
    private CacheManager cacheManager;
    @Autowired
    private ApplicationEventPublisher eventPublisher;
    @Autowired
    private MeterRegistry meterRegistry;
    @Autowired
    private MockMvc mockMvc;

    @MockitoSpyBean
    private FundraiserRepository fundraiserRepository;
    @MockitoSpyBean
    private FundraiserAssignmentRepository assignmentRepository;
    @MockitoSpyBean
    private VolunteerRepository volunteerRepository;

    private Fund ownFund;
    private Fund otherFund;
    private FundRepresentative ownRep;
    private FundRepresentative otherRep;
    private Volunteer volunteer;

    @BeforeEach
    void setUp() {
        clearAllCaches();
        ownFund = createApprovedFund("Фонд Єдності", randomEdrpou());
        otherFund = createApprovedFund("Інший Фонд", randomEdrpou());

        ownRep = createRepresentative(ownFund, "rep-" + UUID.randomUUID() + "@cache.test");
        otherRep = createRepresentative(otherFund, "other-" + UUID.randomUUID() + "@cache.test");
        volunteer = createVolunteer(ownFund, "Оксана", "Мельник", "vol-" + UUID.randomUUID() + "@cache.test", "+380671234501");

        Mockito.clearInvocations(fundraiserRepository, assignmentRepository, volunteerRepository);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        clearAllCaches();
        volunteerRepository.deleteAll();
        representativeRepository.deleteAll();
        fundRepository.deleteAll();
    }

    @Test
    void repeatedFundAndVolunteerReportReadsAreServedFromCacheWithoutExtraQueries() {
        authenticateAsRepresentative(ownRep.getEmail());

        FundReportResponse first = reportService.getReport(ownFund.getId(), PERIOD);
        FundReportResponse second = reportService.getReport(ownFund.getId(), PERIOD);

        assertThat(second).isEqualTo(first);
        verify(fundraiserRepository, times(1)).countClosedByFundBetween(eq(ownFund.getId()), any(), any());
        verify(assignmentRepository, times(1)).countClosedPerVolunteerByFundBetween(eq(ownFund.getId()), any(), any());

        VolunteerReportResponse vFirst = reportService.getVolunteerReport(ownFund.getId(), volunteer.getId(), PERIOD);
        VolunteerReportResponse vSecond = reportService.getVolunteerReport(ownFund.getId(), volunteer.getId(), PERIOD);

        assertThat(vSecond).isEqualTo(vFirst);
        verify(assignmentRepository, times(1))
                .findClosedByVolunteerForFundBetween(eq(volunteer.getId()), eq(ownFund.getId()), any(), any());
    }

    @Test
    void unauthorizedUserIsRejectedEvenWhenReportIsAlreadyCached() {
        authenticateAsRepresentative(ownRep.getEmail());
        reportService.getReport(ownFund.getId(), PERIOD);
        reportService.getVolunteerReport(ownFund.getId(), volunteer.getId(), PERIOD);

        authenticateAsRepresentative(otherRep.getEmail());

        assertThatThrownBy(() -> reportService.getReport(ownFund.getId(), PERIOD))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> reportService.getVolunteerReport(ownFund.getId(), volunteer.getId(), PERIOD))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void fundraiserClosedEventEvictsBothReportCaches() {
        authenticateAsRepresentative(ownRep.getEmail());
        reportService.getReport(ownFund.getId(), PERIOD);
        reportService.getVolunteerReport(ownFund.getId(), volunteer.getId(), PERIOD);

        eventPublisher.publishEvent(new FundraiserClosedEvent(999L, 888L));

        reportService.getReport(ownFund.getId(), PERIOD);
        reportService.getVolunteerReport(ownFund.getId(), volunteer.getId(), PERIOD);

        verify(fundraiserRepository, times(2)).countClosedByFundBetween(eq(ownFund.getId()), any(), any());
        verify(assignmentRepository, times(2))
                .findClosedByVolunteerForFundBetween(eq(volunteer.getId()), eq(ownFund.getId()), any(), any());
    }

    @Test
    void volunteerLifecycleAndFundUpdateEvictCachedReports() {
        authenticateAsRepresentative(ownRep.getEmail());
        FundReportResponse initial = reportService.getReport(ownFund.getId(), PERIOD);
        assertThat(initial.ranking()).extracting(FundReportResponse.VolunteerRank::name)
                .containsExactly("Оксана Мельник");

        volunteerService.updateVolunteer(new UpdateVolunteerCommand(
                volunteer.getId(), ownFund.getId(), "Оксана", "Шевченко", volunteer.getEmail(), volunteer.getPhone()));

        FundReportResponse afterRename = reportService.getReport(ownFund.getId(), PERIOD);
        assertThat(afterRename.ranking()).extracting(FundReportResponse.VolunteerRank::name)
                .containsExactly("Оксана Шевченко");

        var registered = volunteerService.registerVolunteer(new RegisterVolunteerCommand(
                ownFund.getId(), "Тарас", "Козак", "taras-" + UUID.randomUUID() + "@cache.test", "+380671234599", "Secret123!"));

        FundReportResponse afterRegister = reportService.getReport(ownFund.getId(), PERIOD);
        assertThat(afterRegister.ranking()).hasSize(2);

        volunteerService.removeVolunteer(ownFund.getId(), registered.id());
        FundReportResponse afterRemove = reportService.getReport(ownFund.getId(), PERIOD);
        assertThat(afterRemove.ranking()).hasSize(1);

        fundService.updateFund(ownFund.getId(), new FundUpdateRequest(
                "Оновлений Фонд Єдності", "Київ", "Київ", "+380501112233", "corp@cache.test", "https://fund.test", Map.of()));
        FundReportResponse afterFundRename = reportService.getReport(ownFund.getId(), PERIOD);
        assertThat(afterFundRename.fundName()).isEqualTo("Оновлений Фонд Єдності");

        authenticateAsVolunteer(volunteer.getEmail());
        profileService.updateDetails("Оксана", "Бойко", volunteer.getPhone());

        authenticateAsRepresentative(ownRep.getEmail());
        FundReportResponse afterProfileRename = reportService.getReport(ownFund.getId(), PERIOD);
        assertThat(afterProfileRename.ranking()).extracting(FundReportResponse.VolunteerRank::name)
                .containsExactly("Оксана Бойко");
    }

    @Test
    @WithMockUser(roles = "SYSTEM_ADMIN")
    void cacheStatsAreExposedViaActuatorMetricsForSystemAdmin() throws Exception {
        double missesBefore = cacheGetsCount(CacheNames.FUND_REPORTS, "miss");
        double hitsBefore = cacheGetsCount(CacheNames.FUND_REPORTS, "hit");

        reportService.getReport(ownFund.getId(), PERIOD);
        reportService.getReport(ownFund.getId(), PERIOD);

        mockMvc.perform(get("/actuator/metrics/cache.gets")
                        .param("tag", "cache:" + CacheNames.FUND_REPORTS)
                        .param("tag", "result:miss"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("cache.gets"))
                .andExpect(jsonPath("$.measurements[0].value").value(missesBefore + 1.0));

        mockMvc.perform(get("/actuator/metrics/cache.gets")
                        .param("tag", "cache:" + CacheNames.FUND_REPORTS)
                        .param("tag", "result:hit"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("cache.gets"))
                .andExpect(jsonPath("$.measurements[0].value").value(hitsBefore + 1.0));
    }

    private double cacheGetsCount(String cacheName, String result) {
        FunctionCounter counter = meterRegistry.find("cache.gets")
                .tag("cache", cacheName)
                .tag("result", result)
                .functionCounter();
        return counter == null ? 0.0 : counter.count();
    }

    private Fund createApprovedFund(String name, String edrpou) {
        Fund fund = new Fund(name, edrpou, "UA213223130000026007233566001", "Київ", "Київ",
                "+380501112233", "corp@cache.test", "https://fund.test", Map.of());
        fund.setStatus(FundStatus.APPROVED);
        return fundRepository.saveAndFlush(fund);
    }

    private FundRepresentative createRepresentative(Fund fund, String email) {
        FundRepresentative rep = new FundRepresentative("Тест", "Представник", email, "+380501112244", "hash", fund);
        return representativeRepository.saveAndFlush(rep);
    }

    private Volunteer createVolunteer(Fund fund, String firstName, String lastName, String email, String phone) {
        Volunteer v = new Volunteer();
        v.setFund(fund);
        v.setFirstName(firstName);
        v.setLastName(lastName);
        v.setEmail(email);
        v.setPhone(phone);
        v.setStatus(VolunteerStatus.ACTIVE);
        v.setPasswordHash("hash");
        return volunteerRepository.save(v);
    }

    private static void authenticateAsRepresentative(String email) {
        var auth = UsernamePasswordAuthenticationToken.authenticated(
                "FUND_REPRESENTATIVE:" + email,
                null,
                List.of(new SimpleGrantedAuthority("ROLE_FUND_REPRESENTATIVE")));
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    private static void authenticateAsVolunteer(String email) {
        var auth = UsernamePasswordAuthenticationToken.authenticated(
                "VOLUNTEER:" + email,
                null,
                List.of(new SimpleGrantedAuthority("ROLE_VOLUNTEER")));
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    private void clearAllCaches() {
        for (String name : cacheManager.getCacheNames()) {
            Cache cache = cacheManager.getCache(name);
            if (cache != null) {
                cache.clear();
            }
        }
    }

    private static String randomEdrpou() {
        int num = Math.abs(UUID.randomUUID().hashCode() % 90_000_000) + 10_000_000;
        return Integer.toString(num);
    }
}
