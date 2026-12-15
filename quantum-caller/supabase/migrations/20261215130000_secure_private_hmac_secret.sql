-- Harden the private server-side HMAC secret store and provision a random key once.
alter table private.qc_secrets enable row level security;
insert into private.qc_secrets(secret_name,secret_value)
values ('phone_hmac',encode(gen_random_bytes(32),'hex'))
on conflict (secret_name) do nothing;
