alter table write_log add column ndr_id text not null default '';

-- At most one live write of each kind per NDR.
create unique index write_log_one_per_ndr
    on write_log (tenant_ref, awb, ndr_id, action) where status <> 'FAILED';
