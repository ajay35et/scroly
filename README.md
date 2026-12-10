# Scroly

Mindful short-video tracker and blocker for Instagram Reels, YouTube Shorts, and Facebook Reels.

## Setup

### Supabase Weekly Leaderboard
See [`supabase/README.md`](supabase/README.md) for creating the Supabase project, enabling anonymous sign-ins, and running `supabase/schema.sql`.

### GitHub Actions Release Secrets
To build and sign release APKs automatically when a GitHub Release is published, add these secrets in **Settings -> Secrets and variables -> Actions**:

- `KEYSTORE_BASE64` — Base64-encoded release `.jks` keystore (`upload` alias)
- `STORE_PASSWORD` — Keystore password
- `KEY_PASSWORD` — Key password for `upload` alias
- `SUPABASE_URL` — Your Supabase Project URL
- `SUPABASE_ANON_KEY` — Your Supabase `anon` public API key
