alter table write_log add column last_attempt_at timestamptz not null default now();

alter table conversation drop constraint conversation_state_check;
alter table conversation add constraint conversation_state_check check (state in
    ('AWAITING_REPLY','COLLECTING','CONFIRMING','WRITING',
     'RESOLVED','NEEDS_AGENT','NO_REPLY_HANDOFF','CLOSED','OPTED_OUT'));
