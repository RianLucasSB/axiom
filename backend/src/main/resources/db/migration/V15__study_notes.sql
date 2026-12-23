-- Study Notes of each user (docs/data-model-v1.md, "Knowledge").
-- Design notes: src/main/java/com/axiom/knowledge/README.md

create table study_notes (
    id               uuid        not null default gen_random_uuid(),
    user_id          uuid        not null,
    topic_id         bigint,
    study_session_id uuid,
    type             text        not null,
    -- Plain markdown, exactly as written. The length limit is a matter of UX and lives in the API.
    content          text        not null,
    created_at       timestamptz not null default now(),
    constraint study_notes_pkey primary key (id),
    constraint study_notes_user_id_fkey foreign key (user_id) references users (id) on delete cascade,
    -- No "on delete" action on these two: deleting a Topic or a session that has notes must fail, not lose them.
    constraint study_notes_topic_id_fkey foreign key (topic_id) references topics (id),
    -- Composite, so that a note cannot point to someone else's session.
    constraint study_notes_study_session_id_fkey foreign key (user_id, study_session_id)
        references study_sessions (user_id, id),
    constraint study_notes_topic_or_session_check check (topic_id is not null or study_session_id is not null),
    constraint study_notes_type_check check (type in ('SUMMARY', 'EXPLANATION', 'QUESTION', 'EXAMPLE')),
    constraint study_notes_content_not_blank_check check (btrim(content, E' \t\r\n') <> '')
);

-- "Notes of a user in a Topic" and "in a session", newest first.
create index study_notes_user_id_topic_id_idx on study_notes (user_id, topic_id, created_at);
create index study_notes_user_id_study_session_id_idx on study_notes (user_id, study_session_id, created_at);
-- For the foreign key check when a Topic is deleted, which looks at every user.
create index study_notes_topic_id_idx on study_notes (topic_id);
