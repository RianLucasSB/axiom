-- Curriculum hierarchy: Learning Track > Skill > Module > Topic (docs/data-model-v1.md, "Curriculum").
-- Shared by all users: no user_id here. Per-user state lives in its own tables.
-- Design notes: src/main/java/com/axiom/curriculum/README.md

create table learning_tracks (
    id         bigint generated always as identity primary key,
    slug       text    not null,
    title      text    not null,
    sort_order integer not null,
    constraint learning_tracks_slug_key unique (slug),
    constraint learning_tracks_slug_format check (slug ~ '^[a-z0-9]+(-[a-z0-9]+)*$')
);

create table skills (
    id                bigint generated always as identity primary key,
    learning_track_id bigint  not null,
    slug              text    not null,
    title             text    not null,
    description       text,
    sort_order        integer not null,
    constraint skills_learning_track_id_fkey foreign key (learning_track_id) references learning_tracks (id),
    constraint skills_slug_key unique (slug),
    constraint skills_slug_format check (slug ~ '^[a-z0-9]+(-[a-z0-9]+)*$')
);

create table modules (
    id         bigint generated always as identity primary key,
    skill_id   bigint  not null,
    slug       text    not null,
    title      text    not null,
    sort_order integer not null,
    constraint modules_skill_id_fkey foreign key (skill_id) references skills (id),
    constraint modules_slug_key unique (slug),
    constraint modules_slug_format check (slug ~ '^[a-z0-9]+(-[a-z0-9]+)*$')
);

create table topics (
    id              bigint generated always as identity primary key,
    module_id       bigint  not null,
    slug            text    not null,
    title           text    not null,
    difficulty      text    not null,
    estimated_hours integer not null,
    sort_order      integer not null,
    constraint topics_module_id_fkey foreign key (module_id) references modules (id),
    constraint topics_slug_key unique (slug),
    constraint topics_slug_format check (slug ~ '^[a-z0-9]+(-[a-z0-9]+)*$'),
    constraint topics_difficulty_check check (difficulty in ('FOUNDATIONAL', 'INTERMEDIATE', 'ADVANCED')),
    constraint topics_estimated_hours_check check (estimated_hours > 0)
);

-- Postgres does not index foreign keys by itself. These serve "children of X, in order".
create index skills_learning_track_id_sort_order_idx on skills (learning_track_id, sort_order);
create index modules_skill_id_sort_order_idx on modules (skill_id, sort_order);
create index topics_module_id_sort_order_idx on topics (module_id, sort_order);
