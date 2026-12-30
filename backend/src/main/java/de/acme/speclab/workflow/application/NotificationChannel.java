package de.acme.speclab.workflow.application;

// Outbound port for email-style notifications. No mail dependency exists in the repo yet, so the
// only adapter is LoggingNotificationChannel (known limit: nothing is actually delivered).
public interface NotificationChannel {

    record OutboundNotification(String channel, String recipient, String subject, String body) {}

    void send(OutboundNotification notification);
}
