package com.procureflow.notification.application;

import java.util.UUID;

/**
 * Outbound notification-mail port. The active implementation follows
 * {@code app.mail.provider}: a log-only sink by default (no SMTP needed) or
 * Brevo SMTP when configured. The port carries the tenant slug, not a
 * resolved id, so the transport can look up the recipient address without a
 * second tenant query in the listener.
 */
public interface NotificationTransport {

    void send(String tenantSlug, UUID recipientId, String subject, String body);
}
