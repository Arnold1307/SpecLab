# SDLC-Workflow Welle 4 – Grill und Spec mit Quellen Implementation Plan

> **For agentic workers:** Umsetzung inline (superpowers:executing-plans). Schritte mit `- [ ]` abhaken.

**Goal:** Grill-Fragen liefern empfohlene Antworten, `/grill-with-docs` erzeugt Wissensvorschläge, Specs nennen pro Anforderung Quellen und führen unbelegte Punkte als Annahmen.

**Architecture:** Erweiterung der bestehenden Pfade `QuestionEngine` → `WorkshopService` (Grill), `SpecGenerationService` → `SpecService.applyDraft` (Spec). Wissensvorschläge entstehen über ein Event `KbProposalsSuggested` aus `workshop`, konsumiert in `knowledge`. Quellenprüfung in einer reinen Klasse `SpecSourceFilter` (ohne Spring, gut testbar).

**Tech Stack:** Spring Boot 4.1.1, Java 21, Spring Modulith, Flyway, PostgreSQL (Testcontainers), React 19 + TypeScript, React Query.

**Design:** `docs/superpowers/specs/2026-10-19-speclab-sdlc-welle4-grill-quellen-design.md` (Entscheidungen Abschnitt 2, Akzeptanz Abschnitt 4).

## Global Constraints

- Migration: `V19__sdlc_welle4.sql` (nächste freie Nummer nach V18).
- Persona kommt aus der Sitzung (`CurrentPersona`), nie aus Request-Daten.
- Freigegebene Spec-Versionen bleiben unverändert.
- Kein Code-Erzeugen und keine Ausführung durch SpecLab.
- Quellenformat: `kb:<uuid>` oder `<Pfad>:<Zeilennummer>`; alles andere wird verworfen.
- Modulgrenzen: `workshop` spricht mit `knowledge` nur über das Event `KbProposalsSuggested`.

## Review Focus

1. Leere oder nur aus Leerzeichen bestehende KI-Antworten (`recommendedAnswer`, Quellen) crashen nicht und werden als leer gespeichert.
2. Eine Quelle mit `kb:`-ID aus einem fremden Projekt wird verworfen, auch wenn der Eintrag existiert.
3. Doppelte Zustellung desselben Vorschlags-Events erzeugt keinen doppelten PROPOSED-Eintrag.
4. Ein Grill-Schritt ohne `withDocs` erzeugt keine Wissensvorschläge.
5. Eine Spec-Anforderung mit nur ungültigen Quellen erscheint als Annahme, nicht mit leerer Quellenliste ohne Hinweis.

---

### Task 1: Quellenfilter (rein, testbar)

**Files:**
- Create: `backend/src/main/java/de/acme/speclab/spec/application/SpecSourceFilter.java`
- Test: `backend/src/test/java/de/acme/speclab/spec/application/SpecSourceFilterTest.java`

**Interfaces:**
- Produces: `static List<String> valid(List<String> raw, Set<UUID> knowledgeIds)` → nur gültige, deduplizierte Quellen in Eingabereihenfolge, maximal 8 Einträge.

- [x] **Step 1: Write the failing test**

```java
@Test void keepsKnownKnowledgeIdsAndCodeRefsOnly() {
    UUID known = UUID.randomUUID();
    List<String> out = SpecSourceFilter.valid(
        List.of("kb:" + known, "kb:" + UUID.randomUUID(), "backend/Foo.java:42", "frei erfunden", "kb:kaputt", " ", "backend/Foo.java:42"),
        Set.of(known));
    assertThat(out).containsExactly("kb:" + known, "backend/Foo.java:42");
}

@Test void nullAndEmptyInputGiveEmptyList() {
    assertThat(SpecSourceFilter.valid(null, Set.of())).isEmpty();
}
```

- [x] **Step 2: Run to verify failure**

Run: `cd backend && ./mvnw test -Dtest=SpecSourceFilterTest`
Expected: FAIL, class not found.

- [x] **Step 3: Implement** `SpecSourceFilter` as a `final` class with private constructor. Regex for code refs: `^[\w./-]+\.[A-Za-z0-9]+:\d+$`. Regex for KB refs: `^kb:[0-9a-fA-F-]{36}$` with a check against `knowledgeIds`. Trim, skip blanks, `distinct()`, `limit(8)`.

- [x] **Step 4: Run to verify pass**

Run: `cd backend && ./mvnw test -Dtest=SpecSourceFilterTest`
Expected: PASS

- [x] **Step 5: Commit**

```bash
git add backend/src/main/java/de/acme/speclab/spec/application/SpecSourceFilter.java backend/src/test/java/de/acme/speclab/spec/application/SpecSourceFilterTest.java
git commit -m "feat(spec): add source filter for spec requirements"
```

---

### Task 2: Quellen und Annahmen speichern und ausgeben

**Files:**
- Create: `backend/src/main/resources/db/migration/V19__sdlc_welle4.sql`
- Modify: `backend/src/main/java/de/acme/speclab/spec/domain/Requirement.java` (Feld `sources`, JSON-Konverter wie `Scenario.decisionTopics`, Getter)
- Modify: `backend/src/main/java/de/acme/speclab/spec/domain/SpecVersion.java` (Feld `assumptions`, `setTexts` erhält `assumptions`-Parameter überladen; `copyAsNext` kopiert beides)
- Modify: `backend/src/main/java/de/acme/speclab/spec/application/SpecDraft.java` (`RequirementDraft` + `List<String> sources`; `SpecDraft` + `List<String> assumptions`)
- Modify: `backend/src/main/java/de/acme/speclab/spec/application/SpecService.java` (`applyDraft`: Quellen über `SpecSourceFilter.valid(...)` filtern; Anforderungen ohne gültige Quelle → Text in `assumptions`; Knowledge-IDs über `KnowledgeContext`-Port bzw. neuen Lookup, nur Projekt-Einträge `ACCEPTED`)
- Modify: `backend/src/main/java/de/acme/speclab/spec/application/SpecMarkdown.java` (Zeile „Quellen: …“ je Anforderung, Abschnitt „## Annahmen“ wenn nicht leer)
- Modify: `backend/src/main/resources/prompts/generate-spec.md` (Regel: jede Anforderung nennt Quellen aus `<wissensbasis>`/`<code>`-Ausschnitten im Format `kb:<id>` oder `Pfad:Zeile`; unbelegtes in `assumptions`)
- Test: `backend/src/test/java/de/acme/speclab/spec/SpecSourcesTest.java`

**Interfaces:**
- Consumes: `SpecSourceFilter.valid(List<String>, Set<UUID>)`
- Produces: `Requirement.getSources(): List<String>`, `SpecVersion.getAssumptions(): List<String>`, `SpecDraft.assumptions()`, `SpecDraft.RequirementDraft.sources()`

- [x] **Step 1: Write the failing test** (`SpecSourcesTest`, Spring Boot test with Testcontainers, pattern from `SpecServiceTest`)

```java
@Test void unsourcedRequirementBecomesAssumption() {
    SpecView v = specs.applyDraft(workItemId, new SpecDraft("w", "x",
        List.of(new RequirementDraft("core", "Retry", "Das System SHALL retry.", List.of(scenario)),
                ),                                  // sources: List.of("kb:" + foreignId) -> invalid
        "- a", List.of("t")), "lena").stored();
    assertThat(v.assumptions()).contains("Das System SHALL retry.");
    assertThat(v.requirements().get(0).sources()).isEmpty();
}
@Test void validSourcesArePersistedAndRendered() { /* kb:<own accepted id> survives; SpecMarkdown contains "Quellen: kb:<id>" */ }
```

- [x] **Step 2: Run to verify failure**

Run: `cd backend && ./mvnw test -Dtest=SpecSourcesTest`
Expected: FAIL (compile errors on new fields).

- [x] **Step 3: Implement migration and fields**

```sql
-- SDLC Welle 4: Quellen je Anforderung und Annahmen je Spec-Version
ALTER TABLE requirement ADD COLUMN sources jsonb NOT NULL DEFAULT '[]'::jsonb;
ALTER TABLE spec_version ADD COLUMN assumptions jsonb NOT NULL DEFAULT '[]'::jsonb;
ALTER TABLE workshop_message ADD COLUMN recommended_answer varchar(2000);
```

Use `@Convert(converter = JsonListConverter.class) @ColumnTransformer(write = "?::jsonb")` like `Scenario`. Requirement constructor takes `List<String> sources`; `SpecVersion.addRequirement` gains an overload with sources.

- [x] **Step 4: Implement `applyDraft` wiring, `copyAsNext`, `SpecMarkdown`, prompt rule.**
  Knowledge-ID lookup: add a method `Set<UUID> acceptedIds(UUID projectId)` to `KnowledgeService` (`ACCEPTED` only) and call it from `SpecService` via the `knowledge` public API. Verify with `ModularityTest` after this step.

- [x] **Step 5: Run tests**

Run: `cd backend && ./mvnw test -Dtest=SpecSourcesTest,ModularityTest,SpecServiceTest,SpecApiTest`
Expected: PASS

- [x] **Step 6: Commit**

```bash
git add -A backend/src
git commit -m "feat(spec): persist requirement sources and assumptions"
```

---

### Task 3: Empfohlene Antwort je Grill-Frage

**Files:**
- Modify: `backend/src/main/java/de/acme/speclab/workshop/application/QuestionTurn.java` (+ `String recommendedAnswer`)
- Modify: `backend/src/main/java/de/acme/speclab/workshop/application/ValidatedTurn.java` (+ `String recommendedAnswer`)
- Modify: `backend/src/main/java/de/acme/speclab/workshop/application/QuestionEngine.java` (`validate`: `recommendedAnswer` trimmen, max 2000, leer → null)
- Modify: `backend/src/main/java/de/acme/speclab/workshop/domain/WorkshopMessage.java` (+ Feld `recommendedAnswer`, `ai(...)` erhält Parameter)
- Modify: `backend/src/main/java/de/acme/speclab/workshop/application/MessageView.java` (+ `String recommendedAnswer`) und `WorkshopService.messageView`
- Modify: `backend/src/main/resources/prompts/understand.md` and `challenge.md` (Feld `recommendedAnswer`: eine kurze Empfehlung, die die Person übernehmen oder ändern kann; leer, wenn keine sinnvoll ist)
- Test: `backend/src/test/java/de/acme/speclab/workshop/QuestionEngineTest.java` (new test), `WorkshopServiceTest` (persisted)

**Interfaces:**
- Produces: `ValidatedTurn.recommendedAnswer()`, `MessageView.recommendedAnswer()`

- [x] **Step 1: Write the failing test**

```java
@Test
void blankRecommendationBecomesNull() {
    gw.answers.push(new QuestionTurn(null, null, List.of(), null, "Wie viele Versuche?", List.of("1","2"),
            List.of(), "  ", false));
    assertThat(engine.next(ctx(1)).recommendedAnswer()).isNull();
}
@Test
void recommendationIsKeptTrimmed() {
    gw.answers.push(new QuestionTurn(null, null, List.of(), null, "Wie viele Versuche?", List.of("1","2"),
            List.of(), " 3 Versuche ", false));
    assertThat(engine.next(ctx(1)).recommendedAnswer()).isEqualTo("3 Versuche");
}
```

- [x] **Step 2: Run to verify failure**

Run: `cd backend && ./mvnw test -Dtest=QuestionEngineTest`
Expected: FAIL (constructor arity / missing method).

- [x] **Step 3: Implement** the fields and the validate logic; constructor arities of existing tests will change — update them in the same step (`turn(...)` helper in `QuestionEngineTest`).

- [x] **Step 4: Run tests**

Run: `cd backend && ./mvnw test -Dtest=QuestionEngineTest,WorkshopServiceTest,WorkshopApiTest`
Expected: PASS

- [x] **Step 5: Commit**

```bash
git add -A backend/src
git commit -m "feat(workshop): recommend an answer for each grill question"
```

---

### Task 4: `/grill-with-docs` schlägt Wissen vor

**Files:**
- Create: `backend/src/main/java/de/acme/speclab/workshop/KbProposalsSuggested.java` (Event: `UUID workItemId, UUID projectId, List<Proposal> proposals, String personaId`; `record Proposal(String kind, String title, String text)`)
- Modify: `backend/src/main/java/de/acme/speclab/workshop/application/QuestionTurn.java` (+ `List<Proposal> kbProposals`)
- Modify: `backend/src/main/java/de/acme/speclab/workshop/application/QuestionEngine.java` (`validate` filtert: nur `GLOSSARY`/`DECISION`, Titel/Text nicht leer, max 3)
- Modify: `backend/src/main/java/de/acme/speclab/workshop/application/WorkshopService.java` (`nextQuestion(sessionId, who, withDocs)`: wenn `withDocs` und Vorschläge vorhanden → `events.publishEvent(new KbProposalsSuggested(...))` nach dem Speichern)
- Modify: `backend/src/main/java/de/acme/speclab/workshop/api/WorkshopController.java` (Query-Parameter `withDocs`, default false)
- Create: `backend/src/main/java/de/acme/speclab/knowledge/application/KbProposalListener.java` (`@ApplicationModuleListener` ruft `KnowledgeService.propose(projectId, title, kind, text, personaId, workItemId, null)`)
- Test: `backend/src/test/java/de/acme/speclab/knowledge/application/KbProposalListenerTest.java`, `WorkshopServiceTest` (no event without withDocs)

**Interfaces:**
- Consumes: `KnowledgeService.propose(UUID, String, KnowledgeKind, String, String, UUID, UUID)`
- Produces: `KbProposalsSuggested` event

- [x] **Step 1: Write the failing test**

```java
@Test
void proposalsBecomeProposedKnowledgeOnce() {
    listener.on(new KbProposalsSuggested(workItemId, projectId, List.of(
        new Proposal("GLOSSARY", "Retry", "Wiederholung eines fehlgeschlagenen Zahlungsversuchs")), "lena"));
    listener.on(sameEvent);   // duplicate delivery
    assertThat(knowledge.listProposals(projectId)).hasSize(1);
    assertThat(knowledge.listProposals(projectId).get(0).getStatus()).isEqualTo(KnowledgeStatus.PROPOSED);
}
```

- [x] **Step 2: Run to verify failure**

Run: `cd backend && ./mvnw test -Dtest=KbProposalListenerTest`
Expected: FAIL.

- [x] **Step 3: Implement.** Duplicate protection: before `propose`, skip when a `PROPOSED` entry with same project, title and origin work item exists (new repository method `existsByProjectIdAndTitleAndOriginWorkItemIdAndStatus`, or check via `listProposals`). Listener runs `@ApplicationModuleListener` (transactional, async-safe).

- [x] **Step 4: Run tests**

Run: `cd backend && ./mvnw test -Dtest=KbProposalListenerTest,WorkshopServiceTest,ModularityTest`
Expected: PASS

- [x] **Step 5: Commit**

```bash
git add -A backend/src
git commit -m "feat(workshop): propose glossary and decision entries in grill-with-docs mode"
```

---

### Task 5: Frontend – Empfehlung, Modus „mit Doku“, Quellen und Annahmen

**Files:**
- Modify: `frontend/src/api/` (regenerate via `npm run api:gen` with backend running, or hand-update the types for `recommendedAnswer`, `sources`, `assumptions`, and `withDocs` query)
- Modify: `frontend/src/features/workshop/` (Grill-Frage: Empfehlung mit Button „Empfehlung übernehmen“ setzt das Antwortfeld; Schalter „mit Doku“ setzt `withDocs=true`)
- Modify: `frontend/src/features/spec/` (Anzeige „Quellen“ je Anforderung, Abschnitt „Annahmen“)
- Test: `frontend/src/features/workshop/*.test.tsx` (Vitest), axe check on new controls

**Interfaces:**
- Consumes: backend DTOs from Tasks 2–4.

- [x] **Step 1: Write failing Vitest tests** for: recommendation button fills the answer input; `withDocs` toggle is sent as query parameter; spec view lists assumptions.

- [x] **Step 2: Run to verify failure**

Run: `cd frontend && npm run test -- workshop spec`
Expected: FAIL.

- [x] **Step 3: Implement** the components and API client changes.

- [x] **Step 4: Run tests and build**

Run: `cd frontend && npm run lint && npm run test && npm run build`
Expected: all green, 0 errors.

- [x] **Step 5: Commit**

```bash
git add -A frontend/src
git commit -m "feat(frontend): show grill recommendations, docs mode and spec sources"
```

---

### Task 6: Verifikation und Abschluss

- [x] **Step 1: Full backend suite**

Run: `cd backend && ./mvnw verify`
Expected: BUILD SUCCESS, all tests green.

- [x] **Step 2: Frontend suite**

Run: `cd frontend && npm run lint && npm run test && npm run build`
Expected: green.

- [x] **Step 3: Plan status** — mark completed steps in this file and link to the design.

- [x] **Step 4: Commit**

```bash
git add docs/superpowers/plans/2026-10-19-speclab-sdlc-welle4-grill-quellen.md
git commit -m "docs(plans): mark SDLC Welle 4 steps complete"
```
