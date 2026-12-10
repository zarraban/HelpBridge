package com.example.help_bridge.users.donor.batch;

import lombok.extern.slf4j.Slf4j;
import org.springframework.batch.core.listener.SkipListener;
import org.springframework.batch.infrastructure.item.file.FlatFileParseException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Timestamp;
import java.time.LocalDateTime;

@Slf4j
public class DonorQuarantineSkipListener implements SkipListener<RawDonorCsv, ValidatedDonor> {

    private static final String INSERT_QUARANTINE_SQL = """
            INSERT INTO donor_import_quarantine (fundraiser_id, raw_payload, error_reason, created_at)
            VALUES (?, ?, ?, ?)
            """;

    private final JdbcTemplate jdbcTemplate;
    private final Long fundraiserId;

    public DonorQuarantineSkipListener(JdbcTemplate jdbcTemplate, Long fundraiserId) {
        this.jdbcTemplate = jdbcTemplate;
        this.fundraiserId = fundraiserId;
    }

    @Override
    public void onSkipInRead(Throwable t) {
        String payload = t instanceof FlatFileParseException parseException
                ? parseException.getInput()
                : "READ_ERROR";
        saveQuarantine(payload, t);
    }

    @Override
    public void onSkipInProcess(RawDonorCsv item, Throwable t) {
        saveQuarantine(item.toString(), t);
    }

    @Override
    public void onSkipInWrite(ValidatedDonor item, Throwable t) {
        saveQuarantine(item.toString(), t);
    }

    private void saveQuarantine(String payload, Throwable t) {
        String reason = t.getClass().getSimpleName() + ": " + t.getMessage();
        log.warn("Donor CSV row quarantined for fundraiser {}: reason={}", fundraiserId, reason);
        jdbcTemplate.update(
                INSERT_QUARANTINE_SQL,
                fundraiserId,
                truncate(payload == null ? "" : payload, 1024),
                truncate(reason, 512),
                Timestamp.valueOf(LocalDateTime.now())
        );
    }

    private static String truncate(String value, int maxLength) {
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }
}
