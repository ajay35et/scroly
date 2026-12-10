-- Scroly Migration 2 (Supabase / PostgreSQL)
-- Run this script once in Supabase SQL Editor on top of schema.sql.
-- Safe to re-run (idempotent).

-- =====================================================================
-- 1. REJOIN BLOCK TABLE (SURVIVES PROFILE DELETION)
-- =====================================================================

create table if not exists public.leaderboard_blocks (
    user_id uuid primary key references auth.users (id) on delete cascade,
    blocked_until timestamptz not null
);

alter table public.leaderboard_blocks enable row level security;
revoke all on table public.leaderboard_blocks from public, anon, authenticated;

-- =====================================================================
-- 2. RPC: delete_my_leaderboard_data() (SETS BLOCK UNTIL NEXT MON 00:00 IST)
-- =====================================================================

create or replace function public.delete_my_leaderboard_data()
returns jsonb
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
    v_uid uuid := auth.uid();
    v_blocked_until timestamptz;
begin
    if v_uid is null then
        raise exception 'UNAUTHENTICATED';
    end if;

    -- Next Monday 00:00 IST
    v_blocked_until := (
        (date_trunc('week', (now() at time zone 'Asia/Kolkata'))::date + 7)::timestamp
        at time zone 'Asia/Kolkata'
    );

    delete from public.daily_scores where user_id = v_uid;
    delete from public.profiles where user_id = v_uid;

    insert into public.leaderboard_blocks (user_id, blocked_until)
    values (v_uid, v_blocked_until)
    on conflict (user_id) do update
       set blocked_until = greatest(public.leaderboard_blocks.blocked_until, excluded.blocked_until);

    return jsonb_build_object(
        'ok', true,
        'blocked_until', to_char(v_blocked_until at time zone 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
    );
end;
$$;

-- =====================================================================
-- 3. RPC: set_display_name(p_name text) (ENFORCES REJOIN BLOCK)
-- =====================================================================

create or replace function public.set_display_name(p_name text)
returns jsonb
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
    v_uid uuid := auth.uid();
    v_blocked_until timestamptz;
    v_trimmed text;
    v_existing_name text;
    v_name_changed_at timestamptz;
    v_found boolean := false;
    v_days_left integer;
begin
    if v_uid is null then
        raise exception 'UNAUTHENTICATED';
    end if;

    select lb.blocked_until
      into v_blocked_until
      from public.leaderboard_blocks lb
     where lb.user_id = v_uid;

    if found and v_blocked_until > now() then
        raise exception 'REJOIN_BLOCKED:%', extract(epoch from v_blocked_until)::bigint;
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
        insert into public.profiles (user_id, display_name, name_changed_at, joined_at, leaderboard_enabled)
        values (v_uid, v_trimmed, null, now(), true);

        return jsonb_build_object('ok', true, 'display_name', v_trimmed);
    end if;

    if v_existing_name is null then
        -- First display name set on an existing profile: name_changed_at remains NULL
        update public.profiles
           set display_name = v_trimmed
         where user_id = v_uid;

        return jsonb_build_object('ok', true, 'display_name', v_trimmed);
    end if;

    if v_existing_name = v_trimmed then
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
           name_changed_at = now()
     where user_id = v_uid;

    return jsonb_build_object('ok', true, 'display_name', v_trimmed);
end;
$$;

-- =====================================================================
-- 4. RPC: get_week_winners(p_weeks_ago int default 1)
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
    c_champ_min_weekly_total constant integer := 20;

    v_uid uuid := auth.uid();
    v_weeks_ago integer := least(4, greatest(1, coalesce(p_weeks_ago, 1)));
    v_week_start date := date_trunc('week', (now() at time zone 'Asia/Kolkata'))::date - (7 * v_weeks_ago);
    v_week_end date := v_week_start + 6;
begin
    if v_uid is null then
        raise exception 'UNAUTHENTICATED';
    end if;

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
-- 5. PERMISSIONS: authenticated ONLY
-- =====================================================================

revoke all on function public.delete_my_leaderboard_data() from public, anon;
revoke all on function public.set_display_name(text) from public, anon;
revoke all on function public.get_week_winners(integer) from public, anon;

grant execute on function public.delete_my_leaderboard_data() to authenticated;
grant execute on function public.set_display_name(text) to authenticated;
grant execute on function public.get_week_winners(integer) to authenticated;
