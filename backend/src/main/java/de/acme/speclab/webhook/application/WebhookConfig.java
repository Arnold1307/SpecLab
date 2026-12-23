package de.acme.speclab.webhook.application;

import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class WebhookConfig {

    @Bean
    WebhookUrlPolicy webhookUrlPolicy(
            @Value("${speclab.webhooks.allow-http:false}") boolean allowHttp,
            @Value("${speclab.webhooks.allow-private-targets:false}") boolean allowPrivateTargets) {
        return new WebhookUrlPolicy(allowHttp, allowPrivateTargets);
    }

    @Bean
    WebhookSender webhookSender(@Value("${speclab.webhooks.timeout:PT5S}") Duration timeout) {
        return new WebhookSender(timeout);
    }
}
