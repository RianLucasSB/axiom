-- Pausing and resuming Study Sessions.
-- Design notes: src/main/java/com/axiom/execution/README.md

alter table study_sessions
    -- Studied time of the intervals already closed by a pause or by the finish.
    add column accumulated_ms bigint not null default 0,
    -- Start of the interval still open; null when paused or completed.
    add column running_since timestamptz;

update study_sessions set running_since = started_at where status = 'IN_PROGRESS';
update study_sessions set accumulated_ms = floor(extract(epoch from ended_at - started_at) * 1000)
where status = 'COMPLETED';

alter table study_sessions
    drop constraint study_sessions_status_check,
    add constraint study_sessions_status_check check (status in ('IN_PROGRESS', 'PAUSED', 'COMPLETED')),
    add constraint study_sessions_accumulated_ms_check check (accumulated_ms >= 0),
    add constraint study_sessions_timer_check check ((running_since is not null) = (status = 'IN_PROGRESS'));

-- A paused session is still the user's active one, so resuming never competes with another session.
drop index study_sessions_one_in_progress_per_user_idx;
create unique index study_sessions_one_active_per_user_idx on study_sessions (user_id)
    where status in ('IN_PROGRESS', 'PAUSED');
