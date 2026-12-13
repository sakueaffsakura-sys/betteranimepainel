package com.betteranime.app.data

import android.app.Activity
import android.content.Context
import com.google.android.play.core.review.ReviewManagerFactory

/**
 * Pede a avaliação na Play Store (janela oficial do Google, sem sair do app) depois que a pessoa
 * assistiu alguns episódios, ao sair do player. Pede uma vez só; o Google ainda decide se a janela aparece.
 */
object ReviewPrompt {
    private const val PREFS = "review_prompt"
    private const val AFTER_EPISODES = 5

    fun episodeWatched(context: Context) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (p.getBoolean("asked", false)) return
        p.edit().putInt("watched", p.getInt("watched", 0) + 1).apply()
    }

    fun maybeAsk(activity: Activity?) {
        if (activity == null || activity.isFinishing) return
        val p = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (p.getBoolean("asked", false) || p.getInt("watched", 0) < AFTER_EPISODES) return
        p.edit().putBoolean("asked", true).apply()
        val manager = ReviewManagerFactory.create(activity.applicationContext)
        manager.requestReviewFlow().addOnCompleteListener { request ->
            if (request.isSuccessful && !activity.isFinishing) manager.launchReviewFlow(activity, request.result)
        }
    }
}
