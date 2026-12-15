-- Quantum Caller community reputation backend. Additive and isolated from NovaShield tables.
create table if not exists public.qc_caller_reports (
  id uuid primary key default gen_random_uuid(),
  number_hash text not null,
  reporter_hash text not null,
  category text not null check (category in ('spam','scam','telemarketing','safe')),
  created_at timestamptz not null default now(),
  unique (number_hash, reporter_hash)
);
create index if not exists qc_caller_reports_number_hash_idx on public.qc_caller_reports(number_hash);
create index if not exists qc_caller_reports_created_at_idx on public.qc_caller_reports(created_at);

create table if not exists public.qc_caller_profiles (
  number_hash text primary key,
  owner_user_id uuid not null references auth.users(id) on delete cascade,
  display_name text not null check (char_length(display_name) between 1 and 48),
  verified_at timestamptz not null,
  updated_at timestamptz not null default now()
);
create index if not exists qc_caller_profiles_owner_idx on public.qc_caller_profiles(owner_user_id);

create table if not exists public.qc_request_limits (
  id bigserial primary key,
  ip_hash text not null,
  window_start timestamptz not null,
  request_count integer not null default 1,
  unique (ip_hash, window_start)
);

alter table public.qc_caller_reports enable row level security;
alter table public.qc_caller_profiles enable row level security;
alter table public.qc_request_limits enable row level security;

-- No direct Data API access. All reads/writes pass through the Edge Function,
-- which validates the caller, hashes phone numbers with a server-only HMAC key,
-- applies rate limits, and only exposes owner-consented, phone-verified names.
revoke all on public.qc_caller_reports from anon, authenticated;
revoke all on public.qc_caller_profiles from anon, authenticated;
revoke all on public.qc_request_limits from anon, authenticated;

create or replace function public.qc_consume_rate_limit(p_ip_hash text)
returns boolean
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare current_count integer;
begin
  insert into public.qc_request_limits(ip_hash, window_start, request_count)
  values (p_ip_hash, date_trunc('minute', now()), 1)
  on conflict (ip_hash, window_start)
  do update set request_count = public.qc_request_limits.request_count + 1
  returning request_count into current_count;
  return current_count <= 30;
end;
$$;
revoke all on function public.qc_consume_rate_limit(text) from public, anon, authenticated;
grant execute on function public.qc_consume_rate_limit(text) to service_role;

create schema if not exists private;
revoke all on schema private from public, anon, authenticated;
grant usage on schema private to service_role;
create table if not exists private.qc_secrets (
  secret_name text primary key,
  secret_value text not null
);
revoke all on private.qc_secrets from public, anon, authenticated;
grant select on private.qc_secrets to service_role;

create or replace function public.qc_get_hmac_secret()
returns text
language sql
security definer
set search_path = private, public, pg_temp
as $$
  select secret_value from private.qc_secrets where secret_name = 'phone_hmac';
$$;
revoke all on function public.qc_get_hmac_secret() from public, anon, authenticated;
grant execute on function public.qc_get_hmac_secret() to service_role;

-- Anonymous community submissions use a keyed installation hash, not account or contact-book data.
alter table public.qc_caller_reports drop constraint if exists qc_caller_reports_reporter_id_fkey;
alter table public.qc_caller_reports drop constraint if exists qc_caller_reports_number_hash_reporter_id_key;
alter table public.qc_caller_reports drop column if exists reporter_id;
alter table public.qc_caller_reports add column if not exists reporter_hash text;
update public.qc_caller_reports set reporter_hash = encode(gen_random_bytes(16), 'hex') where reporter_hash is null;
alter table public.qc_caller_reports alter column reporter_hash set not null;
create unique index if not exists qc_caller_reports_number_reporter_uidx on public.qc_caller_reports(number_hash, reporter_hash);

create unique index if not exists qc_request_limits_ip_window_uidx
  on public.qc_request_limits(ip_hash, window_start);
