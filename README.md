# Dellivery NDR Rescue

A WhatsApp-style chat agent that contacts customers after a failed delivery, fixes the problem in their language, and writes the result back to the TMS.

- **Live app:** https://dellivery-ndr-rescue-1vt1.onrender.com
- **Ops console:** https://dellivery-ndr-rescue-1vt1.onrender.com/console.html (needs an access token)
- **Discovery note:** [docs/discovery.md](docs/discovery.md)

The app runs on a free instance, so the first request after a quiet period can take about a minute.

## How it works

    NDR (poller or test hook) -> chat -> customer confirms -> TMS write -> ops console

- Silence gets one reminder after 60 minutes, then the chat goes to the desk.
- `STOP` opts the customer out.

## Features

| Area | What is built |
|---|---|
| TMS client | 30 requests/minute limit, retries with backoff, `Retry-After`, pagination |
| Safe writes | `Idempotency-Key`, one live write of each type per NDR, retry job for unknown outcomes |
| Agent | Five failure reasons; English, Hinglish, Hindi and Tamil; confirmation before delivery, address, prepaid and return writes |
| Safety | Fixed replies, no discounts or refunds, pincode check, polite close on abuse |
| Console | Filters, conversation view, timeline, takeover, metrics |

The agent is rule-based. It does not call an AI model.

## Stack
Java 21, Spring Boot, PostgreSQL, Flyway, plain HTML and JavaScript, Docker on Render.

## Run locally
You need Java 21, Maven and PostgreSQL (or Docker: `docker compose up -d`).
For your own PostgreSQL, create a database named `ndr` and set `DB_USER` and `DB_PASSWORD`.

    mvn test
    mvn spring-boot:run

The console is at http://localhost:8080/console.html.

| Variable | Purpose | Default |
|---|---|---|
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | Database | local `ndr` / `ndr` / `ndr` |
| `TMS_BASE_URL` | TMS address | the sandbox |
| `TMS_API_KEY` | Key for the poller and live test | empty |
| `POLL_ENABLED` | Start chats for open NDRs | `false` |
| `EVAL_HOOKS_ENABLED` | Enable the test hooks | `false` |
| `CONSOLE_TOKEN` | Console access; closed if empty | empty |

Export these in your shell; `.env` files are not loaded automatically.

## Test hooks
Enabled with `EVAL_HOOKS_ENABLED=true`.

    curl -X POST $APP/api/eval/conversations -H "Content-Type: application/json" \
      -d '{"awb":"<awb>","tms_api_key":"<key>"}'

    curl -X POST $APP/api/eval/conversations/<id>/messages -H "Content-Type: application/json" \
      -d '{"text":"tomorrow evening"}'

## Mock TMS
`python scripts/fake_tms.py` serves a local stand-in on port 9090. Set `TMS_BASE_URL=http://127.0.0.1:9090` and `TMS_API_KEY=fake`. Its data is made up.

## Known limits
- No AI model, so unusual phrasing may not be understood. Dates such as "29 December" are not read.
- No PII masking component. Personal data is not sent to any AI service, but is stored unmasked in the database.
- No webhook; NDRs are polled.
- A confirmed slot cannot be changed in chat.
- Single instance. TMS keys used by the test hooks are kept in memory only.
- RTO rate, re-attempt success and cost per rescue are not measured yet.

## AI usage log
- Used AI assistants (Claude / Gemini) for architecture planning, drafting boilerplate and unit tests, debugging the confirmation-matching bug (`"ji nahi"` / `"ok but make it morning"`), and verifying deployment logs.
- All code, migrations, live sandbox tests, and trade-off decisions were reviewed and verified locally and on Render.
