-- Scroly Weekly Leaderboard Schema (Supabase / PostgreSQL)
-- Run this script once in Supabase SQL Editor.

-- =====================================================================
-- 1. TABLES & ZERO-TRUST RLS (RPC-ONLY ACCESS)
-- =====================================================================

create table if not exists public.profiles (
    user_id uuid primary key references auth.users (id) on delete cascade,
    display_name text null,
    name_changed_at timestamptz null,
    joined_at timestamptz not null default now(),
    last_active_at timestamptz not null default now(),
    leaderboard_enabled boolean not null default true
);

alter table public.profiles
    add column if not exists last_active_at timestamptz not null default now();

create table if not exists public.daily_scores (
    user_id uuid not null references public.profiles (user_id) on delete cascade,
    day date not null,
    total integer not null default 0 check (total >= 0 and total <= 3000),
    instagram integer not null default 0 check (instagram >= 0 and instagram <= 3000),
    youtube integer not null default 0 check (youtube >= 0 and youtube <= 3000),
    facebook integer not null default 0 check (facebook >= 0 and facebook <= 3000),
    tracking_active boolean not null default false,
    updated_at timestamptz not null default now(),
    primary key (user_id, day)
);

create index if not exists idx_daily_scores_day_user
    on public.daily_scores (day, user_id);

alter table public.profiles enable row level security;
alter table public.daily_scores enable row level security;

-- Block all direct table reads and writes for anon/authenticated/public;
-- all access must go through SECURITY DEFINER RPC functions below.
revoke all on table public.profiles from public, anon, authenticated;
revoke all on table public.daily_scores from public, anon, authenticated;

-- =====================================================================
-- 1B. INTERNAL HELPER: 30-DAY INACTIVITY AUTO-SIGNOUT
-- =====================================================================

create or replace function public.cleanup_inactive_leaderboard_profiles()
returns void
language plpgsql
security definer
set search_path = public, pg_temp
as $$
begin
    update public.profiles
       set leaderboard_enabled = false,
           display_name = null
     where coalesce(last_active_at, joined_at) < now() - interval '30 days'
       and (leaderboard_enabled = true or display_name is not null);
end;
$$;

-- =====================================================================
-- 2. RPC: set_display_name(p_name text)
-- =====================================================================

create or replace function public.set_display_name(p_name text)
returns jsonb
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
    v_uid uuid := auth.uid();
    v_trimmed text;
    v_existing_name text;
    v_name_changed_at timestamptz;
    v_found boolean := false;
    v_days_left integer;
begin
    if v_uid is null then
        raise exception 'UNAUTHENTICATED';
    end if;

    v_trimmed := btrim(coalesce(p_name, ''));

    if char_length(v_trimmed) < 2 or char_length(v_trimmed) > 16 then
        raise exception 'INVALID_NAME: Name must be between 2 and 16 characters';
    end if;

    if v_trimmed !~ '^[A-Za-z0-9 _]+$' then
        raise exception 'INVALID_NAME: Use only letters, numbers, spaces, or underscores';
    end if;

    select p.display_name, p.name_changed_at, true
      into v_existing_name, v_name_changed_at, v_found
      from public.profiles p
     where p.user_id = v_uid
     for update;

    if not found then
        -- First time joining: name_changed_at stays NULL so the first name does not trigger cooldown
        insert into public.profiles (user_id, display_name, name_changed_at, joined_at, last_active_at, leaderboard_enabled)
        values (v_uid, v_trimmed, null, now(), now(), true);

        return jsonb_build_object('ok', true, 'display_name', v_trimmed);
    end if;

    if v_existing_name is null then
        -- First display name set or re-join after 30-day inactivity signout
        update public.profiles
           set display_name = v_trimmed,
               leaderboard_enabled = true,
               last_active_at = now()
         where user_id = v_uid;

        return jsonb_build_object('ok', true, 'display_name', v_trimmed);
    end if;

    if v_existing_name = v_trimmed then
        update public.profiles
           set last_active_at = now()
         where user_id = v_uid;

        return jsonb_build_object('ok', true, 'display_name', v_trimmed);
    end if;

    if v_name_changed_at is not null and v_name_changed_at > now() - interval '7 days' then
        v_days_left := greatest(
            1,
            ceil(extract(epoch from ((v_name_changed_at + interval '7 days') - now())) / 86400.0)::integer
        );
        raise exception 'NAME_COOLDOWN:%', v_days_left;
    end if;

    update public.profiles
       set display_name = v_trimmed,
           name_changed_at = now(),
           last_active_at = now()
     where user_id = v_uid;

    return jsonb_build_object('ok', true, 'display_name', v_trimmed);
end;
$$;

-- =====================================================================
-- 3. RPC: set_leaderboard_enabled(p_enabled boolean)
-- =====================================================================

create or replace function public.set_leaderboard_enabled(p_enabled boolean)
returns jsonb
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
    v_uid uuid := auth.uid();
begin
    if v_uid is null then
        raise exception 'UNAUTHENTICATED';
    end if;

    update public.profiles
       set leaderboard_enabled = coalesce(p_enabled, true)
     where user_id = v_uid;

    return jsonb_build_object('ok', true, 'leaderboard_enabled', coalesce(p_enabled, true));
end;
$$;

-- =====================================================================
-- 4. RPC: submit_today_count(...)
-- =====================================================================

create or replace function public.submit_today_count(
    p_total integer,
    p_instagram integer,
    p_youtube integer,
    p_facebook integer,
    p_tracking_active boolean
)
returns jsonb
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
    c_max_daily_total constant integer := 3000;
    c_retention_days constant integer := 56; -- 8 weeks

    v_uid uuid := auth.uid();
    v_enabled boolean;
    v_display_name text;
    v_today_ist date;
    v_last_updated timestamptz;
    v_total integer;
    v_instagram integer;
    v_youtube integer;
    v_facebook integer;
    v_tracking boolean;
begin
    if v_uid is null then
        raise exception 'UNAUTHENTICATED';
    end if;

    perform public.cleanup_inactive_leaderboard_profiles();

    select p.leaderboard_enabled, p.display_name
      into v_enabled, v_display_name
      from public.profiles p
     where p.user_id = v_uid;

    if not found or coalesce(v_enabled, false) = false or v_display_name is null or btrim(v_display_name) = '' then
        return jsonb_build_object('ok', true, 'stored', false, 'reason', 'not_enabled');
    end if;

    v_today_ist := (now() at time zone 'Asia/Kolkata')::date;

    select ds.updated_at
      into v_last_updated
      from public.daily_scores ds
     where ds.user_id = v_uid
       and ds.day = v_today_ist;

    -- Rate limit: silently ignore updates within 60 seconds
    if found and v_last_updated > now() - interval '60 seconds' then
        return jsonb_build_object('ok', true, 'stored', false, 'reason', 'rate_limited');
    end if;

    v_total := least(c_max_daily_total, greatest(0, coalesce(p_total, 0)));
    v_instagram := least(c_max_daily_total, greatest(0, coalesce(p_instagram, 0)));
    v_youtube := least(c_max_daily_total, greatest(0, coalesce(p_youtube, 0)));
    v_facebook := least(c_max_daily_total, greatest(0, coalesce(p_facebook, 0)));
    v_tracking := coalesce(p_tracking_active, false);

    insert into public.daily_scores (
        user_id, day, total, instagram, youtube, facebook, tracking_active, updated_at
    )
    values (
        v_uid, v_today_ist, v_total, v_instagram, v_youtube, v_facebook, v_tracking, now()
    )
    on conflict (user_id, day) do update
       set total = least(c_max_daily_total, greatest(public.daily_scores.total, excluded.total)),
           instagram = least(c_max_daily_total, greatest(public.daily_scores.instagram, excluded.instagram)),
           youtube = least(c_max_daily_total, greatest(public.daily_scores.youtube, excluded.youtube)),
           facebook = least(c_max_daily_total, greatest(public.daily_scores.facebook, excluded.facebook)),
           tracking_active = (public.daily_scores.tracking_active or excluded.tracking_active),
           updated_at = now();

    update public.profiles
       set last_active_at = now()
     where user_id = v_uid;

    -- Opportunistic fallback cleanup if pg_cron is unavailable on free plan (~5% of writes)
    if random() < 0.05 then
        delete from public.daily_scores
         where day < (v_today_ist - c_retention_days);
    end if;

    return jsonb_build_object('ok', true, 'stored', true, 'day', v_today_ist);
end;
$$;

-- =====================================================================
-- 5. RPC: get_leaderboard(p_board text, p_limit int)
-- =====================================================================

create or replace function public.get_leaderboard(
    p_board text,
    p_limit integer default 50
)
returns table (
    rank bigint,
    display_name text,
    total bigint,
    is_me boolean
)
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
    -- Easily tunable weekly eligibility constants:
    c_champ_max_required_days constant integer := 5;
    c_champ_min_weekly_total  constant integer := 0;
    c_champ_min_days_for_total constant integer := 4;
    c_max_limit               constant integer := 50;

    v_uid uuid := auth.uid();
    v_board text := lower(btrim(coalesce(p_board, 'champion')));
    v_limit integer := least(c_max_limit, greatest(1, coalesce(p_limit, 50)));
    v_today_ist date := (now() at time zone 'Asia/Kolkata')::date;
    v_week_start_ist date := date_trunc('week', (now() at time zone 'Asia/Kolkata'))::date;
    v_week_start_ts timestamptz := (date_trunc('week', (now() at time zone 'Asia/Kolkata'))::timestamp at time zone 'Asia/Kolkata');
    v_days_elapsed integer;
    v_required_active_days integer;
    v_required_min_total integer;
begin
    if v_uid is null then
        raise exception 'UNAUTHENTICATED';
    end if;

    perform public.cleanup_inactive_leaderboard_profiles();

    -- Monday = 1 .. Sunday = 7 in IST
    v_days_elapsed := (v_today_ist - v_week_start_ist) + 1;
    v_required_active_days := least(c_champ_max_required_days, greatest(1, v_days_elapsed - 1));
    v_required_min_total := case
        when v_days_elapsed >= c_champ_min_days_for_total then c_champ_min_weekly_total
        else 0
    end;

    if v_board = 'doomscroller' then
        return query
        with weekly as (
            select
                p.user_id,
                p.display_name,
                p.joined_at,
                coalesce(sum(ds.total), 0)::bigint as weekly_total
            from public.profiles p
            join public.daily_scores ds
              on ds.user_id = p.user_id
             and ds.day >= v_week_start_ist
             and ds.day <= v_today_ist
            where p.display_name is not null
              and p.leaderboard_enabled = true
            group by p.user_id, p.display_name, p.joined_at
            having coalesce(sum(ds.total), 0) > 0
        ),
        ranked as (
            select
                row_number() over (order by w.weekly_total desc, w.joined_at asc)::bigint as rnk,
                w.display_name,
                w.weekly_total,
                (w.user_id = v_uid) as me
            from weekly w
        )
        select r.rnk, r.display_name, r.weekly_total, r.me
        from ranked r
        where r.rnk <= v_limit or r.me = true
        order by r.rnk asc;
    else
        return query
        with weekly as (
            select
                p.user_id,
                p.display_name,
                p.joined_at,
                coalesce(sum(ds.total), 0)::bigint as weekly_total,
                count(*) filter (where ds.tracking_active = true)::integer as active_days
            from public.profiles p
            left join public.daily_scores ds
              on ds.user_id = p.user_id
             and ds.day >= v_week_start_ist
             and ds.day <= v_today_ist
            where p.display_name is not null
              and p.leaderboard_enabled = true
              and p.joined_at < v_week_start_ts
            group by p.user_id, p.display_name, p.joined_at
        ),
        eligible as (
            select *
            from weekly w
            where w.active_days >= v_required_active_days
              and w.weekly_total >= v_required_min_total
        ),
        ranked as (
            select
                row_number() over (
                    order by e.weekly_total asc, e.active_days desc, e.joined_at asc
                )::bigint as rnk,
                e.display_name,
                e.weekly_total,
                (e.user_id = v_uid) as me
            from eligible e
        )
        select r.rnk, r.display_name, r.weekly_total, r.me
        from ranked r
        where r.rnk <= v_limit or r.me = true
        order by r.rnk asc;
    end if;
end;
$$;

-- =====================================================================
-- 6. RPC: delete_my_leaderboard_data()
-- =====================================================================

create or replace function public.delete_my_leaderboard_data()
returns jsonb
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
    v_uid uuid := auth.uid();
begin
    if v_uid is null then
        raise exception 'UNAUTHENTICATED';
    end if;

    delete from public.daily_scores where user_id = v_uid;
    delete from public.profiles where user_id = v_uid;

    return jsonb_build_object('ok', true);
end;
$$;

-- =====================================================================
-- 6B. RPC: get_week_winners(p_weeks_ago int default 1)
-- =====================================================================

create or replace function public.get_week_winners(p_weeks_ago integer default 1)
returns table (
    board text,
    display_name text,
    total bigint,
    is_me boolean,
    week_start date
)
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
    c_champ_required_days    constant integer := 5;
    c_champ_min_weekly_total constant integer := 0;

    v_uid uuid := auth.uid();
    v_weeks_ago integer := least(4, greatest(1, coalesce(p_weeks_ago, 1)));
    v_week_start date := date_trunc('week', (now() at time zone 'Asia/Kolkata'))::date - (7 * v_weeks_ago);
    v_week_end date := v_week_start + 6;
begin
    if v_uid is null then
        raise exception 'UNAUTHENTICATED';
    end if;

    perform public.cleanup_inactive_leaderboard_profiles();

    return query
    (
        select
            'doomscroller'::text as board,
            p.display_name,
            coalesce(sum(ds.total), 0)::bigint as total,
            (p.user_id = v_uid) as is_me,
            v_week_start as week_start
        from public.profiles p
        join public.daily_scores ds
          on ds.user_id = p.user_id
         and ds.day >= v_week_start
         and ds.day <= v_week_end
        where p.display_name is not null
          and p.leaderboard_enabled = true
        group by p.user_id, p.display_name, p.joined_at
        having coalesce(sum(ds.total), 0) > 0
        order by coalesce(sum(ds.total), 0) desc, p.joined_at asc
        limit 1
    )
    union all
    (
        select
            'champion'::text as board,
            p.display_name,
            coalesce(sum(ds.total), 0)::bigint as total,
            (p.user_id = v_uid) as is_me,
            v_week_start as week_start
        from public.profiles p
        join public.daily_scores ds
          on ds.user_id = p.user_id
         and ds.day >= v_week_start
         and ds.day <= v_week_end
        where p.display_name is not null
          and p.leaderboard_enabled = true
        group by p.user_id, p.display_name, p.joined_at
        having count(*) filter (where ds.tracking_active = true) >= c_champ_required_days
           and coalesce(sum(ds.total), 0) >= c_champ_min_weekly_total
        order by coalesce(sum(ds.total), 0) asc, p.joined_at asc
        limit 1
    );
end;
$$;

-- =====================================================================
-- 6C. RPC: get_my_leaderboard_profile()
-- =====================================================================

create or replace function public.get_my_leaderboard_profile()
returns jsonb
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
    v_uid uuid := auth.uid();
    v_display_name text;
    v_enabled boolean;
    v_last_active_at timestamptz;
begin
    if v_uid is null then
        raise exception 'UNAUTHENTICATED';
    end if;

    perform public.cleanup_inactive_leaderboard_profiles();

    select p.display_name, p.leaderboard_enabled, p.last_active_at
      into v_display_name, v_enabled, v_last_active_at
      from public.profiles p
     where p.user_id = v_uid;

    if not found then
        return jsonb_build_object(
            'exists', false,
            'display_name', null,
            'leaderboard_enabled', false
        );
    end if;

    return jsonb_build_object(
        'exists', true,
        'display_name', v_display_name,
        'leaderboard_enabled', coalesce(v_enabled, false),
        'last_active_at', v_last_active_at
    );
end;
$$;

-- =====================================================================
-- 7. PERMISSIONS: authenticated ONLY (anonymous sign-ins get authenticated role)
-- =====================================================================

revoke all on function public.cleanup_inactive_leaderboard_profiles() from public, anon, authenticated;
revoke all on function public.set_display_name(text) from public, anon;
revoke all on function public.set_leaderboard_enabled(boolean) from public, anon;
revoke all on function public.submit_today_count(integer, integer, integer, integer, boolean) from public, anon;
revoke all on function public.get_leaderboard(text, integer) from public, anon;
revoke all on function public.get_week_winners(integer) from public, anon;
revoke all on function public.get_my_leaderboard_profile() from public, anon;
revoke all on function public.delete_my_leaderboard_data() from public, anon;

grant execute on function public.set_display_name(text) to authenticated;
grant execute on function public.set_leaderboard_enabled(boolean) to authenticated;
grant execute on function public.submit_today_count(integer, integer, integer, integer, boolean) to authenticated;
grant execute on function public.get_leaderboard(text, integer) to authenticated;
grant execute on function public.get_week_winners(integer) to authenticated;
grant execute on function public.get_my_leaderboard_profile() to authenticated;
grant execute on function public.delete_my_leaderboard_data() to authenticated;

-- =====================================================================
-- 8. DAILY CLEANUP JOB (> 8 WEEKS / 56 DAYS OLD ROWS)
-- =====================================================================

do $$
begin
    if exists (select 1 from pg_extension where extname = 'pg_cron') then
        perform cron.unschedule('scroly_cleanup_old_scores');
        perform cron.schedule(
            'scroly_cleanup_old_scores',
            '30 18 * * *', -- 00:00 IST daily (18:30 UTC)
            $job$
                delete from public.daily_scores
                where day < ((now() at time zone 'Asia/Kolkata')::date - 56);
            $job$
        );
    end if;
exception
    when others then
        -- pg_cron not enabled on free tier; fallback cleanup runs inside submit_today_count
        null;
end;
$$;
