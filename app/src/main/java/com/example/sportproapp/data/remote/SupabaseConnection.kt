package com.example.sportproapp.data.remote

import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.realtime.Realtime
import io.github.jan.supabase.storage.Storage
import io.ktor.client.engine.okhttp.OkHttp

const val SUPABASE_URL = "https://lbtfgmgtkgbcwbwsrhfs.supabase.co"
const val SUPABASE_PUBLISHABLE_KEY = "sb_publishable_4cDdBbvyY1CbRyUZgrzRyQ_d4itcjjm"

val supabase = createSupabaseClient(
    supabaseUrl = SUPABASE_URL,
    supabaseKey = SUPABASE_PUBLISHABLE_KEY
) {
    // Realtime necesita un motor con WebSockets
    httpEngine = OkHttp.create()
    install(Postgrest)
    install(Realtime)
    install(Storage)
}