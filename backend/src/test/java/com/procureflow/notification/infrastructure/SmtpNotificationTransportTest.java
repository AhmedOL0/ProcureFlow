package com.procureflow.notification.infrastructure;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.procureflow.identity.application.UserLookup;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

/** SMTP notification adapter: tenant-scoped recipient lookup and safe failure. */
class SmtpNotificationTransportTest {

    private final JavaMailSender sender = mock(JavaMailSender.class);
    private final UserLookup users = mock(UserLookup.class);
    private final SmtpNotificationTransport transport =
            new SmtpNotificationTransport(sender, users, "no-reply@acme.test");

    @Test
    void sendsToTheTenantScopedAddress() {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        when(users.cardInTenant(userId, "acme"))
                .thenReturn(Optional.of(new UserLookup.Card(userId, "ada@acme.test", "Ada", "Lovelace")));

        transport.send("acme", userId, "Request approved", "Your request was approved.");

        ArgumentCaptor<SimpleMailMessage> message = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(sender).send(message.capture());
        assertEquals("no-reply@acme.test", message.getValue().getFrom());
        assertArrayEquals(new String[] {"ada@acme.test"}, message.getValue().getTo());
        assertEquals("Request approved", message.getValue().getSubject());
        assertEquals("Your request was approved.", message.getValue().getText());
    }

    @Test
    void skipsWhenTheRecipientHasNoAddress() {
        UUID userId = UUID.randomUUID();
        when(users.cardInTenant(userId, "acme")).thenReturn(Optional.empty());

        transport.send("acme", userId, "Subject", "Body");

        verify(sender, never()).send(any(SimpleMailMessage.class));
    }

    @Test
    void propagatesSmtpFailuresToTheListener() {
        UUID userId = UUID.randomUUID();
        when(users.cardInTenant(userId, "acme"))
                .thenReturn(Optional.of(new UserLookup.Card(userId, "ada@acme.test", null, null)));
        doThrow(new MailSendException("smtp down")).when(sender).send(any(SimpleMailMessage.class));

        assertThrows(MailSendException.class, () -> transport.send("acme", userId, "Subject", "Body"));
    }
}
