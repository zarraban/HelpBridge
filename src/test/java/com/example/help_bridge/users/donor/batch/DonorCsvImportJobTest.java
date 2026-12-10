package com.example.help_bridge.users.donor.batch;

import com.jayway.jsonpath.JsonPath;
import com.example.help_bridge.fundraising.fund.entity.Fund;
import com.example.help_bridge.fundraising.fund.entity.FundStatus;
import com.example.help_bridge.fundraising.fund.repository.FundRepository;
import com.example.help_bridge.fundraising.fundraiser.entity.AssignmentStatus;
import com.example.help_bridge.fundraising.fundraiser.entity.Fundraiser;
import com.example.help_bridge.fundraising.fundraiser.entity.FundraiserAssignment;
import com.example.help_bridge.fundraising.fundraiser.entity.FundraiserStatus;
import com.example.help_bridge.fundraising.fundraiser.repository.FundraiserAssignmentRepository;
import com.example.help_bridge.fundraising.fundraiser.repository.FundraiserRepository;
import com.example.help_bridge.users.donor.repository.DonorRepository;
import com.example.help_bridge.users.volunteer.entity.Volunteer;
import com.example.help_bridge.users.volunteer.entity.VolunteerStatus;
import com.example.help_bridge.users.volunteer.repository.VolunteerRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.parameters.JobParameters;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.step.StepExecution;
import org.springframework.batch.test.JobOperatorTestUtils;
import org.springframework.batch.test.JobRepositoryTestUtils;
import org.springframework.batch.test.context.SpringBatchTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBatchTest
@SpringBootTest(properties = "security.jwt.secret=test-secret-test-secret-test-secret-0123456789")
@AutoConfigureMockMvc
class DonorCsvImportJobTest {

    @Autowired
    private JobOperatorTestUtils jobOperatorTestUtils;
    @Autowired
    private JobRepositoryTestUtils jobRepositoryTestUtils;
    @Autowired
    @Qualifier(DonorImportJobConfig.JOB_NAME)
    private Job donorCsvImportJob;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private FundRepository fundRepository;
    @Autowired
    private VolunteerRepository volunteerRepository;
    @Autowired
    private FundraiserRepository fundraiserRepository;
    @Autowired
    private FundraiserAssignmentRepository assignmentRepository;
    @Autowired
    private DonorRepository donorRepository;

    private Fundraiser fundraiser;
    private Volunteer assignedVolunteer;
    private Volunteer unassignedVolunteer;

    @BeforeEach
    void setUp() {
        jobOperatorTestUtils.setJob(donorCsvImportJob);

        Fund fund = new Fund("Фонд Пакетного Імпорту", randomEdrpou(),
                "UA213223130000026007233566001", "Київ", "Київ",
                "+380501112233", "batch@fund.test", "https://batch.fund.test", Map.of());
        fund.setStatus(FundStatus.APPROVED);
        fund = fundRepository.save(fund);

        assignedVolunteer = createVolunteer(fund, "assigned-" + UUID.randomUUID() + "@batch.test", "+380671112201");
        unassignedVolunteer = createVolunteer(fund, "other-" + UUID.randomUUID() + "@batch.test", "+380671112202");

        Fundraiser entity = new Fundraiser();
        entity.setStatus(FundraiserStatus.IN_PROGRESS);
        fundraiser = fundraiserRepository.save(entity);

        FundraiserAssignment assignment = new FundraiserAssignment();
        assignment.setFundraiser(fundraiser);
        assignment.setVolunteerId(assignedVolunteer.getId());
        assignment.setStatus(AssignmentStatus.ACTIVE);
        assignment.setAssignedAt(LocalDateTime.now());
        assignmentRepository.save(assignment);
    }

    @AfterEach
    void tearDown() {
        jobRepositoryTestUtils.removeJobExecutions();
        jdbcTemplate.update("DELETE FROM donor_import_quarantine");
        donorRepository.deleteAll();
        assignmentRepository.deleteAll();
        fundraiserRepository.deleteAll();
        volunteerRepository.deleteAll();
        fundRepository.deleteAll();
    }

    @Test
    void shouldCleanOldQuarantineImportValidFilterDuplicatesSkipMalformedAndStayIdempotent() throws Exception {
        jdbcTemplate.update(
                "INSERT INTO donor_import_quarantine (fundraiser_id, raw_payload, error_reason, created_at) VALUES (?, ?, ?, ?)",
                fundraiser.getId(), "OLD_ROW", "Expired error",
                Timestamp.valueOf(LocalDateTime.now().minusDays(10)));

        JobParameters firstRunParams = new JobParametersBuilder()
                .addLong("fundraiserId", fundraiser.getId())
                .addString("inputFile", "classpath:donors-sample.csv")
                .addLong("runId", 1L)
                .toJobParameters();

        JobExecution firstExecution = jobOperatorTestUtils.startJob(firstRunParams);
        assertThat(firstExecution.getStatus()).isEqualTo(BatchStatus.COMPLETED);

        StepExecution cleanupStep = findStep(firstExecution, DonorImportJobConfig.CLEANUP_STEP_NAME).orElseThrow();
        assertThat(cleanupStep.getWriteCount()).isEqualTo(1L);

        StepExecution importStep = findStep(firstExecution, DonorImportJobConfig.IMPORT_STEP_NAME).orElseThrow();
        assertThat(importStep.getWriteCount()).isEqualTo(2L);
        assertThat(importStep.getFilterCount()).isEqualTo(1L);
        assertThat(importStep.getSkipCount()).isEqualTo(2L);

        assertThat(countDonors(fundraiser.getId())).isEqualTo(2);
        assertThat(countQuarantine(fundraiser.getId())).isEqualTo(2);

        JobParameters secondRunParams = new JobParametersBuilder()
                .addLong("fundraiserId", fundraiser.getId())
                .addString("inputFile", "classpath:donors-sample.csv")
                .addLong("runId", 2L)
                .toJobParameters();

        JobExecution secondExecution = jobOperatorTestUtils.startJob(secondRunParams);
        assertThat(secondExecution.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        assertThat(countDonors(fundraiser.getId())).isEqualTo(2);
    }

    @Test
    void restAndWebEndpointsLaunchBatchImportAndEnforceAccessControl() throws Exception {
        String csvContent = """
                firstName,lastName,email,phone
                Катерина,Мороз,kateryna@custom.test,+380501234599
                Дмитро,Савченко,dmytro@custom.test,
                Помилковий,Запис,bad-email,123
                """;
        MockMultipartFile csvFile = new MockMultipartFile(
                "file", "donors.csv", "text/csv", csvContent.getBytes(StandardCharsets.UTF_8));

        var assignedAuth = user("VOLUNTEER:" + assignedVolunteer.getEmail()).roles("VOLUNTEER");
        var unassignedAuth = user("VOLUNTEER:" + unassignedVolunteer.getEmail()).roles("VOLUNTEER");

        mockMvc.perform(multipart("/api/batch/fundraisers/{id}/donors-import", fundraiser.getId())
                        .file(csvFile)
                        .with(unassignedAuth))
                .andExpect(status().isForbidden());

        MvcResult launchResult = mockMvc.perform(multipart("/api/batch/fundraisers/{id}/donors-import", fundraiser.getId())
                        .file(csvFile)
                        .with(assignedAuth))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.jobName").value(DonorImportJobConfig.JOB_NAME))
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.writeCount").value(2))
                .andExpect(jsonPath("$.skipCount").value(1))
                .andReturn();

        assertThat(countDonors(fundraiser.getId())).isEqualTo(2);

        String body = launchResult.getResponse().getContentAsString();
        long executionId = JsonPath.<Number>read(body, "$.executionId").longValue();

        mockMvc.perform(get("/api/batch/executions/{id}", executionId).with(assignedAuth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executionId").value(executionId))
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        mockMvc.perform(get("/api/batch/executions/{id}", executionId).with(unassignedAuth))
                .andExpect(status().isForbidden());

        MockMultipartFile webCsvFile = new MockMultipartFile(
                "file", "web-donors.csv", "text/csv",
                "firstName,lastName,email,phone\nСофія,Ткаченко,sofiia@web.test,+380671234588\n"
                        .getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/my/fundraisers/{id}/donors/import", fundraiser.getId())
                        .file(webCsvFile)
                        .with(assignedAuth)
                        .with(csrf()))
                .andExpect(redirectedUrl("/my/fundraisers/" + fundraiser.getId() + "/donors"))
                .andExpect(flash().attributeExists("message"));

        assertThat(countDonors(fundraiser.getId())).isEqualTo(3);
    }

    @Test
    void rejectsEmptyOrNonCsvUploadAndMissingFundraiser() throws Exception {
        var adminAuth = user("SYSTEM_ADMIN:admin@batch.test").roles("SYSTEM_ADMIN");

        MockMultipartFile emptyFile = new MockMultipartFile(
                "file", "empty.csv", "text/csv", new byte[0]);
        mockMvc.perform(multipart("/api/batch/fundraisers/{id}/donors-import", fundraiser.getId())
                        .file(emptyFile)
                        .with(adminAuth))
                .andExpect(status().isBadRequest());

        MockMultipartFile badExtension = new MockMultipartFile(
                "file", "donors.txt", "text/plain", "a,b,c,d".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/batch/fundraisers/{id}/donors-import", fundraiser.getId())
                        .file(badExtension)
                        .with(adminAuth))
                .andExpect(status().isBadRequest());

        mockMvc.perform(multipart("/api/batch/fundraisers/{id}/donors-import", 999_999L)
                        .with(adminAuth))
                .andExpect(status().isNotFound());

        mockMvc.perform(multipart("/api/batch/fundraisers/{id}/donors-import", fundraiser.getId())
                        .with(adminAuth))
                .andExpect(status().isBadRequest());
        assertThat(countDonors(fundraiser.getId())).isZero();
    }

    @Test
    void failedJobIsReportedAsUnprocessable() throws Exception {
        String csv = "firstName,lastName,email,phone\n" + "Іван,Петренко,bad-email,\n".repeat(60);
        MockMultipartFile file = new MockMultipartFile(
                "file", "broken.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/batch/fundraisers/{id}/donors-import", fundraiser.getId())
                        .file(file)
                        .with(user("SYSTEM_ADMIN:admin@batch.test").roles("SYSTEM_ADMIN")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.status").value("FAILED"));
    }

    @Test
    void existingDonorWithDifferentEmailCaseIsUpdatedInsteadOfDuplicated() throws Exception {
        jdbcTemplate.update("""
                INSERT INTO donors (fundraiser_id, first_name, last_name, email, phone, created_at)
                VALUES (?, 'Стара', 'Назва', 'Taras.Honcharuk@donor.test', NULL, ?)
                """, fundraiser.getId(), Timestamp.valueOf(LocalDateTime.now()));

        JobExecution execution = jobOperatorTestUtils.startJob(new JobParametersBuilder()
                .addLong("fundraiserId", fundraiser.getId())
                .addString("inputFile", "classpath:donors-sample.csv")
                .addLong("runId", 3L)
                .toJobParameters());

        assertThat(execution.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        assertThat(countDonors(fundraiser.getId())).isEqualTo(2);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT first_name FROM donors WHERE LOWER(email) = 'taras.honcharuk@donor.test'", String.class))
                .isEqualTo("Тарас");
    }

    private Volunteer createVolunteer(Fund fund, String email, String phone) {
        Volunteer v = new Volunteer();
        v.setFund(fund);
        v.setFirstName("Волонтер");
        v.setLastName("Тестовий");
        v.setEmail(email);
        v.setPhone(phone);
        v.setStatus(VolunteerStatus.ACTIVE);
        v.setPasswordHash("hash");
        return volunteerRepository.save(v);
    }

    private static java.util.Optional<StepExecution> findStep(JobExecution execution, String stepName) {
        return execution.getStepExecutions().stream()
                .filter(step -> stepName.equals(step.getStepName()))
                .findFirst();
    }

    private int countDonors(Long fundraiserId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM donors WHERE fundraiser_id = ?", Integer.class, fundraiserId);
        return count == null ? 0 : count;
    }

    private int countQuarantine(Long fundraiserId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM donor_import_quarantine WHERE fundraiser_id = ?", Integer.class, fundraiserId);
        return count == null ? 0 : count;
    }

    private static String randomEdrpou() {
        int num = Math.abs(UUID.randomUUID().hashCode() % 90_000_000) + 10_000_000;
        return Integer.toString(num);
    }
}
