-- Study Sessions of each user (docs/data-model-v1.md, "Learning Execution").
-- Design notes: src/main/java/com/axiom/execution/README.md

create table study_sessions (
    id                       uuid        not null default gen_random_uuid(),
    user_id                  uuid        not null,
    -- Always set: a session started from an Activity records the Topic the Activity had at that moment.
    topic_id                 bigint      not null,
    activity_id              bigint,
    status                   text        not null,
    planned_duration_minutes integer,
    actual_duration_minutes  integer,
    started_at               timestamptz not null,
    ended_at                 timestamptz,
    constraint study_sessions_pkey primary key (id),
    -- Target for composite foreign keys, e.g. a Study Note written during the session.
    constraint study_sessions_user_id_id_key unique (user_id, id),
    constraint study_sessions_user_id_fkey foreign key (user_id) references users (id) on delete cascade,
    constraint study_sessions_topic_id_fkey foreign key (topic_id) references topics (id),
    constraint study_sessions_activity_id_fkey foreign key (activity_id) references activities (id),
    constraint study_sessions_status_check check (status in ('IN_PROGRESS', 'COMPLETED')),
    constraint study_sessions_planned_duration_minutes_check check (planned_duration_minutes > 0),
    -- Zero is a session that lasted less than a minute.
    constraint study_sessions_actual_duration_minutes_check check (actual_duration_minutes >= 0),
    constraint study_sessions_ended_at_check check (ended_at >= started_at),
    constraint study_sessions_completed_check check (
        (ended_at is not null) = (status = 'COMPLETED')
        and (actual_duration_minutes is not null) = (status = 'COMPLETED'))
);

-- At most one session in progress per user, also under concurrent requests.
create unique index study_sessions_one_in_progress_per_user_idx on study_sessions (user_id)
    where status = 'IN_PROGRESS';
