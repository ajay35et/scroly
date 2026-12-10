package com.example.leaderboard

import com.example.BuildConfig

object SupabaseConfig {
    val supabaseUrl: String
        get() = BuildConfig.SUPABASE_URL.trim().trimEnd('/')

    val supabaseAnonKey: String
        get() = BuildConfig.SUPABASE_ANON_KEY.trim()

    val isConfigured: Boolean
        get() {
            val url = supabaseUrl
            val key = supabaseAnonKey
            if (url.isBlank() || key.isBlank()) return false
            if (url.contains("YOUR_SUPABASE", ignoreCase = true)) return false
            if (key.contains("YOUR_SUPABASE", ignoreCase = true)) return false
            return url.startsWith("https://") || url.startsWith("http://")
        }
}
