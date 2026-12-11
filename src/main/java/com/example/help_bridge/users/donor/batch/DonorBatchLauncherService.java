package com.example.help_bridge.users.donor.batch;

import java.nio.file.attribute.PosixFilePermissions;
import java.nio.file.FileSystems;
import com.example.help_bridge.common.audit.AuditAction;
import com.example.help_bridge.fundraising.fundraiser.entity.Fundraiser;
import com.example.help_bridge.fundraising.fundraiser.exception.FundraiserNotFoundException;
import com.example.help_bridge.fundraising.fundraiser.repository.FundraiserRepository;
import com.example.help_bridge.fundraising.fundraiser.security.FundraiserAccessPolicy;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.JobExecutionException;
import org.springframework.batch.core.job.parameters.JobParameters;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.StepExecution;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Optional;

@Service
public class DonorBatchLauncherService {

    private static final long MAX_CSV_FILE_SIZE = 2L * 1024 * 1024;
    private static final String FUNDRAISER_ID_PARAM = "fundraiserId";

    private final JobOperator jobOperator;
    private final JobRepository jobRepository;
    private final Job donorCsvImportJob;
    private final FundraiserRepository fundraisers;
    private final FundraiserAccessPolicy access;

    public DonorBatchLauncherService(
            JobOperator jobOperator,
            JobRepository jobRepository,
            @Qualifier(DonorImportJobConfig.JOB_NAME) Job donorCsvImportJob,
            FundraiserRepository fundraisers,
            FundraiserAccessPolicy access) {
        this.jobOperator = jobOperator;
        this.jobRepository = jobRepository;
        this.donorCsvImportJob = donorCsvImportJob;
        this.fundraisers = fundraisers;
        this.access = access;
    }

    @AuditAction("DONORS_BATCH_IMPORTED")
    public DonorBatchExecutionResponse triggerImport(Long fundraiserId, MultipartFile file) {
        requireWork(fundraiserId);
        validateCsvFile(file);
        Path tempFile = null;
        try {
            tempFile = createPrivateTempFile();
            Files.write(tempFile, file.getBytes());
            return runJob(fundraiserId, tempFile.toUri().toString());
        } catch (IOException _) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Не вдалося прочитати завантажений CSV-файл");
        } finally {
            deleteQuietly(tempFile);
        }
    }

    public Optional<DonorBatchExecutionResponse> findExecution(long executionId) {
        JobExecution execution = jobRepository.getJobExecution(executionId);
        if (execution == null) {
            return Optional.empty();
        }
        Long fundraiserId = execution.getJobParameters().getLong(FUNDRAISER_ID_PARAM);
        if (fundraiserId != null) {
            requireWork(fundraiserId);
        }
        return Optional.of(toResponse(execution));
    }

    private DonorBatchExecutionResponse runJob(Long fundraiserId, String inputResource) {
        JobParameters parameters = new JobParametersBuilder()
                .addLong(FUNDRAISER_ID_PARAM, fundraiserId)
                .addString("inputFile", inputResource)
                .addLocalDateTime("requestedAt", LocalDateTime.now())
                .addLong("nanoTime", System.nanoTime())
                .toJobParameters();
        try {
            JobExecution execution = jobOperator.start(donorCsvImportJob, parameters);
            return toResponse(execution);
        } catch (JobExecutionException ex) {
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "Не вдалося запустити пакетний імпорт донорів",
                    ex);
        }
    }

    private void requireWork(Long fundraiserId) {
        Fundraiser fundraiser = fundraisers.findById(fundraiserId)
                .orElseThrow(() -> new FundraiserNotFoundException("Fundraiser with ID " + fundraiserId + " not found"));
        access.requireDonorWork(fundraiser);
    }

    private static void validateCsvFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "CSV-файл не може бути порожнім");
        }
        if (file.getSize() > MAX_CSV_FILE_SIZE) {
            throw new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, "Розмір CSV-файлу має бути до 2 МБ");
        }
        String filename = StringUtils.getFilename(StringUtils.cleanPath(
                file.getOriginalFilename() == null ? "" : file.getOriginalFilename()));
        if (StringUtils.hasText(filename) && !filename.toLowerCase(Locale.ROOT).endsWith(".csv")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Очікується файл із розширенням .csv");
        }
    }

    private static DonorBatchExecutionResponse toResponse(JobExecution execution) {
        Long fundraiserId = execution.getJobParameters().getLong(FUNDRAISER_ID_PARAM);
        Optional<StepExecution> importStep = execution.getStepExecutions().stream()
                .filter(step -> DonorImportJobConfig.IMPORT_STEP_NAME.equals(step.getStepName()))
                .findFirst();
        long readCount = importStep.map(StepExecution::getReadCount).orElse(0L);
        long writeCount = importStep.map(StepExecution::getWriteCount).orElse(0L);
        long filterCount = importStep.map(StepExecution::getFilterCount).orElse(0L);
        long skipCount = importStep.map(StepExecution::getSkipCount).orElse(0L);

        return new DonorBatchExecutionResponse(
                execution.getId(),
                execution.getJobInstance().getJobName(),
                execution.getStatus().name(),
                fundraiserId,
                readCount,
                writeCount,
                filterCount,
                skipCount
        );
    }

    @SuppressWarnings("java:S5443")
    private static Path createPrivateTempFile() throws IOException {
        if (FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
            return Files.createTempFile("donors-import-", ".csv",
                    PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
        }
        return Files.createTempFile("donors-import-", ".csv");
    }

    private static void deleteQuietly(Path path) {
        if (path != null) {
            try {
                Files.deleteIfExists(path);
            } catch (IOException _) {
            }
        }
    }
}
