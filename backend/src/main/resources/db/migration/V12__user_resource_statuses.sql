-- Consumption status of each user on each Learning Resource (docs/data-model-v1.md, "Progresso do usuário sobre o
-- Curriculum"). Not Mastery: nothing here feeds a Skill's Mastery State, which comes only from Evidence (ADR-0003).
-- Design notes: src/main/java/com/axiom/curriculum/README.md

-- No row means NOT_STARTED.
create table user_resource_statuses (
    user_id     uuid   not null,
    resource_id bigint not null,
    status      text   not null,
    constraint user_resource_statuses_pkey primary key (user_id, resource_id),
    constraint user_resource_statuses_user_id_fkey foreign key (user_id) references users (id) on delete cascade,
    -- No "on delete cascade": deleting a Topic deletes its resources, and must fail instead of taking user data along.
    constraint user_resource_statuses_resource_id_fkey foreign key (resource_id) references learning_resources (id),
    constraint user_resource_statuses_status_check check (status in ('NOT_STARTED', 'IN_PROGRESS', 'DONE'))
);

-- Serves the foreign key; the primary key already serves "statuses of user X".
create index user_resource_statuses_resource_id_idx on user_resource_statuses (resource_id);
