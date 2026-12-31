package de.acme.speclab.ai.application;

import de.acme.speclab.ai.LlmGateway;
import de.acme.speclab.ai.ModelCatalog;
import de.acme.speclab.ai.infrastructure.LlmCallRepository;
import io.micrometer.tracing.Tracer;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

import java.time.Duration;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Configuration
@EnableConfigurationProperties(AiModelsProperties.class)
class AiConfig {
    private static final String MISSING_KEY = "missing";
    private static final Set<String> DATA_CLASSES = Set.of("oeffentlich", "intern", "vertraulich", "personenbezogen");
    static final String GOLDEN_PATH_PROD_REJECTED =
            "Profil 'golden-path' darf nicht zusammen mit dem Produktionsprofil 'prod' aktiv sein.";
    static final String GATEWAY_BASE_URL_REQUIRED =
            "SPECLAB_AI_PROVIDER=gateway erfordert SPECLAB_AI_GATEWAY_BASE_URL.";
    static final String GATEWAY_TOKEN_REQUIRED =
            "SPECLAB_AI_PROVIDER=gateway erfordert SPECLAB_AI_GATEWAY_TOKEN.";
    static final String GATEWAY_TENANT_REQUIRED =
            "SPECLAB_AI_PROVIDER=gateway erfordert eine UUID in SPECLAB_AI_GATEWAY_TENANT_ID.";

    // Golden Path: vorbereitete Antworten ohne API-Schlüssel.
    // Produktion: kein stiller Fallback – fehlender Schlüssel oder unbekannter Provider stoppt den Start.
    @Bean
    SwitchableLlmBackend switchableLlmBackend(Environment env,
                          @Value("${speclab.ai.provider}") String provider,
                          @Value("${speclab.ai.api-key-present:}") String apiKey,
                          @Value("${spring.ai.anthropic.chat.options.model}") String model,
                          @Value("${speclab.ai.gateway.base-url:}") String gatewayBaseUrl,
                          @Value("${speclab.ai.gateway.token:}") String gatewayToken,
                          @Value("${speclab.ai.gateway.tenant-id:}") String gatewayTenant,
                          @Value("${speclab.ai.gateway.alias:gruendlich}") String gatewayAlias,
                          @Value("${speclab.ai.gateway.data-class:vertraulich}") String dataClass,
                          @Value("${speclab.ai.gateway.timeout-seconds:120}") int gatewayTimeoutSeconds,
                          ObjectProvider<ChatClient.Builder> chatClient,
                          ObjectProvider<Tracer> tracer) {
        boolean goldenPath = env.acceptsProfiles(Profiles.of("golden-path"));
        boolean prod = env.acceptsProfiles(Profiles.of("prod"));
        if (goldenPath && prod) {
            throw new IllegalStateException(GOLDEN_PATH_PROD_REJECTED);
        }
        if (goldenPath) {
            return new SwitchableLlmBackend(new ScriptedLlmGateway());
        }
        if ("gateway".equalsIgnoreCase(provider)) {
            return new SwitchableLlmBackend(gatewayBackend(
                    gatewayBaseUrl, gatewayToken, gatewayTenant, gatewayAlias, dataClass, gatewayTimeoutSeconds, tracer));
        }
        if (!"anthropic".equalsIgnoreCase(provider)) {
            throw new IllegalStateException("Unbekannter AI-Provider '" + provider + "'. Erlaubt: 'anthropic', 'gateway'.");
        }
        boolean keyPresent = !apiKey.isBlank() && !MISSING_KEY.equalsIgnoreCase(apiKey);
        if (!keyPresent) {
            throw new IllegalStateException("Produktionsbetrieb erfordert einen gültigen ANTHROPIC_API_KEY (Umgebungsvariable ANTHROPIC_API_KEY fehlt oder ist leer).");
        }
        ChatClient.Builder builder = chatClient.getIfAvailable();
        if (builder == null) {
            throw new IllegalStateException("Anthropic-ChatClient ist nicht verfügbar, obwohl ein ANTHROPIC_API_KEY gesetzt ist.");
        }
        return new SwitchableLlmBackend(new AnthropicLlmGateway(builder, model));
    }

    // Welle 1: der Katalog darf nur Modelle des angebundenen Anbieters enthalten.
    @Bean
    ModelCatalog modelCatalog(AiModelsProperties props, @Value("${speclab.ai.provider}") String provider) {
        String allowed = "gateway".equalsIgnoreCase(provider) ? "gateway" : "anthropic";
        ModelCatalog catalog = new ModelCatalog(props.models());
        catalog.all().forEach(e -> {
            if (!allowed.equalsIgnoreCase(e.provider())) {
                throw new IllegalStateException("KI-Modell '" + e.model() + "': Anbieter '" + e.provider()
                        + "' passt nicht zu SPECLAB_AI_PROVIDER. Erlaubt: '" + allowed + "'.");
            }
        });
        return catalog;
    }

    private static GatewayLlmGateway gatewayBackend(String baseUrl, String token, String tenantId, String alias,
                                                     String dataClass, int timeoutSeconds, ObjectProvider<Tracer> tracer) {
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new IllegalStateException(GATEWAY_BASE_URL_REQUIRED);
        }
        if (token == null || token.isBlank()) {
            throw new IllegalStateException(GATEWAY_TOKEN_REQUIRED);
        }
        UUID tenant;
        try {
            tenant = UUID.fromString(tenantId == null ? "" : tenantId.trim());
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException(GATEWAY_TENANT_REQUIRED);
        }
        String classification = dataClass == null ? "" : dataClass.trim().toLowerCase(Locale.ROOT);
        if (!DATA_CLASSES.contains(classification)) {
            throw new IllegalStateException("SPECLAB_AI_DATA_CLASS muss oeffentlich, intern, vertraulich oder personenbezogen sein.");
        }
        String modelAlias = alias == null || alias.isBlank() ? "gruendlich" : alias.trim();
        int seconds = timeoutSeconds <= 0 ? 120 : timeoutSeconds;
        return new GatewayLlmGateway(baseUrl, token, tenant, modelAlias, classification,
                Duration.ofSeconds(seconds), tracer.getIfAvailable());
    }

    @Bean
    LlmGateway llmGateway(SwitchableLlmBackend backend, LlmCallRepository calls, ModelCatalog catalog, de.acme.speclab.ai.ModelChoices choices) {
        return new AuditingLlmGateway(backend, calls, catalog, choices);
    }
}
