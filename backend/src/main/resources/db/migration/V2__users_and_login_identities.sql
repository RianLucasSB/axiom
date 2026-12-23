-- Identity & Profile (docs/data-model-v1.md) + métodos de login (ADR-0004).

create table users (
    id         uuid primary key default gen_random_uuid(),
    email      varchar(254) not null,
    name       varchar(200) not null,
    timezone   varchar(64)  not null,
    created_at timestamptz  not null default now()
);

-- Um único User por e-mail, sem diferenciar maiúsculas.
create unique index users_email_uq on users (lower(email));

create table user_preferences (
    user_id             uuid primary key references users (id) on delete cascade,
    study_window_start  time,
    study_window_end    time,
    weekly_hours_target numeric(4, 1) check (weekly_hours_target between 0 and 168)
);

-- Um User pode ter mais de um método de login; substitui o campo único User.auth_method.
create table login_identities (
    user_id        uuid        not null references users (id) on delete cascade,
    auth_method    varchar(16) not null check (auth_method in ('password', 'google')),
    password_hash  text,
    google_subject varchar(255) unique,
    created_at     timestamptz not null default now(),
    primary key (user_id, auth_method),
    check (
        (auth_method = 'password' and password_hash is not null and google_subject is null)
        or (auth_method = 'google' and google_subject is not null and password_hash is null)
    )
);

-- Limite de tentativas de login, por conta e por IP (janela fixa).
create table login_attempts (
    throttle_key varchar(320) primary key,
    attempts     integer      not null,
    window_start timestamptz  not null
);

create index login_attempts_window_start_ix on login_attempts (window_start);
