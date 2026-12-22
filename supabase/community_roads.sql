-- Shared road segments and community access reports for LaluMana?.
-- Run after community_reports.sql and after enabling Supabase Anonymous Sign-Ins.
-- Road geometry contains only the simplified missing-road segment, never a full trip.

create table if not exists public.community_roads (
    id uuid primary key default gen_random_uuid(),
    client_id text not null unique check (char_length(client_id) between 8 and 80),
    geometry jsonb not null check (
        jsonb_typeof(geometry) = 'object'
        and geometry->>'type' = 'LineString'
        and jsonb_typeof(geometry->'coordinates') = 'array'
        and jsonb_array_length(geometry->'coordinates') >= 2
    ),
    label text not null default 'Laluan komuniti',
    observed_count integer not null default 1 check (observed_count >= 1),
    first_observed_at timestamptz not null default now(),
    last_observed_at timestamptz not null default now(),
    reporter_id uuid not null references auth.users(id),
    created_at timestamptz not null default now()
);

create index if not exists community_roads_created_idx
    on public.community_roads (created_at desc);

create table if not exists public.community_road_access_reports (
    id uuid primary key default gen_random_uuid(),
    road_id uuid not null references public.community_roads(id) on delete cascade,
    access_status text not null check (access_status in (
        'PRIVATE', 'ACCESS_REQUIRED', 'NO_ACCESS'
    )),
    note text not null default '' check (char_length(note) <= 280),
    reporter_id uuid not null references auth.users(id),
    created_at timestamptz not null default now(),
    unique (road_id, reporter_id)
);

create index if not exists community_road_access_reports_road_idx
    on public.community_road_access_reports (road_id, created_at desc);

alter table public.community_roads enable row level security;
alter table public.community_road_access_reports enable row level security;

drop policy if exists "Read community roads" on public.community_roads;
create policy "Read community roads"
    on public.community_roads for select to authenticated
    using (true);

drop policy if exists "Submit observed community roads" on public.community_roads;
create policy "Submit observed community roads"
    on public.community_roads for insert to authenticated
    with check (reporter_id = auth.uid());

drop policy if exists "Update own observed community roads" on public.community_roads;
create policy "Update own observed community roads"
    on public.community_roads for update to authenticated
    using (reporter_id = auth.uid())
    with check (reporter_id = auth.uid());

drop policy if exists "Read community road access reports" on public.community_road_access_reports;
create policy "Read community road access reports"
    on public.community_road_access_reports for select to authenticated
    using (true);

drop policy if exists "Submit one access report per road" on public.community_road_access_reports;
create policy "Submit one access report per road"
    on public.community_road_access_reports for insert to authenticated
    with check (
        reporter_id = auth.uid()
        and exists (select 1 from public.community_roads r where r.id = road_id)
    );

drop policy if exists "Update own road access report" on public.community_road_access_reports;
create policy "Update own road access report"
    on public.community_road_access_reports for update to authenticated
    using (reporter_id = auth.uid())
    with check (reporter_id = auth.uid());

-- Aggregate view: a single access report is visible immediately. When reports
-- conflict, the most restrictive status wins until the community resolves it.
create or replace view public.community_roads_with_access as
select
    r.id,
    r.client_id,
    r.geometry,
    r.label,
    r.observed_count,
    r.first_observed_at,
    r.last_observed_at,
    coalesce(
        (select a.access_status
           from public.community_road_access_reports a
          where a.road_id = r.id
          group by a.access_status
          order by case a.access_status
              when 'NO_ACCESS' then 1
              when 'PRIVATE' then 2
              when 'ACCESS_REQUIRED' then 3
              else 4
          end,
          count(*) desc
          limit 1),
        'UNKNOWN'
    ) as access_status,
    (select count(*)::integer
       from public.community_road_access_reports a
      where a.road_id = r.id) as access_report_count
from public.community_roads r;

grant select, insert, update on public.community_roads to authenticated;
grant select, insert, update on public.community_road_access_reports to authenticated;
grant select on public.community_roads_with_access to authenticated;
