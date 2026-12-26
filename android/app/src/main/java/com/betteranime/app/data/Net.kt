package com.betteranime.app.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Internet do celular: avisa quando cai e quando volta (a tela e o player reagem sozinhos). */
object Net {
    var online by mutableStateOf(true); private set
    /** Dados móveis (não Wi-Fi): a economia de dados vale só aqui quando escolhido. */
    var metered by mutableStateOf(false); private set
    private var started = false

    fun start(context: Context) {
        if (started) return
        started = true
        val cm = context.applicationContext.getSystemService(ConnectivityManager::class.java) ?: return
        fun update() {
            val caps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
            online = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
            metered = cm.isActiveNetworkMetered
        }
        update()
        runCatching {
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) = update()
                override fun onLost(network: Network) = update()
                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = update()
            })
        }
    }
}

/**
 * Economia de dados (Configurações): vídeo em até 480p, sem baixar capas antes da hora e banners
 * animados/vídeo parados. "Só nos dados móveis" deixa tudo normal no Wi-Fi.
 */
object DataSaver {
    var mode by mutableStateOf(0); private set // 0 = desligado, 1 = só nos dados móveis, 2 = sempre
    private var prefs: android.content.SharedPreferences? = null
    fun init(context: Context) {
        if (prefs != null) return
        prefs = context.applicationContext.getSharedPreferences("data_saver", Context.MODE_PRIVATE).also { mode = it.getInt("mode", 0) }
    }
    fun set(value: Int) { mode = value.coerceIn(0, 2); prefs?.edit()?.putInt("mode", mode)?.apply() }
    /** Economizando agora? */
    val active: Boolean get() = mode == 2 || (mode == 1 && Net.metered)
}
