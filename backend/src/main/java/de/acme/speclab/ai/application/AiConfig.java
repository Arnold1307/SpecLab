package de.acme.speclab.ai.application;

import de.acme.speclab.ai.LlmGateway;
import de.acme.speclab.ai.ModelCatalog;
import de.acme.speclab.ai.infrastructure.LlmCallRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration
@EnableConfigurationProperties(AiModelsProperties.class)
class AiConfig {
    private static final String MISSING_KEY = "missing";

    @Bean
    AiRuntime.BackendFactory backendFactory(
            @Value("${speclab.ai.provider:anthropic}") String provider,
            @Value("${speclab.ai.gateway.tenant-id:}") String tenantId,
            @Value("${speclab.ai.gateway.data-class:vertraulich}") String dataClass) {
        if ("anthropic".equalsIgnoreCase(provider)) {
            return new AnthropicBackendFactory();
        }
        if ("gateway".equalsIgnoreCase(provider)) {
            return (baseUrl, token, model) ->
                    new CompanyMcpLlmBackend(RestClient.builder(), baseUrl, token, tenantId, dataClass, model);
        }
        throw new IllegalStateException(
                "Unbekannter AI-Provider '" + provider + "'. Erlaubt: 'anthropic' oder 'gateway'.");
    }

    @Bean
    SwitchableLlmBackend switchableLlmBackend(
            @Value("${speclab.ai.provider:anthropic}") String provider,
            @Value("${speclab.ai.api-key-present:}") String apiKey,
            @Value("${spring.ai.anthropic.base-url:https://api.anthropic.com}") String anthropicBaseUrl,
            @Value("${spring.ai.anthropic.chat.options.model:claude-sonnet-5}") String anthropicModel,
            @Value("${speclab.ai.gateway.base-url:}") String gatewayBaseUrl,
            @Value("${speclab.ai.gateway.token:}") String gatewayToken,
            @Value("${speclab.ai.gateway.tenant-id:}") String gatewayTenantId,
            @Value("${speclab.ai.gateway.alias:gruendlich}") String gatewayAlias,
            AiRuntime.BackendFactory factory) {
        if ("anthropic".equalsIgnoreCase(provider)) {
            boolean keyPresent = !apiKey.isBlank() && !MISSING_KEY.equalsIgnoreCase(apiKey);
            if (!keyPresent) {
                throw new IllegalStateException("Produktionsbetrieb erfordert einen gültigen ANTHROPIC_API_KEY (Umgebungsvariable ANTHROPIC_API_KEY fehlt oder ist leer).");
            }
            return new SwitchableLlmBackend(factory.create(anthropicBaseUrl, apiKey, anthropicModel));
        }
        if ("gateway".equalsIgnoreCase(provider)) {
            if (gatewayBaseUrl.isBlank() || gatewayToken.isBlank() || gatewayTenantId.isBlank()) {
                throw new IllegalStateException(
                        "Der company-mcp LLM-Gateway benötigt Basis-URL, Dienst-Token und Mandanten-ID.");
            }
            return new SwitchableLlmBackend(factory.create(gatewayBaseUrl, gatewayToken, gatewayAlias));
        }
        throw new IllegalStateException(
                "Unbekannter AI-Provider '" + provider + "'. Erlaubt: 'anthropic' oder 'gateway'.");
    }

    @Bean
    ModelCatalog modelCatalog(AiModelsProperties props,
                              @Value("${speclab.ai.provider:anthropic}") String provider) {
        if (!"anthropic".equalsIgnoreCase(provider) && !"gateway".equalsIgnoreCase(provider)) {
            throw new IllegalStateException(
                    "Unbekannter AI-Provider '" + provider + "'. Erlaubt: 'anthropic' oder 'gateway'.");
        }
        ModelCatalog catalog = new ModelCatalog(props.models());
        catalog.all().forEach(e -> {
            if (!provider.equalsIgnoreCase(e.provider())) {
                throw new IllegalStateException("KI-Modell '" + e.model() + "': Anbieter '" + e.provider()
                        + "' passt nicht zum aktiven Anbieter '" + provider + "'.");
            }
        });
        return catalog;
    }

    @Bean
    LlmGateway llmGateway(SwitchableLlmBackend backend, LlmCallRepository calls, ModelCatalog catalog, de.acme.speclab.ai.ModelChoices choices) {
        return new AuditingLlmGateway(backend, calls, catalog, choices);
    }
}
