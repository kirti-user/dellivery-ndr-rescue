# Verification plan

A step is finished only when its checks pass. Record the date and result.

| Step | Requirement | Check | Pass when | Result |
|---|---|---|---|---|
| 1 Skeleton | Engineering | `mvn test`, `scripts/verify-step1.sh` | All pass | |
| 2 Discovery note | M1 | Read against brief and transcript | Max 2 pages; users, process, metrics, scope, non-scope, risks | |
| 3 TMS client | M2 | Fake TMS returning 429, 500, lost response; read all pages | `mvn test`: TmsHttpTest passes; live read of all pages; 30/min never exceeded | |
| 4 Engine and hooks | M3, test hooks | Call both `/api/eval` routes with a sandbox key | Exact response shape; TMS shows the outcome | |
| 5 Languages and safety | M3, M6 | en, hi, hinglish, ta; STOP; abuse; discount; bad pincode; no reply | Right outcome; no PII in prompts or logs; one reminder | |
| 6 Write-back | M4 | Send the same "yes" twice; restart mid-write | No second reschedule; full timeline | |
| 7 Console | M5 | Filter, take over, resolve by hand | Agent stays silent during takeover; metrics match database | |
| 8 Eval | G1 | Run 300 samples plus our own messy cases | Accuracy per action and language, cost per rescue | |
| 9 Deploy | All | Run test hooks against the live URL | Same results as local | |
