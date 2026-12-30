package de.acme.speclab.workflow.infrastructure;

import de.acme.speclab.workflow.application.NotificationChannel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

// Placeholder adapter until a mail dependency is approved. It logs the notification and delivers nothing.
@Component
public class LoggingNotificationChannel implements NotificationChannel {

    private static final Logger log = LoggerFactory.getLogger(LoggingNotificationChannel.class);

    @Override
    public void send(OutboundNotification notification) {
        log.info("Workflow notification (not delivered, logging adapter): channel={} recipient={} subject={}",
                notification.channel(), notification.recipient(), notification.subject());
    }
}
