package com.clobrano.deskclock.clock

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import java.time.ZonedDateTime

/**
 * Emits the current time on every minute boundary, using the system's ACTION_TIME_TICK
 * broadcast rather than a drifting timer, plus whenever the time, date or time zone changes.
 */
fun minuteTicks(context: Context): Flow<ZonedDateTime> = callbackFlow {
    val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            trySend(ZonedDateTime.now())
        }
    }
    val filter = IntentFilter().apply {
        addAction(Intent.ACTION_TIME_TICK)
        addAction(Intent.ACTION_TIME_CHANGED)
        addAction(Intent.ACTION_TIMEZONE_CHANGED)
        addAction(Intent.ACTION_DATE_CHANGED)
    }
    val app = context.applicationContext
    ContextCompat.registerReceiver(app, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    trySend(ZonedDateTime.now())
    awaitClose { app.unregisterReceiver(receiver) }
}.conflate()
