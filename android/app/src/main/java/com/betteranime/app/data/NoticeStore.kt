package com.betteranime.app.data

import android.content.Context

/** O que cada conta já viu dos avisos (o mesmo marcador do aviso que aparece por cima do app). */
object NoticeStore {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("cloud_notices", Context.MODE_PRIVATE)
    private fun key() = "last_" + (Cloud.userId ?: "")
    fun lastSeen(ctx: Context): Long = prefs(ctx).getLong(key(), 0L)
    fun markSeen(ctx: Context, id: Long) {
        val p = prefs(ctx)
        if (id > p.getLong(key(), 0L)) p.edit().putLong(key(), id).apply()
    }
    /** Quantos avisos novos a conta ainda não viu (até 20). */
    suspend fun unread(ctx: Context): Int = runCatching {
        Cloud.notificationsAfter(lastSeen(ctx)).count { !it.stale && (it.kind != "vip" || AppState.isVip) }
    }.getOrDefault(0)
}
