-- Activities of a Topic and their status per user (docs/data-model-v1.md, "Learning Execution").
-- Design notes: src/main/java/com/axiom/execution/README.md

-- Shared by all users, like the curriculum they are generated from: no user_id and no status here.
create table activities (
    id                         bigint generated always as identity primary key,
    topic_id                   bigint  not null,
    learning_resource_id       bigint,
    type                       text    not null,
    title                      text    not null,
    estimated_duration_minutes integer not null,
    priority                   text    not null,
    sort_order                 integer not null,
    constraint activities_topic_id_fkey foreign key (topic_id) references topics (id),
    constraint activities_learning_resource_id_fkey
        foreign key (learning_resource_id) references learning_resources (id),
    -- One generated Activity per resource: makes the generation idempotent.
    constraint activities_learning_resource_id_key unique (learning_resource_id),
    constraint activities_type_check
        check (type in ('COURSE', 'BOOK', 'VIDEO', 'ARTICLE', 'DOCS', 'PRACTICE')),
    constraint activities_estimated_duration_minutes_check check (estimated_duration_minutes > 0),
    constraint activities_priority_check check (priority in ('HIGH', 'MEDIUM', 'LOW'))
);

create index activities_topic_id_idx on activities (topic_id);

-- No row means NOT_STARTED.
create table user_activity_statuses (
    user_id     uuid   not null,
    activity_id bigint not null,
    status      text   not null,
    constraint user_activity_statuses_pkey primary key (user_id, activity_id),
    constraint user_activity_statuses_user_id_fkey foreign key (user_id) references users (id) on delete cascade,
    constraint user_activity_statuses_activity_id_fkey foreign key (activity_id) references activities (id),
    constraint user_activity_statuses_status_check check (status in ('NOT_STARTED', 'IN_PROGRESS', 'DONE'))
);
