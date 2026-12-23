-- Tells the English Track apart from the technical ones, whose workload it must never be added to (CONTEXT.md).
-- The default only fills rows that already exist: from here on the kind is always given.

alter table learning_tracks
    add column kind text not null default 'TECHNICAL',
    add constraint learning_tracks_kind_check check (kind in ('TECHNICAL', 'ENGLISH'));

alter table learning_tracks alter column kind drop default;
