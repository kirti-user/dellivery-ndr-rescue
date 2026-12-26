#!/usr/bin/env bash
# Run from the project root while the app and local PostgreSQL are up.
export PGPASSWORD="${DB_PASSWORD:-ndr}"
DB_USER="${DB_USER:-ndr}"

fail=0
check() { if eval "$2" >/dev/null 2>&1; then echo "PASS  $1"; else echo "FAIL  $1"; fail=1; fi; }

check "App is healthy" "curl -sf localhost:8080/actuator/health | grep -q '\"status\":\"UP\"'"
for t in shipment conversation message timeline_event write_log opt_out; do
  check "Table $t exists" "psql -h localhost -U \"$DB_USER\" -d ndr -tAc \"select to_regclass('$t')\" | grep -qw $t"
done
check "Git repository exists" "git rev-parse --git-dir"
check ".env is ignored by git" "git check-ignore -q .env"
check "No TMS key in tracked files" "git rev-parse --git-dir && ! git grep -qE 'TMS_API_KEY=[A-Za-z0-9_-]{8,}'"
exit $fail