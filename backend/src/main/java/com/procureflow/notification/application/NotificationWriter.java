package com.procureflow.notification.application;

import com.procureflow.notification.domain.AppNotification;
import com.procureflow.notification.infrastructure.NotificationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Short, isolated write for one inbox row. Kept as its own bean so an
 * after-commit listener can commit the row in a fresh transaction and only
 * then call the mail transport, with no transaction open.
 */
@Service
public class NotificationWriter {

    private final NotificationRepository notifications;

    public NotificationWriter(NotificationRepository notifications) {
        this.notifications = notifications;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public AppNotification save(AppNotification notification) {
        return notifications.save(notification);
    }
}
