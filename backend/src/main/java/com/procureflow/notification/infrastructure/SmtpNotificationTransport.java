package com.procureflow.notification.infrastructure;

import com.procureflow.identity.application.UserLookup;
import com.procureflow.notification.application.NotificationTransport;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

/**
 * Brevo SMTP adapter for notification mail, active only when
 * {@code app.mail.provider=smtp}. The recipient address comes from the
 * tenant-scoped identity lookup, so a member of another workspace can never
 * be mailed through this tenant's events. SMTP failures propagate; the
 * listener logs them without failing the committed business work.
 */
@Service
@ConditionalOnProperty(name = "app.mail.provider", havingValue = "smtp")
public class SmtpNotificationTransport implements NotificationTransport {

    private static final Logger log = LoggerFactory.getLogger(SmtpNotificationTransport.class);

    private final JavaMailSender sender;
    private final UserLookup users;
    private final String from;

    public SmtpNotificationTransport(
            JavaMailSender sender, UserLookup users, @Value("${app.mail.from:no-reply@example.com}") String from) {
        this.sender = sender;
        this.users = users;
        this.from = from;
    }

    @Override
    public void send(String tenantSlug, UUID recipientId, String subject, String body) {
        String email = users.cardInTenant(recipientId, tenantSlug)
                .map(UserLookup.Card::email)
                .filter(address -> address != null && !address.isBlank())
                .orElse(null);
        if (email == null) {
            log.warn("Notification mail skipped: no address for user {} in tenant {}", recipientId, tenantSlug);
            return;
        }
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(email);
        message.setSubject(subject);
        message.setText(body);
        try {
            sender.send(message);
        } catch (MailException e) {
            // Recipient domain only: bodies carry approval comments.
            log.warn("Notification mail submission failed for recipient domain {}", domainOf(email));
            throw e;
        }
    }

    private static String domainOf(String address) {
        int at = address.lastIndexOf('@');
        return at >= 0 ? address.substring(at + 1) : "unknown";
    }
}
