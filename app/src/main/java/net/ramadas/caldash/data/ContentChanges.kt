package net.ramadas.caldash.data

import android.content.ContentResolver
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate

/** Emits once immediately and again whenever [uri] (or a descendant) changes. */
fun ContentResolver.observeChanges(uri: Uri): Flow<Unit> = callbackFlow {
    val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            trySend(Unit)
        }
    }
    trySend(Unit)
    val registered = runCatching { registerContentObserver(uri, true, observer) }.isSuccess
    awaitClose { if (registered) unregisterContentObserver(observer) }
}.conflate()
