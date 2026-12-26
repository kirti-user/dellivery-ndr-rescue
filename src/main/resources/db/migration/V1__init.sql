-- tenant_ref is a hash of the TMS key; the key itself is never stored.
create table shipment (
    tenant_ref     text not null,
    awb            text not null,
    ndr_id         text not null,
    brand          text not null,
    reason_code    text not null,
    attempt_no     int  not null,
    attempted_at   timestamptz not null,
    payment_mode   text not null,
    customer_name  text,
    phone          text,
    phone_hash     text,
    language       text,
    address_line1  text,
    city           text,
    pincode        text,
    primary key (tenant_ref, awb)
);

create table conversation (
    id              uuid primary key,
    tenant_ref      text not null,
    awb             text not null,
    ndr_id          text not null,
    state           text not null check (state in
        ('AWAITING_REPLY','COLLECTING','CONFIRMING','WRITING',
         'RESOLVED','NO_REPLY_HANDOFF','CLOSED','OPTED_OUT')),
    language        text,
    pending         jsonb,
    outcome         text,
    human_takeover  boolean not null default false,
    reminder_sent_at timestamptz,
    created_at      timestamptz not null default now(),
    resolved_at     timestamptz,
    unique (tenant_ref, ndr_id),
    foreign key (tenant_ref, awb) references shipment
);

create table message (
    id              bigint generated always as identity primary key,
    conversation_id uuid not null references conversation,
    sender          text not null check (sender in ('AGENT','CUSTOMER','OPS')),
    body            text not null,
    created_at      timestamptz not null default now()
);

create table timeline_event (
    id          bigint generated always as identity primary key,
    tenant_ref  text not null,
    awb         text not null,
    event_type  text not null,
    detail      jsonb not null default '{}',
    created_at  timestamptz not null default now()
);
create index on timeline_event (tenant_ref, awb, id);

create table write_log (
    idempotency_key text primary key,
    tenant_ref      text not null,
    awb             text not null,
    action          text not null,
    payload         jsonb not null,
    status          text not null check (status in ('PENDING','DONE','FAILED')),
    attempts        int not null default 0,
    created_at      timestamptz not null default now()
);

create table opt_out (
    phone_hash  text primary key,
    created_at  timestamptz not null default now()
);
