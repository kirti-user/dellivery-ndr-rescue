# Architecture

## Flow

    TMS --> NdrPoller / test hooks --> ConversationService <--> Engine (rules)
                                          |        ^
                                          |        +--- customer chat, ops console
                                          v
                                     WriteService --> TmsHttp --> TMS
                                          |
                                      PostgreSQL

## Components
| Component | Responsibility |
|---|---|
| `tms/TmsHttp`, `RateLimiter` | Rate limit, retries with backoff, `Retry-After` |
| `tms/TmsClient` | TMS reads, pagination, endpoint calls |
| `tms/WriteService`, `Keys` | Records each write before sending it; idempotency key |
| `conversation/Engine`, `Messages` | Pure rules and fixed replies in four languages |
| `conversation/ConversationService` | State, persistence, timeline, retry of pending writes |
| `conversation/NdrPoller`, `ReminderJob` | Starts chats; one reminder, then desk handover |
| `conversation/EvalController` | Test hooks, enabled by environment variable |
| `web/ChatController`, `ConsoleController` | Customer chat and token-protected desk API |

## Data
`shipment`, `conversation`, `message`, `timeline_event`, `write_log`, `opt_out`. Schema changes are Flyway migrations.

## Conversation states
`AWAITING_REPLY` -> `COLLECTING` -> `CONFIRMING` -> `RESOLVED`.
Other states: `WRITING` (outcome unknown), `NEEDS_AGENT`, `NO_REPLY_HANDOFF`, `CLOSED`, `OPTED_OUT`.

## Key decisions
| Decision | Reason | Trade-off |
|---|---|---|
| Rules and fixed replies, no AI model | Predictable, cannot invent promises | Weaker on unusual phrasing |
| Write log before each TMS call | Survives lost responses and restarts | An extra database step |
| Same `Idempotency-Key` on retries | The TMS can ignore repeats | Relies on the TMS honouring it |
| Polling instead of webhook | Simple, no missed events from webhook drops | Slower pickup |
| Confirmation before writing (except STOP) | Avoids wrong bookings | One more message |

## Limits and next steps
- Single instance with a global lock; next: lock per conversation.
- Test-hook TMS keys are held in memory only.
- No shipment timeline check before writing.
- No AI fallback or PII masking layer; masking must come before any model is added.
