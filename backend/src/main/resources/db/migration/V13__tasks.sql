-- Tasks: items of the daily and weekly checklist (FR-08, docs/data-model-v1.md, "Learning Execution").
-- Design notes: src/main/java/com/axiom/execution/README.md

create table tasks (
    id                 uuid        not null default gen_random_uuid(),
    user_id            uuid        not null,
    date               date        not null,
    title              text        not null,
    -- Null for a standalone Task.
    source_activity_id bigint,
    status             text        not null default 'PENDING',
    -- Only orders the Tasks of a day.
    created_at         timestamptz not null default now(),
    constraint tasks_pkey primary key (id),
    constraint tasks_user_id_fkey foreign key (user_id) references users (id) on delete cascade,
    -- No action on delete: an Activity that is in someone's plan cannot be deleted.
    constraint tasks_source_activity_id_fkey foreign key (source_activity_id) references activities (id),
    -- An Activity enters each day once. Nulls are distinct, so standalone Tasks are not limited. Also the index for
    -- "Tasks of a user between two dates".
    constraint tasks_user_id_date_source_activity_id_key unique (user_id, date, source_activity_id),
    constraint tasks_title_not_blank_check check (btrim(title) <> ''),
    constraint tasks_status_check check (status in ('PENDING', 'DONE'))
);

-- Serves the foreign key.
create index tasks_source_activity_id_idx on tasks (source_activity_id);
