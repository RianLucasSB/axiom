-- Topic details: prerequisites, learning objectives and learning resources (docs/data-model-v1.md, "Curriculum").
-- Shared by all users, like the hierarchy in V3: consumption status of a resource is per-user state, not stored here.
-- Design notes: src/main/java/com/axiom/curriculum/README.md

create table topic_prerequisites (
    topic_id              bigint not null,
    prerequisite_topic_id bigint not null,
    constraint topic_prerequisites_pkey primary key (topic_id, prerequisite_topic_id),
    constraint topic_prerequisites_topic_id_fkey foreign key (topic_id) references topics (id),
    constraint topic_prerequisites_prerequisite_topic_id_fkey
        foreign key (prerequisite_topic_id) references topics (id),
    constraint topic_prerequisites_not_self_check check (topic_id <> prerequisite_topic_id)
);

create table learning_objectives (
    id          bigint generated always as identity primary key,
    topic_id    bigint  not null,
    description text    not null,
    sort_order  integer not null,
    constraint learning_objectives_topic_id_fkey foreign key (topic_id) references topics (id)
);

create table learning_resources (
    id         bigint generated always as identity primary key,
    topic_id   bigint  not null,
    type       text    not null,
    title      text    not null,
    url        text,
    priority   text    not null,
    notes      text,
    sort_order integer not null,
    constraint learning_resources_topic_id_fkey foreign key (topic_id) references topics (id),
    constraint learning_resources_type_check
        check (type in ('COURSE', 'BOOK', 'VIDEO', 'ARTICLE', 'DOCS', 'PRACTICE')),
    constraint learning_resources_priority_check check (priority in ('PRIMARY', 'COMPLEMENTARY', 'PRACTICE')),
    constraint learning_resources_url_not_empty_check check (url <> '')
);

-- "Which topics depend on X"; the primary key already serves "prerequisites of X".
create index topic_prerequisites_prerequisite_topic_id_idx on topic_prerequisites (prerequisite_topic_id);
create index learning_objectives_topic_id_sort_order_idx on learning_objectives (topic_id, sort_order);
create index learning_resources_topic_id_sort_order_idx on learning_resources (topic_id, sort_order);
