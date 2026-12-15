-- Quantum Caller community reputation backend. Additive and isolated from NovaShield tables.
create table if not exists public.qc_caller_reports (
  id uuid primary key default gen_random_uuid(),
  number_hash text not null,
  reporter_id uuid not null references auth.users(id) on delete cascade,
  category text not null check (category in ('spam','scam','telemarketing','safe')),
  created_at timestamptz not null default now(),
  unique (number_hash, reporter_id)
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
