-- Content progress of each user on each Topic (docs/data-model-v1.md, "Progresso do usuário sobre o Curriculum").
-- Not Mastery: nothing here feeds a Skill's Mastery State, which comes only from Evidence (ADR-0003).
-- Design notes: src/main/java/com/axiom/curriculum/README.md

create table user_topic_progress (
    user_id      uuid   not null,
    topic_id     bigint not null,
    status       text   not null,
    started_at   timestamptz,
    completed_at timestamptz,
    constraint user_topic_progress_pkey primary key (user_id, topic_id),
    constraint user_topic_progress_user_id_fkey foreign key (user_id) references users (id) on delete cascade,
    constraint user_topic_progress_topic_id_fkey foreign key (topic_id) references topics (id),
    constraint user_topic_progress_status_check check (status in ('NOT_STARTED', 'IN_PROGRESS', 'DONE')),
    constraint user_topic_progress_started_at_check check ((started_at is null) = (status = 'NOT_STARTED')),
    constraint user_topic_progress_completed_at_check check ((completed_at is not null) = (status = 'DONE'))
);

-- Serves the foreign key; the primary key already serves "progress of user X".
create index user_topic_progress_topic_id_idx on user_topic_progress (topic_id);
