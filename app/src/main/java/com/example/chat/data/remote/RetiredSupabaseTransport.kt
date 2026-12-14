package com.example.chat.data.remote

/** Shared deprecation text for the retired stack, so the marker and the message cannot drift apart. */
const val RETIRED_SUPABASE_MESSAGE: String =
    "D-01: retired Supabase/PostgREST transport. Production paths use the Chaty backend; " +
        "nothing in app/src/main may construct this client (see RetiredSupabaseTransport)."

/**
 * Build check for audit D-01: the Supabase/PostgREST transport stack is retired and must
 * not be constructed by the app.
 *
 * The messaging, media and realtime paths moved to the Chaty backend (ApiBackendService,
 * ApiMediaStorageClient, ApiRealtimeClient); what is left of the Supabase stack is a second
 * auth convention (`apikey` next to `x-tenant-id`) and roughly 1,900 lines that a future
 * change can silently re-arm. Deleting it outright was not safe from here (nothing in this
 * environment compiles the app, and several unit tests construct these classes to prove
 * their demo-mode guards), so the retirement is enforced by the compiler instead: every
 * constructor in the stack carries this marker, and constructing one without an explicit
 * `@OptIn(RetiredSupabaseTransport::class)` is a compile error. The only opt-ins left are in
 * the tests that pin the old guards, and RetiredTransportConstructionTest keeps it that way.
 */
@RequiresOptIn(
    message = "D-01: the Supabase/PostgREST transport is retired. Production paths use the Chaty backend; " +
        "nothing in app/src/main may construct this client.",
    level = RequiresOptIn.Level.ERROR,
)
@Retention(AnnotationRetention.BINARY)
@Target(AnnotationTarget.CONSTRUCTOR)
annotation class RetiredSupabaseTransport
