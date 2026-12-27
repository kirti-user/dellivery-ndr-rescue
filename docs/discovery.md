# Discovery note: Dellivery NDR Rescue

## 1. Problem
About 18% of cash-on-delivery (COD) shipments fail on the first attempt (NDR). The desk reaches only about 35% of those customers, usually after the parcel is already marked for return. Each return to origin (RTO) costs the brand ₹150–200, and brands are leaving over RTO rates.

## 2. Users
Customers (quick fix in their language), the 40-person NDR desk in Gurugram (visibility and takeover), the ops head (rescues and their cost), the TMS engineer (no duplicate bookings) and brands (fewer returns, no unapproved promises).

## 3. Process
**Today:** delivery fails → desk calls from a spreadsheet → reaches about 35%, often too late → parcel returns.

**Proposed:** NDR arrives → agent messages within 30 minutes → collects and confirms the fix → writes to the TMS → desk handles exceptions.

| Failure reason | Share of sample events | Agent goal |
|---|---|---|
| Customer not reachable | 38% | New date and slot |
| Address issue | 23% | House number, landmark, serviceable pincode |
| Future delivery requested | 14% | Confirm date and slot |
| Refused | 13% | Understand why; reschedule or confirm RTO |
| COD not ready | 12% | Switch to prepaid, or reschedule |

Languages: English, Hinglish, Hindi and Tamil. About 31% of the 2,000 sample events have no preferred language.

## 4. Success metrics
| Metric | Definition | Target / baseline |
|---|---|---|
| RTO rate (primary) | RTOs ÷ shipments, pilot brands | 31% → below 24% in 4 weeks |
| Re-attempt success | Delivered ÷ agent-booked re-attempts | Above 70% |
| Time to resolve | Median, failed attempt to outcome written | Under 2 hours |
| Time to first message | Failed attempt to first message | Within 30 minutes |
| Contact rate | Customers who reply ÷ NDR events | Desk reaches about 35% today |
| Rescued % | Shipments with a new slot, fixed address or prepaid switch ÷ NDR events | Baseline in week 1 |
| Cost per rescue | AI and messaging cost ÷ rescued shipments | At most ₹10 |
| Safety | Duplicate bookings, messages after STOP, unapproved promises | Zero |

A booked re-attempt is not yet a delivery. Rescued % is an early signal; final success needs delivery status from the TMS.

## 5. Scope
**In scope (5 days)**
- Polling (webhook not built) and a TMS client with retries, rate limiting, pagination and idempotent writes.
- Web chat agent for all five reasons in four languages, with confirmation before any write.
- Re-attempt, address, prepaid, RTO and opt-out write-backs, with a timeline per shipment.
- One reminder, then handover to the desk.
- Ops console with filters, takeover and metrics.
- Keeping personal data out of logs, STOP handling, polite closing on abuse.

**Out of scope**
- Real WhatsApp Business integration (web chat stands in).
- Outbound voice calls.
- Refunds, discounts, free delivery or complaints: the agent makes no promise and offers the desk.
- Payment collection (the TMS sends the link).
- Changes to the TMS or courier app.

## 6. Rules the agent must follow
Re-attempts run from today to 3 days ahead (IST), never Sunday, in morning, afternoon or evening slots. Check the pincode before writing an address. If a customer insists they never ordered, mark RTO. On STOP, opt out and never message again. No customer phone numbers or addresses in third-party AI prompts or logs.

## 7. Risks
| Risk | Mitigation |
|---|---|
| A write succeeds but the response is lost, causing a double booking | Stable Idempotency-Key; database allows one live write of each type per NDR |
| TMS errors and 30 requests/minute slow the agent | Backoff, honour Retry-After, give writes priority over polling |
| Webhook drops events | Poll only; deduplicate on NDR ID |
| Personal data reaches a third party | No AI model is used; no personal data is sent to one |
| Wrong date or intent understood | Echo back and confirm; repeat the question; the desk can take over |
| Model invents a promise | Customer replies come from fixed templates |

Sample conversations are highly templated, so we add messier test cases of our own.

## 8. Assumptions and open questions
- Reminder after 60 minutes without a reply (confirm with Ritu).
- No quiet hours in the sandbox; needed before real rollout (Ritu, Legal).
- The 31% RTO baseline applies to the pilot brands (Ritu).
- Delivery and payment status may not be available (Karan).
- Opt-out applies to the phone number across all brands (Legal).

## 9. Week 1 of a real rollout
Track contact rate, outcomes by reason and language, takeovers, wrong actions and cost per rescue. Compare RTO with a holdout group handled by the desk.