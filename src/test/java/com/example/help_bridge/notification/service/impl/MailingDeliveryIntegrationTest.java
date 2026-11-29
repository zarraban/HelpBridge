package com.example.help_bridge.notification.service.impl;

import com.example.help_bridge.notification.entity.MailingStatus;
import com.example.help_bridge.notification.entity.MailingTask;
import com.example.help_bridge.notification.entity.RecipientStatus;
import com.example.help_bridge.notification.repository.MailingRecipientRepository;
import com.example.help_bridge.notification.repository.MailingTaskJpaRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@DataJpaTest(properties = {"helpbridge.mailing.enabled=true", "helpbridge.mailing.from=sender@example.com"})
@Import({MailingDeliveryService.class, NotificationServiceImpl.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class MailingDeliveryIntegrationTest {

    @Autowired
    private MailingDeliveryService delivery;

    @Autowired
    private NotificationServiceImpl notification;

    @Autowired
    private MailingRecipientRepository recipients;

    @Autowired
    private MailingTaskJpaRepository tasks;

    @MockitoBean
    private JavaMailSender sender;

    @AfterEach
    void cleanUp() {
        tasks.deleteAll();
    }

    @Test
    void retriesOnlyTheFailedRecipientAndSkipsAStaleCandidate() {
        String retryAddress = "retry@example.com";
        AtomicInteger retryAddressAttempts = new AtomicInteger();
        doAnswer(invocation -> {
            SimpleMailMessage message = invocation.getArgument(0);
            if (retryAddress.equals(message.getTo()[0]) && retryAddressAttempts.getAndIncrement() == 0) {
                throw new MailSendException("Temporary SMTP failure");
            }
            return null;
        }).when(sender).send(any(SimpleMailMessage.class));

        notification.scheduleEmails(List.of("sent@example.com", retryAddress), "Subject", "Message");
        var initial = candidates();
        assertThat(initial).hasSize(2);
        assertThat(tasks.summarizeQueue(MailingStatus.PENDING).getPendingCount()).isEqualTo(1);
        assertThat(tasks.summarizeQueue(MailingStatus.PENDING).getOldestCreatedAt()).isNotNull();
        initial.forEach(delivery::deliver);

        assertThat(delivery.deliver(initial.getLast())).isFalse();
        assertThat(task().getStatus()).isEqualTo(MailingStatus.PROCESSING);
        var retry = candidates();
        assertThat(retry).singleElement().satisfies(candidate -> {
            assertThat(candidate.getStatus()).isEqualTo(RecipientStatus.ERROR);
            assertThat(candidate.getRetryCount()).isZero();
            assertThat(delivery.deliver(candidate)).isTrue();
        });

        assertThat(recipients.findAll()).allSatisfy(recipient -> {
            assertThat(recipient.getStatus()).isEqualTo(RecipientStatus.SENT);
            assertThat(recipient.getSentAt()).isNotNull();
            assertThat(recipient.getErrorMessage()).isNull();
            assertThat(recipient.getRetryCount()).isEqualTo(retryAddress.equals(recipient.getEmail()) ? 1 : 0);
        });
        assertThat(task().getStatus()).isEqualTo(MailingStatus.COMPLETED);
        assertThat(task().getFinishedAt()).isNotNull();
        assertThat(candidates()).isEmpty();
        assertThat(tasks.summarizeQueue(MailingStatus.PENDING).getOldestCreatedAt()).isNull();
        verify(sender, times(3)).send(any(SimpleMailMessage.class));
    }

    @Test
    void stopsAfterThreeRetriesAndMarksTheMailingFailed() {
        doThrow(new MailSendException("SMTP unavailable")).when(sender).send(any(SimpleMailMessage.class));
        notification.scheduleEmails(List.of("recipient@example.com"), "Subject", "Message");

        for (int attempt = 0; attempt < 4; attempt++) {
            assertThat(delivery.deliver(candidates().getFirst())).isTrue();
        }

        assertThat(candidates()).isEmpty();
        assertThat(recipients.findAll()).singleElement().satisfies(recipient -> {
            assertThat(recipient.getStatus()).isEqualTo(RecipientStatus.ERROR);
            assertThat(recipient.getRetryCount()).isEqualTo(3);
        });
        assertThat(task().getStatus()).isEqualTo(MailingStatus.FAILED);
        assertThat(task().getFinishedAt()).isNotNull();
        verify(sender, times(4)).send(any(SimpleMailMessage.class));
    }

    private List<MailingRecipientRepository.DeliveryCandidate> candidates() {
        return recipients.findDeliveryCandidates(RecipientStatus.PENDING, RecipientStatus.ERROR,
                MailingDeliveryService.MAX_RETRIES, PageRequest.of(0, 20));
    }

    private MailingTask task() {
        return tasks.findAll().getFirst();
    }
}
