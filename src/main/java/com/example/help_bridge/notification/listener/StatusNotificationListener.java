package com.example.help_bridge.notification.listener;

import com.example.help_bridge.fundraising.fund.entity.FundStatus;
import com.example.help_bridge.fundraising.fund.event.FundReviewedEvent;
import com.example.help_bridge.fundraising.fundraiser.event.VolunteerAssignedEvent;
import com.example.help_bridge.users.volunteer.repository.VolunteerRepository;
import com.example.help_bridge.fundraising.request.event.RequestStatusChangedEvent;
import com.example.help_bridge.notification.service.NotificationService;
import com.example.help_bridge.users.accounttoken.event.AccountLinkRequestedEvent;
import com.example.help_bridge.users.accounttoken.event.AccountTokenPurpose;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;

@Component
public class StatusNotificationListener {

    private static final String REQUEST_MESSAGE_PREFIX = "Вашу заявку №";
    private static final String GREETING_PREFIX = "Вітаємо, ";

    private final NotificationService notifications;
    private final VolunteerRepository volunteers;
    private final String baseUrl;

    public StatusNotificationListener(NotificationService notifications, VolunteerRepository volunteers,
                                      @org.springframework.beans.factory.annotation.Value("${helpbridge.public-base-url:http://localhost:8080}") String baseUrl) {
        this.notifications = notifications;
        this.volunteers = volunteers;
        this.baseUrl = baseUrl == null ? "" : (baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl);
    }

    @Async
    @TransactionalEventListener(fallbackExecution = true)
    public void onVolunteerAssigned(VolunteerAssignedEvent event) {
        volunteers.findById(event.volunteerId()).ifPresent(volunteer -> notifications.scheduleEmails(
                List.of(volunteer.getEmail()),
                "Вам призначено збір №" + event.fundraiserId(),
                GREETING_PREFIX + volunteer.getFirstName() + "! Вас призначено на збір №" + event.fundraiserId()
                        + ". Відкрийте «Мої призначення», щоб переглянути деталі, додати докази або повернути завдання:\n"
                        + baseUrl + "/my/assignments"));
    }

    @Async
    @TransactionalEventListener(fallbackExecution = true)
    public void onFundReviewed(FundReviewedEvent event) {
        if (event.recipientEmails().isEmpty()) return;
        boolean approved = event.decision() == FundStatus.APPROVED;
        String subject = approved ? "Фонд схвалено у HelpBridge" : "Заявку на реєстрацію фонду відхилено";
        StringBuilder text = new StringBuilder(approved
                ? "Адміністратор схвалив фонд «" + event.fundName() + "». Тепер ви можете увійти, переглядати спільний пул заявок і брати їх у роботу."
                : "Адміністратор відхилив заявку на реєстрацію фонду «" + event.fundName() + "».");
        appendComment(text, event.comment());
        notifications.scheduleEmails(event.recipientEmails(), subject, text.toString());
    }

    @Async
    @TransactionalEventListener(fallbackExecution = true)
    public void onRequestStatusChanged(RequestStatusChangedEvent event) {
        String subject;
        String body;
        switch (event.status()) {
            case NEW -> {
                subject = "Вашу заявку схвалено";
                body = REQUEST_MESSAGE_PREFIX + event.requestId() + " схвалено адміністратором. Вона доступна фондам у спільному пулі.";
            }
            case REJECTED -> {
                subject = "Вашу заявку відхилено";
                body = REQUEST_MESSAGE_PREFIX + event.requestId() + " відхилено адміністратором.";
            }
            case IN_PROGRESS -> {
                subject = "Фонд взяв вашу заявку в роботу";
                body = REQUEST_MESSAGE_PREFIX + event.requestId() + " взято в роботу. Фонд зв'яжеться з вами за вказаними контактами.";
            }
            case CLOSED -> {
                subject = "Вашу заявку закрито";
                body = "Збір за вашою заявкою №" + event.requestId() + " завершено, заявку закрито.";
            }
            default -> {
                return;
            }
        }
        StringBuilder text = new StringBuilder(GREETING_PREFIX + event.requesterName() + "! " + body);
        appendComment(text, event.comment());
        notifications.scheduleEmails(List.of(event.requesterEmail()), subject, text.toString());
    }

    @Async
    @TransactionalEventListener(fallbackExecution = true)
    public void onAccountLinkRequested(AccountLinkRequestedEvent event) {
        boolean reset = event.purpose() == AccountTokenPurpose.PASSWORD_RESET;
        String subject = reset ? "Відновлення пароля у HelpBridge" : "Підтвердіть email у HelpBridge";
        String text = GREETING_PREFIX + event.name() + "!\n\n"
                + (reset ? "Щоб встановити новий пароль, перейдіть за посиланням (діє 30 хвилин):\n"
                : "Щоб підтвердити email, перейдіть за посиланням (діє 24 години):\n")
                + event.link() + "\n\n"
                + (reset ? "Якщо ви не просили відновлення пароля, просто проігноруйте цей лист."
                : "Якщо ви не реєструвалися у HelpBridge, проігноруйте цей лист.");
        notifications.scheduleEmails(List.of(event.email()), subject, text);
    }

    private static void appendComment(StringBuilder text, String comment) {
        if (comment != null && !comment.isBlank()) {
            text.append("\n\nПояснення адміністратора: ").append(comment.trim());
        }
    }
}
