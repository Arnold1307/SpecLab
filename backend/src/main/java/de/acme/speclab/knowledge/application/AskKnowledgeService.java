package de.acme.speclab.knowledge.application;

import de.acme.speclab.ai.LlmGateway;
import de.acme.speclab.ai.LlmPurpose;
import de.acme.speclab.ai.LlmRequest;
import de.acme.speclab.ai.ModelRef;
import de.acme.speclab.integration.CodeRepository;
import de.acme.speclab.knowledge.domain.KnowledgeSource;
import de.acme.speclab.shared.KnowledgeContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@Transactional
public class AskKnowledgeService {

    private final KnowledgeService knowledgeService;
    private final CodeRepository codeRepo;
    private final LlmGateway llm;

    public AskKnowledgeService(KnowledgeService knowledgeService, CodeRepository codeRepo, LlmGateway llm) {
        this.knowledgeService = knowledgeService;
        this.codeRepo = codeRepo;
        this.llm = llm;
    }

    public record AskResponse(
            String question,
            String answer,
            List<String> sources,
            String model,
            int durationMs
    ) {}

    public AskResponse ask(UUID projectId, UUID specVersionId, String personaId, String question, ModelRef modelRef) {
        long start = System.currentTimeMillis();

        Map<String, String> codeSnippets = codeRepo.searchCodebase(question);
        String kb = knowledgeService.forProject(projectId, KnowledgeContext.DEFAULT_MAX_CHARS);
        List<KnowledgeSource> acceptedSources = knowledgeService.list(projectId);

        StringBuilder prompt = new StringBuilder();
        prompt.append("Frage: ").append(question).append("\n\n");
        if (!kb.isBlank()) {
            prompt.append(kb).append("\n\n");
        }
        if (!codeSnippets.isEmpty()) {
            prompt.append("Relevante Code-Ausschnitte:\n");
            codeSnippets.forEach((file, snippet) ->
                    prompt.append("--- ").append(file).append(" ---\n").append(snippet).append("\n\n")
            );
        }

        String answer;
        String model;
        if (llm.status().scripted()) {
            answer = scriptedAnswer(question, codeSnippets, acceptedSources);
            model = "scripted";
        } else {
            var request = new LlmRequest(
                    LlmPurpose.ASK,
                    "Du bist ein KI-Assistent von SpecLab. Beantworte Fragen präzise anhand der Wissensbasis und Code-Ausschnitte. Gib stets deine Quellen an (Wissensquellen-Titel und Code-Pfade).",
                    prompt.toString(),
                    specVersionId,
                    personaId,
                    Duration.ofSeconds(30),
                    Map.of(),
                    modelRef);
            answer = llm.complete(request);
            model = llm.status().model();
        }

        long durationMs = System.currentTimeMillis() - start;
        List<String> sources = new ArrayList<>();
        for (KnowledgeSource s : acceptedSources) {
            sources.add("[" + s.getKind() + "] " + s.getTitle());
        }
        sources.addAll(codeSnippets.keySet());

        return new AskResponse(question, answer, sources, model, (int) durationMs);
    }

    private String scriptedAnswer(String question, Map<String, String> snippets, List<KnowledgeSource> sources) {
        String lower = question == null ? "" : question.toLowerCase();
        if (lower.contains("payment") || lower.contains("zahlung") || lower.contains("retry")) {
            return "Die Klasse `Payment` implementiert bereits eine Retry-Logik mit bis zu 3 Versuchen (exponentieller Backoff ab 1000ms) bei `TransientException`. Die Konfiguration erfolgt über `PaymentConfig.yml` (Timeout 5000ms, Gateway `stripe-prod`).";
        }
        if (lower.contains("auth") || lower.contains("login") || lower.contains("passkey")) {
            return "`AuthService` prüft aktuell Benutzername und Passwort-Hash über BCrypt und stellt ein 8 Stunden gültiges JWT über `JwtTokenProvider` aus.";
        }
        if (!sources.isEmpty()) {
            return "Gemäß der Projekt-Wissensbasis (" + sources.get(0).getTitle() + ") und der Codebase gelten die dokumentierten Richtlinien und Standards.";
        }
        return "Basierend auf der Codebase (`" + String.join(", ", snippets.keySet()) + "`) nutzt das System die Standard-Architektur mit PostgreSQL 17, Flyway und REST-Endpunkten.";
    }
}
