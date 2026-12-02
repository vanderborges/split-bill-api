-- "Esqueci a senha": codigo de 6 digitos enviado por e-mail (guardado so o hash).
create table password_reset_codes (
    id uuid primary key,
    user_id uuid not null references app_users (id),
    code_hash varchar(255) not null,
    attempts integer not null default 0,
    created_at timestamptz not null,
    expires_at timestamptz not null,
    used_at timestamptz
);
create index idx_password_reset_codes_user on password_reset_codes (user_id, created_at);

-- Sessoes emitidas antes deste instante (epoch em segundos) nao valem mais.
alter table app_users add column sessions_valid_from bigint not null default 0;
