package com.example.help_bridge.notification.service.impl;

import com.example.help_bridge.notification.entity.MailingRecipient;
import com.example.help_bridge.notification.entity.MailingStatus;
import com.example.help_bridge.notification.entity.MailingTask;
import com.example.help_bridge.notification.entity.RecipientStatus;
import com.example.help_bridge.notification.repository.MailingRecipientRepository;
import com.example.help_bridge.notification.repository.MailingRecipientRepository.DeliveryCandidate;
import com.example.help_bridge.notification.repository.MailingTaskJpaRepository;
import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Slf4j
@Service
@ConditionalOnProperty(prefix = "helpbridge.mailing", name = "enabled", havingValue = "true")
public class MailingDeliveryService {

    public static final int MAX_RETRIES = 3;

    private final MailingRecipientRepository recipients;
    private final MailingTaskJpaRepository tasks;
    private final JavaMailSender mailSender;
    private final String from;

    MailingDeliveryService(MailingRecipientRepository recipients, MailingTaskJpaRepository tasks, JavaMailSender mailSender,
                           @Value("${helpbridge.mailing.from}") String from) {
        this.recipients = recipients;
        this.tasks = tasks;
        this.mailSender = mailSender;
        this.from = from;
    }

    @Transactional
    public boolean deliver(DeliveryCandidate candidate) {
        MailingTask task = tasks.findByIdForDelivery(candidate.getTaskId()).orElse(null);
        if (task == null) {
            return false;
        }

        MailingRecipient recipient = recipients.findById(candidate.getId()).orElse(null);
        // The snapshot may be stale if a previous worker finished while this worker was waiting for the row lock.
        if (recipient == null || recipient.getStatus() != candidate.getStatus()
                || recipient.getRetryCount() != candidate.getRetryCount()) {
            return false;
        }

        if (recipient.getStatus() == RecipientStatus.ERROR) {
            if (recipient.getRetryCount() >= MAX_RETRIES) {
                return false;
            }
            recipient.setRetryCount(recipient.getRetryCount() + 1);
        }

        send(task, recipient);
        refreshTaskStatus(task);
        log.info("mailingTaskId={} recipientId={} recipientStatus={} retryCount={}",
                task.getId(), recipient.getId(), recipient.getStatus(), recipient.getRetryCount());
        return true;
    }

    private void send(MailingTask task, MailingRecipient recipient) {
        try {
            InternetAddress address = new InternetAddress(recipient.getEmail(), true);
            if (address.isGroup()) {
                throw new AddressException("Expected one recipient address");
            }
            address.validate();

            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(from);
            message.setTo(address.getAddress());
            message.setSubject(task.getSubject());
            message.setText(task.getMessageBody());
            mailSender.send(message);

            recipient.setStatus(RecipientStatus.SENT);
            recipient.setSentAt(LocalDateTime.now());
            recipient.setErrorMessage(null);
        } catch (MailException | AddressException exception) {
            recipient.setStatus(RecipientStatus.ERROR);
            recipient.setSentAt(null);
            recipient.setErrorMessage(exception.getClass().getSimpleName());
        }
    }

    private void refreshTaskStatus(MailingTask task) {
        Long taskId = task.getId();
        if (recipients.existsByTaskIdAndStatus(taskId, RecipientStatus.PENDING)
                || recipients.existsByTaskIdAndStatusAndRetryCountLessThan(taskId, RecipientStatus.ERROR, MAX_RETRIES)) {
            task.setStatus(MailingStatus.PROCESSING);
            task.setFinishedAt(null);
            return;
        }

        boolean hasErrors = recipients.existsByTaskIdAndStatus(taskId, RecipientStatus.ERROR);
        task.setStatus(hasErrors ? MailingStatus.FAILED : MailingStatus.COMPLETED);
        task.setFinishedAt(LocalDateTime.now());
    }
}
