-- Activities created, edited and removed by a user (docs/data-model-v1.md, "Learning Execution").
-- Design notes: src/main/java/com/axiom/execution/README.md

-- Null for the shared Activities, generated from the curriculum. Those with an owner exist only for them.
alter table activities add column user_id uuid;
alter table activities add constraint activities_user_id_fkey
    foreign key (user_id) references users (id) on delete cascade;
-- The generation owns every Activity that comes from a resource.
alter table activities add constraint activities_owned_has_no_resource_check
    check (user_id is null or learning_resource_id is null);
create index activities_user_id_idx on activities (user_id);

-- What a user changed in a shared Activity. The shared row stays as it is for everyone else, and the generation, which
-- only writes to "activities", never undoes the change.
create table user_activity_overrides (
    user_id                    uuid    not null,
    activity_id                bigint  not null,
    -- Removed by the user.
    hidden                     boolean not null default false,
    type                       text,
    title                      text,
    estimated_duration_minutes integer,
    priority                   text,
    constraint user_activity_overrides_pkey primary key (user_id, activity_id),
    constraint user_activity_overrides_user_id_fkey foreign key (user_id) references users (id) on delete cascade,
    constraint user_activity_overrides_activity_id_fkey foreign key (activity_id) references activities (id),
    constraint user_activity_overrides_complete_check
        check (hidden or num_nulls(type, title, estimated_duration_minutes, priority) = 0),
    constraint user_activity_overrides_type_check
        check (type in ('COURSE', 'BOOK', 'VIDEO', 'ARTICLE', 'DOCS', 'PRACTICE')),
    constraint user_activity_overrides_estimated_duration_minutes_check check (estimated_duration_minutes > 0),
    constraint user_activity_overrides_priority_check check (priority in ('HIGH', 'MEDIUM', 'LOW'))
);

create index user_activity_overrides_activity_id_idx on user_activity_overrides (activity_id);

-- The Activities each user sees: the shared ones, with their own changes, and those they created. Every read on behalf
-- of a user goes through here, always filtered by user_id.
create view user_activities as
select u.id as user_id,
       a.id,
       a.topic_id,
       coalesce(o.type, a.type) as type,
       coalesce(o.title, a.title) as title,
       coalesce(o.estimated_duration_minutes, a.estimated_duration_minutes) as estimated_duration_minutes,
       coalesce(o.priority, a.priority) as priority,
       a.sort_order
from users u
join activities a on a.user_id is null or a.user_id = u.id
left join user_activity_overrides o on o.user_id = u.id and o.activity_id = a.id
where o.hidden is not true;
