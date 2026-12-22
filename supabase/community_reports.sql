-- LaluMana temporary community road reports.
-- Run this in the Supabase SQL editor after enabling Anonymous Sign-Ins in Auth.

create table if not exists public.community_reports (
    id uuid primary key default gen_random_uuid(),
    hazard_id text not null check (hazard_id in (
        'ACCIDENT', 'VEHICLE_ON_SHOULDER', 'ROAD_HAZARD_OBSTACLE',
        'POLICE_SPEED_TRAP', 'ROAD_CLOSED', 'NATURAL_DISASTER', 'ROAD_WORKS'
    )),
    sub_option_id text not null default '',
    latitude double precision not null check (latitude between -90 and 90),
    longitude double precision not null check (longitude between -180 and 180),
    bearing_degrees real check (bearing_degrees is null or bearing_degrees between 0 and 360),
    created_at timestamptz not null default now(),
    expires_at timestamptz not null,
    reporter_id uuid not null references auth.users(id),
    yes_count integer not null default 0 check (yes_count >= 0),
    no_count integer not null default 0 check (no_count >= 0)
);

-- Keep existing installations compatible when applying this script again.
alter table public.community_reports
    add column if not exists bearing_degrees real
    check (bearing_degrees is null or bearing_degrees between 0 and 360);
alter table public.community_reports
    drop constraint if exists community_reports_hazard_id_check;
alter table public.community_reports
    add constraint community_reports_hazard_id_check check (hazard_id in (
        'ACCIDENT', 'VEHICLE_ON_SHOULDER', 'ROAD_HAZARD_OBSTACLE',
        'POLICE_SPEED_TRAP', 'ROAD_CLOSED', 'NATURAL_DISASTER', 'ROAD_WORKS'
    ));

create index if not exists community_reports_active_idx
    on public.community_reports (expires_at desc);

create or replace function public.limit_community_report_submissions()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
    if (
        select count(*)
          from public.community_reports r
         where r.reporter_id = auth.uid()
           and r.created_at > now() - interval '1 hour'
    ) >= 5 then
        raise exception 'Community report limit reached';
    end if;
    return new;
end;
$$;

drop trigger if exists community_report_submission_limited on public.community_reports;
create trigger community_report_submission_limited
    before insert on public.community_reports
    for each row execute function public.limit_community_report_submissions();

create table if not exists public.community_report_confirmations (
    report_id uuid not null references public.community_reports(id) on delete cascade,
    user_id uuid not null references auth.users(id),
    still_active boolean not null,
    created_at timestamptz not null default now(),
    primary key (report_id, user_id)
);

alter table public.community_reports enable row level security;
alter table public.community_report_confirmations enable row level security;

drop policy if exists "Read active community reports" on public.community_reports;
create policy "Read active community reports"
    on public.community_reports for select to authenticated
    using (expires_at > now());

drop policy if exists "Submit own community reports" on public.community_reports;
create policy "Submit own community reports"
    on public.community_reports for insert to authenticated
    with check (
        reporter_id = auth.uid()
        and expires_at > now()
        and expires_at <= now() + interval '24 hours'
        and yes_count = 0
        and no_count = 0
    );

drop policy if exists "Confirm once per report" on public.community_report_confirmations;
create policy "Confirm once per report"
    on public.community_report_confirmations for insert to authenticated
    with check (
        user_id = auth.uid()
        and exists (
            select 1 from public.community_reports r
            where r.id = report_id and r.expires_at > now() and r.reporter_id <> auth.uid()
        )
    );

create or replace function public.apply_community_report_confirmation()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
declare
    active_yes integer;
    active_no integer;
    ttl interval;
begin
    update public.community_reports r
       set yes_count = r.yes_count + case when new.still_active then 1 else 0 end,
           no_count = r.no_count + case when new.still_active then 0 else 1 end
     where r.id = new.report_id;

    select r.yes_count, r.no_count,
           case
             when r.sub_option_id = 'POTHOLE' then interval '12 hours'
             when r.hazard_id = 'ACCIDENT' then interval '2 hours'
             when r.hazard_id = 'VEHICLE_ON_SHOULDER' then interval '1 hour'
             when r.hazard_id in ('ROAD_CLOSED', 'NATURAL_DISASTER') then interval '6 hours'
             when r.hazard_id = 'ROAD_WORKS' then interval '4 hours'
             else interval '90 minutes'
           end
      into active_yes, active_no, ttl
      from public.community_reports r
     where r.id = new.report_id;

    if active_no >= 2 and active_no >= active_yes then
        update public.community_reports set expires_at = now() where id = new.report_id;
    elsif active_yes >= 2 then
        update public.community_reports set expires_at = now() + ttl where id = new.report_id;
    end if;
    return new;
end;
$$;

drop trigger if exists community_report_confirmation_applied on public.community_report_confirmations;
create trigger community_report_confirmation_applied
    after insert on public.community_report_confirmations
    for each row execute function public.apply_community_report_confirmation();

grant select, insert on public.community_reports to authenticated;
grant insert on public.community_report_confirmations to authenticated;
