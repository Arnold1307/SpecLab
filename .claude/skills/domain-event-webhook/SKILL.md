---
name: domain-event-webhook
description: "SpecLab-Ereignis ergänzen oder nach außen geben – Domain Event, WebhookEventType, Zustellung, Signatur, Lodestar-Ereignis, sdlc-event."
---

# Domain event and webhook

1. Put the event record in `shared/events`. Carry ids and facts, not entities or person data the receiver does not need.
2. Publish inside the transaction of the change. A rollback must also remove the delivery.
3. To expose it: constant plus `ALL` in `WebhookEventType`, a listener method in `WebhookEventListener`, and the selection in `frontend/src/api/webhookApi.ts` consumers. The type name and body are a public contract: add fields, never rename.
4. Delivery stays in `WebhookRelay`: retries with backoff, HMAC signature, no redirects. Targets pass `WebhookUrlPolicy`, checked again when sending.
5. Events between SDLC products (`sdlc-event/v1`) are defined in the sibling repo sdlc-contracts. Files under `contracts/lodestar` are a snapshot and come from its sync tool.

Done when tests cover enqueue, rollback, retry and signature, and `ModularityTest` passes.
