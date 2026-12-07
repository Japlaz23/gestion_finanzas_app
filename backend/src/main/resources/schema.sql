create extension if not exists pgcrypto;

create table if not exists users (
    id uuid primary key default gen_random_uuid(),
    name varchar(80) not null,
    email varchar(255) not null unique,
    password_hash varchar(255) not null
);

create table if not exists password_reset_tokens (
    id uuid primary key,
    user_id uuid not null,
    token_hash varchar(64) not null unique,
    expires_at timestamptz not null,
    used_at timestamptz,
    created_at timestamptz not null,
    constraint password_reset_tokens_user_fk foreign key (user_id) references users (id) on delete cascade
);

create index if not exists password_reset_tokens_user_created_idx
    on password_reset_tokens (user_id, created_at desc);

create table if not exists notification_settings (
    user_id uuid primary key,
    daily_summary boolean not null default false,
    payment_alerts boolean not null default false,
    alert_days_before integer not null default 3 check (alert_days_before between 1 and 14),
    unsubscribe_token varchar(64) not null unique,
    updated_at timestamptz not null,
    constraint notification_settings_user_fk foreign key (user_id) references users (id) on delete cascade
);

create table if not exists notification_log (
    id uuid primary key,
    user_id uuid not null,
    kind varchar(20) not null,
    sent_for date not null,
    created_at timestamptz not null,
    constraint notification_log_user_fk foreign key (user_id) references users (id) on delete cascade,
    constraint notification_log_unique unique (user_id, kind, sent_for)
);

create table if not exists bank_authorization_requests (
    state varchar(64) primary key,
    user_id uuid not null,
    aspsp_name varchar(160) not null,
    country varchar(2) not null,
    expires_at timestamptz not null,
    constraint bank_authorization_user_fk foreign key (user_id) references users (id) on delete cascade
);

alter table bank_authorization_requests
    alter column country type varchar(2);

create index if not exists bank_authorization_requests_expiry_idx
    on bank_authorization_requests (expires_at);

create table if not exists bank_connections (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null,
    aspsp_name varchar(160) not null,
    country varchar(2) not null,
    session_ciphertext text not null,
    access_valid_until timestamptz,
    created_at timestamptz not null default now(),
    constraint bank_connections_user_fk foreign key (user_id) references users (id) on delete cascade
);

alter table bank_connections
    alter column country type varchar(2);

create index if not exists bank_connections_user_created_idx
    on bank_connections (user_id, created_at desc);

create table if not exists categories (
    id uuid primary key default gen_random_uuid(),
    user_id uuid null,
    name varchar(80) not null,
    is_default boolean not null default false,
    constraint categories_user_fk foreign key (user_id) references users (id) on delete cascade,
    constraint categories_default_user_check check (
        (is_default = true and user_id is null) or (is_default = false and user_id is not null)
    )
);

create unique index if not exists categories_default_name_unique
    on categories (lower(name)) where is_default = true;
create unique index if not exists categories_user_name_unique
    on categories (user_id, lower(name)) where is_default = false;

create table if not exists transactions (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null,
    type varchar(10) not null check (type in ('INCOME', 'EXPENSE')),
    amount numeric(19, 2) not null check (amount > 0),
    category varchar(80) not null,
    description varchar(255),
    occurred_at timestamptz not null,
    constraint transactions_user_fk foreign key (user_id) references users (id) on delete cascade
);

create index if not exists transactions_user_occurred_at_idx
    on transactions (user_id, occurred_at desc);
create index if not exists transactions_user_category_idx
    on transactions (user_id, category);

-- Fase 1: origen del movimiento (efectivo o banco) e importación bancaria.
alter table bank_connections
    add column if not exists last_synced_at timestamptz;
alter table bank_connections
    add column if not exists last_balance numeric(19, 2);
alter table transactions
    add column if not exists source varchar(10) not null default 'CASH';
alter table transactions
    add column if not exists bank_connection_id uuid
        references bank_connections (id) on delete set null;
alter table transactions
    add column if not exists bank_account_uid varchar(255);
alter table transactions
    add column if not exists external_id varchar(255);

create unique index if not exists transactions_bank_external_unique
    on transactions (user_id, bank_account_uid, external_id)
    where external_id is not null;
create index if not exists transactions_user_source_occurred_at_idx
    on transactions (user_id, source, occurred_at desc);

create table if not exists scheduled_payments (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null,
    name varchar(120) not null,
    amount numeric(19, 2) not null check (amount > 0),
    category varchar(80) not null,
    next_due_date date not null,
    frequency varchar(20) not null check (frequency in ('ONCE', 'WEEKLY', 'MONTHLY')),
    constraint scheduled_payments_user_fk foreign key (user_id) references users (id) on delete cascade
);

create index if not exists scheduled_payments_user_due_date_idx
    on scheduled_payments (user_id, next_due_date);

create table if not exists goals (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null,
    name varchar(120) not null,
    target_amount numeric(19, 2) not null check (target_amount > 0),
    saved_amount numeric(19, 2) not null default 0 check (saved_amount >= 0),
    deadline date,
    constraint goals_user_fk foreign key (user_id) references users (id) on delete cascade,
    constraint goals_saved_target_check check (saved_amount <= target_amount)
);

create index if not exists goals_user_deadline_idx
    on goals (user_id, deadline);

create table if not exists goal_contributions (
    id uuid primary key default gen_random_uuid(),
    goal_id uuid not null,
    amount numeric(19, 2) not null check (amount > 0),
    note varchar(255),
    contributed_at timestamptz not null default now(),
    constraint goal_contributions_goal_fk foreign key (goal_id) references goals (id) on delete cascade
);

create index if not exists goal_contributions_goal_date_idx
    on goal_contributions (goal_id, contributed_at desc);

insert into goal_contributions (goal_id, amount, note, contributed_at)
select goals.id, goals.saved_amount, 'Saldo previo al historial', now()
from goals
where goals.saved_amount > 0
  and not exists (
      select 1
      from goal_contributions
      where goal_contributions.goal_id = goals.id
  );

insert into categories (name, is_default) values
    ('Coche', true),
    ('Facturas', true),
    ('Gasolina', true),
    ('Alimentación', true),
    ('Ocio', true),
    ('Electrónicos', true),
    ('Otros', true)
on conflict do nothing;
