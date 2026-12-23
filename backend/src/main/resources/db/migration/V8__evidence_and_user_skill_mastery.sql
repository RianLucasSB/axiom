-- Mastery & Evidence (docs/data-model-v1.md, ADR-0003): Evidence is an immutable history and Mastery State is a
-- projection of it. How the state is derived from Evidence is application code, not schema.

create table evidence (
    id           uuid        primary key default gen_random_uuid(),
    user_id      uuid        not null,
    skill_id     bigint      not null,
    type         text        not null,
    -- Logical source_ref: table and id of the row that originated it. Not a foreign key, because the table varies.
    -- Null when there is no such row (a Diagnostic answer has no table of its own).
    source_table text,
    source_id    text,
    summary      text        not null,
    recorded_at  timestamptz not null default now(),
    -- Cascade is the only way to remove Evidence: see evidence_reject_delete below.
    constraint evidence_user_id_fkey foreign key (user_id) references users (id) on delete cascade,
    constraint evidence_skill_id_fkey foreign key (skill_id) references skills (id),
    -- Target of the composite foreign key in user_skill_mastery.
    constraint evidence_user_id_skill_id_id_key unique (user_id, skill_id, id),
    constraint evidence_type_check
        check (type in ('DIAGNOSTIC', 'ASSESSMENT_RESULT', 'SELF_EXPLANATION', 'PRACTICAL_APPLICATION')),
    constraint evidence_source_ref_check check ((source_table is null) = (source_id is null)),
    constraint evidence_summary_not_empty_check check (summary <> '')
);

-- "Evidence of a Skill, latest first".
create index evidence_user_id_skill_id_recorded_at_idx on evidence (user_id, skill_id, recorded_at desc);

create function evidence_reject_change() returns trigger language plpgsql as $$
begin
    raise exception 'evidence is immutable: % is not allowed', tg_op
        using errcode = 'restrict_violation', hint = 'Record a new evidence instead (ADR-0003).';
end;
$$;

create trigger evidence_reject_update before update on evidence
    for each row execute function evidence_reject_change();

create trigger evidence_reject_truncate before truncate on evidence
    for each statement execute function evidence_reject_change();

-- Deleting a user erases all their data, Evidence included. The cascade runs after the users row is gone, so
-- "the owner no longer exists" identifies it. While the owner exists, no DELETE goes through, and there is no flag or
-- setting the application could use to get around it.
create function evidence_reject_delete_of_existing_user() returns trigger language plpgsql as $$
begin
    if exists (select 1 from users where id = old.user_id) then
        raise exception 'evidence is immutable: DELETE is not allowed'
            using errcode = 'restrict_violation', hint = 'Evidence is only removed along with its user (ADR-0003).';
    end if;
    return old;
end;
$$;

create trigger evidence_reject_delete before delete on evidence
    for each row execute function evidence_reject_delete_of_existing_user();

create table user_skill_mastery (
    user_id          uuid        not null,
    skill_id         bigint      not null,
    state            text        not null,
    -- Never null: a Mastery State without Evidence cannot be stored. No row means Not Started.
    last_evidence_id uuid        not null,
    updated_at       timestamptz not null default now(),
    constraint user_skill_mastery_pkey primary key (user_id, skill_id),
    -- Composite: the Evidence must be of the same user and the same Skill. It also covers the references to users and
    -- skills, and its cascade only happens when the user is deleted.
    constraint user_skill_mastery_last_evidence_id_fkey foreign key (user_id, skill_id, last_evidence_id)
        references evidence (user_id, skill_id, id) on delete cascade,
    constraint user_skill_mastery_state_check
        check (state in ('NOT_STARTED', 'LEARNING', 'NEEDS_REINFORCEMENT', 'MASTERED'))
);
