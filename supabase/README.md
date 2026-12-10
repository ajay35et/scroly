# Scroly Supabase Leaderboard Setup

Follow these steps to set up the backend for the Weekly Leaderboard:

1. **Create a Supabase project**
   - Go to [supabase.com](https://supabase.com), sign in, and create a new project on the free tier.

2. **Enable Anonymous Sign-Ins**
   - In your Supabase dashboard, open **Authentication -> Providers** (or **Authentication -> Sign In / Providers**).
   - Enable **Allow anonymous sign-ins** and click **Save**.

3. **Run `schema.sql`**
   - Open **SQL Editor -> New query**.
   - Paste the entire contents of `supabase/schema.sql` and click **Run**.
   - This creates `profiles` and `daily_scores` with Row Level Security enabled (no direct table access) and installs the RPC functions (`set_display_name`, `set_leaderboard_enabled`, `submit_today_count`, `get_leaderboard`, `delete_my_leaderboard_data`).

4. **Copy Project URL & Anon Key**
   - Open **Project Settings -> API** (or **Data API** / **API Keys**).
   - Copy:
     - **Project URL** -> `SUPABASE_URL` (e.g. `https://xyzcompany.supabase.co`)
     - **anon / public key** -> `SUPABASE_ANON_KEY`

5. **Configure in AI Studio & GitHub Actions**
   - For AI Studio preview/local builds: add `SUPABASE_URL` and `SUPABASE_ANON_KEY` in the **Secrets** panel in AI Studio.
   - For GitHub Actions release builds: add `SUPABASE_URL` and `SUPABASE_ANON_KEY` under **Repository Settings -> Secrets and variables -> Actions**.
