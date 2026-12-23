-- Goals & Career (docs/data-model-v1.md).

-- Shared by all users, with fixed values in V1. The id is readable and stable, so it goes straight into the API.
create table career_tracks (
    id         text    not null,
    name       text    not null,
    sort_order integer not null,
    constraint career_tracks_pkey primary key (id),
    constraint career_tracks_id_format check (id ~ '^[a-z0-9]+(-[a-z0-9]+)*$')
);

insert into career_tracks (id, name, sort_order) values
    ('fde-ai-engineer', 'FDE/AI Engineer', 1),
    ('software-engineer', 'Software Engineer', 2);

create table goals (
    id              uuid not null default gen_random_uuid(),
    user_id         uuid not null,
    career_track_id text not null,
    title           text not null,
    description     text,
    priority        text not null,
    target_date     date,
    constraint goals_pkey primary key (id),
    -- Also the index for "goals of a user", and the target for composite foreign keys.
    constraint goals_user_id_id_key unique (user_id, id),
    constraint goals_user_id_fkey foreign key (user_id) references users (id) on delete cascade,
    constraint goals_career_track_id_fkey foreign key (career_track_id) references career_tracks (id),
    constraint goals_title_not_blank_check check (btrim(title) <> ''),
    constraint goals_priority_check check (priority in ('HIGH', 'MEDIUM', 'LOW'))
);
