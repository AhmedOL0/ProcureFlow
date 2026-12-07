package com.procureflow.notification.application;

import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * Default transport for local and CI runs: records the envelope and skips
 * delivery. Select it with {@code app.mail.provider=log} (the default) or by
 * leaving the property unset.
 */
@Service
@ConditionalOnProperty(name = "app.mail.provider", havingValue = "log", matchIfMissing = true)
public class LoggingMailTransport implements NotificationTransport {

    private static final Logger log = LoggerFactory.getLogger(LoggingMailTransport.class);

    @Override
    public void send(String tenantSlug, UUID recipientId, String subject, String body) {
        // The body can carry approval comments; log the envelope only.
        log.info("Mail skeleton to user {} in tenant {}: {}", recipientId, tenantSlug, subject);
    }
}
