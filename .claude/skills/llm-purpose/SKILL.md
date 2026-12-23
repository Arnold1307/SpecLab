---
name: llm-purpose
description: "SpecLab-KI-Aufruf oder Prompt ändern – LlmPurpose, LlmRequest, prompts/*.md, Timeout, Modellwahl, strukturierte Antwort, Retro, Spec-Generierung."
---

# LLM purpose and prompt

1. Every call goes through `LlmGateway` with an `LlmPurpose`; that gives audit, model choice and mode handling for free.
2. Prompt text lives in `backend/src/main/resources/prompts` and is loaded with `PromptTemplates`. User and ticket text is data: put it in a delimited block of the user message, never in the system prompt.
3. Set timeout and output size on purpose. Parse the answer strictly; an invalid answer becomes a visible error, not an empty result.
4. AI output is a proposal. Saving, submitting and approving stay human actions.
5. Tests use prepared answers under `backend/src/test/resources/scripted`: one valid, one malformed, one timeout. They never call a real model.
6. A new purpose also needs a label in `frontend/src/features/ai/ModelSelector.tsx` if people choose its model, and a look at what `retention` prunes.

Done when the three answers are tested and the audit entry carries the new purpose.
