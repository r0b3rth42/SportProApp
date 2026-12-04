package com.example.sportproapp.data.remote

import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.realtime.Realtime
import io.github.jan.supabase.storage.Storage
import io.ktor.client.engine.okhttp.OkHttp

val supabase = createSupabaseClient(
    supabaseUrl = "https://lbtfgmgtkgbcwbwsrhfs.supabase.co",
    supabaseKey = "sb_publishable_4cDdBbvyY1CbRyUZgrzRyQ_d4itcjjm"
) {
    // Realtime necesita un motor con WebSockets
    httpEngine = OkHttp.create()
    install(Postgrest)
    install(Realtime)
    install(Storage)
}