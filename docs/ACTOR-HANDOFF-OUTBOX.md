# ACTOR handoff outbox

Spec export and handoff enqueue share the same database transaction. A rollback of the export also rolls back the queued handoff. The relay runs after commit; it never performs network I/O inside the export transaction.

## Runtime configuration

The handoff relay is disabled when `ACTOR_HANDOFF_TOKEN` is blank. Configure these values only in the target runtime:

| Variable | Purpose | Local Compose example |
| --- | --- | --- |
| `SPECLAB_HANDOFF_ACTOR_URL` | ACTOR base URL | `http://host.docker.internal:8082` |
| `SPECLAB_HANDOFF_TEAM_ID` | Destination ACTOR team/backlog UUID | `b1000000-0000-0000-0000-000000000001` |
| `ACTOR_HANDOFF_TOKEN` | ACTOR service credential, sent as `X-Actor-Handoff-Token` | empty by default; inject from a secret manager |
| `SPECLAB_HANDOFF_POLL_INTERVAL` | Relay poll interval | `PT5S` |

ACTOR's import endpoint is team-scoped, so this sender uses the configured team ID as its destination and does not send a separate tenant ID. Do not put a real token in `.env.example`, source control, or test fixtures.

## Relay and receipt policy

- Each poll claims up to ten due rows in a short database transaction using `FOR UPDATE SKIP LOCKED`. Concurrent application instances therefore claim different rows.
- Claims move to `SENDING`. Rows left in that state for more than two minutes can be reclaimed after a worker crash.
- Each claim increments `attempts`. Network calls happen after the claim transaction commits and carry the stable outbox event ID in `X-SDLC-Event-Id`; the ACTOR import is idempotent for that ID.
- A `2xx` response is successful only when its receipt is valid, has the same event ID, has a receiver and timestamp, and reports `accepted` or `duplicate`. Those receipts are saved and the row becomes `ACCEPTED`. A matching `rejected` receipt is saved as `REJECTED`. An absent, malformed, or mismatched receipt is retried; HTTP success alone never marks delivery successful.
- HTTP `429`, `5xx`, and transport/receipt errors are retried with exponential backoff, starting at two seconds and capped at five minutes. After five attempts the row becomes `FAILED` with a truncated diagnostic in `last_error`.
- Other `4xx` responses are permanent failures and become `REJECTED`; a structured rejection receipt is stored when available. HTTP `429` is explicitly treated as transient.

## Operator inspection

Inspect unresolved deliveries through a read-only query:

```sql
SELECT event_id, spec_version_id, status, attempts, next_attempt_at,
       last_error, receiver_receipt, created_at, updated_at
FROM actor_handoff_outbox
WHERE status IN ('PENDING', 'SENDING', 'REJECTED', 'FAILED')
ORDER BY created_at;
```

Do not reset a rejected or failed row without checking ACTOR first. A timeout can happen after ACTOR committed the import; retry with the same event ID and rely on ACTOR's duplicate receipt. No real ACTOR probe is claimed by local HTTP receiver tests.

## Remaining external acceptance

A real probe still needs the target ACTOR base URL, the destination team/backlog ID, a runtime-provided service token, and access to the target. Verify one accepted receipt, resend the same event and verify `duplicate`, then send a deliberately rejected fixture and verify the stored rejection receipt. Keep those runtime values and receipts out of Git.
