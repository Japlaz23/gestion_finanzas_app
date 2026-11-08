create extension if not exists pgcrypto;

create table if not exists categories (
    id uuid primary key default gen_random_uuid(),
    user_id uuid null,
    name varchar(80) not null,
    is_default boolean not null default false,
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
    occurred_at timestamptz not null
);

create index if not exists transactions_user_occurred_at_idx
    on transactions (user_id, occurred_at desc);
create index if not exists transactions_user_category_idx
    on transactions (user_id, category);

insert into categories (name, is_default) values
    ('Coche', true),
    ('Facturas', true),
    ('Gasolina', true),
    ('Alimentación', true),
    ('Ocio', true),
    ('Electrónicos', true),
    ('Otros', true)
on conflict do nothing;
