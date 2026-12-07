package com.procureflow.notification.application;

import com.procureflow.approval.application.PurchaseRequestDecided;
import com.procureflow.notification.domain.AppNotification;
import com.procureflow.organization.application.TenantProvisioning;
import com.procureflow.procurement.application.PurchaseRequestSubmitted;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * First real consumer of domain events: request submitted / decided become
 * inbox rows for the requester plus an outbound mail attempt. Listeners run
 * {@code AFTER_COMMIT} in their own transaction, so a notification failure
 * can never roll back the business work it observes.
 */
@Service
public class NotificationListener {

    private static final Logger log = LoggerFactory.getLogger(NotificationListener.class);

    private final NotificationWriter notifications;
    private final NotificationTransport mail;
    private final TenantProvisioning tenants;

    public NotificationListener(
            NotificationWriter notifications, NotificationTransport mail, TenantProvisioning tenants) {
        this.notifications = notifications;
        this.mail = mail;
        this.tenants = tenants;
    }

    /**
     * The listener deliberately has no method-level transaction: the inbox
     * row is saved through Spring Data's own short transaction, then the
     * transport runs with no transaction open. Holding a database transaction
     * across SMTP was the defect, not the after-commit ordering.
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onSubmitted(PurchaseRequestSubmitted event) {
        UUID tenantId = tenants.requireTenantId(event.tenantSlug());
        String title = "Request submitted: " + event.title();
        String body = "Your request is now awaiting approval.";
        notifications.save(new AppNotification(tenantId, event.requesterId(), "REQUEST_SUBMITTED", title, body));
        sendQuietly(event.tenantSlug(), event.requesterId(), title, body);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onDecided(PurchaseRequestDecided event) {
        UUID tenantId = tenants.requireTenantId(event.tenantSlug());
        String verdict = event.approved() ? "approved" : "rejected";
        String title = "Request " + verdict;
        String body = event.comment() == null || event.comment().isBlank()
                ? "Your request was " + verdict + "."
                : "Your request was " + verdict + ": " + event.comment();
        notifications.save(new AppNotification(
                tenantId,
                event.requesterId(),
                event.approved() ? "REQUEST_APPROVED" : "REQUEST_REJECTED",
                title,
                body));
        sendQuietly(event.tenantSlug(), event.requesterId(), title, body);
    }

    /**
     * A transport failure is an ops incident, not a reason to fail the HTTP
     * request whose business transaction already committed.
     */
    private void sendQuietly(String tenantSlug, UUID recipientId, String title, String body) {
        try {
            mail.send(tenantSlug, recipientId, title, body);
        } catch (RuntimeException e) {
            log.warn("Notification mail submission failed for user {} in tenant {}", recipientId, tenantSlug);
        }
    }
}
