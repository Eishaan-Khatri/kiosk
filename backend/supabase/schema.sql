-- OPTIONAL dashboard backend for Kiosk phones (Supabase / any Postgres with PostgREST).
-- Phones only ever INSERT a heartbeat row every poll interval. They can't read anything.
-- Setup steps: docs/REMOTE_MANAGEMENT.md -> "Optional: Supabase heartbeat dashboard".

create table if not exists public.heartbeats (
  id             bigint generated always as identity primary key,
  received_at    timestamptz not null default now(),
  device_id      text not null,
  device_name    text,
  app_version    int,
  mode           text,
  sdk            int,
  model          text,
  owner          boolean,
  locked         boolean,
  battery_level  int,
  battery_temp   real,
  battery_alert  text,
  today_count    int,
  today_total    numeric(12,2),
  policy_serial  bigint,
  last_event     text
);

create index if not exists heartbeats_device_time on public.heartbeats (device_id, received_at desc);

-- Row Level Security: the public "anon" key (which phones use) may only INSERT.
alter table public.heartbeats enable row level security;

drop policy if exists "phones can insert" on public.heartbeats;
create policy "phones can insert" on public.heartbeats
  for insert to anon with check (char_length(device_id) between 4 and 40);

-- Nobody but you (logged into the Supabase dashboard, or with the service key) can read.

-- One row per phone: the latest heartbeat. Open it in Supabase > Table editor > devices_latest.
create or replace view public.devices_latest as
  select distinct on (device_id) *,
         (now() - received_at) > interval '2 hours' as probably_offline
  from public.heartbeats
  order by device_id, received_at desc;

revoke all on public.devices_latest from anon;

-- Housekeeping: keep 30 days. Run by hand or with pg_cron:
-- delete from public.heartbeats where received_at < now() - interval '30 days';
