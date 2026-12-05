package com.orokichi.pixeloperator

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.orokichi.pixeloperator.data.HistoryStore
import com.orokichi.pixeloperator.data.SettingsRepository
import com.orokichi.pixeloperator.model.ModelRepository

class PixelOperatorApp : Application() {
    lateinit var settings: SettingsRepository
        private set
    lateinit var history: HistoryStore
        private set
    lateinit var models: ModelRepository
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        settings = SettingsRepository(this)
        history = HistoryStore(this)
        models = ModelRepository(this)
        createChannels()
    }

    private fun createChannels() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_DOWNLOAD, "モデルのダウンロード", NotificationManager.IMPORTANCE_LOW)
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_AGENT, "エージェントの実行", NotificationManager.IMPORTANCE_LOW)
        )
    }

    companion object {
        const val CHANNEL_DOWNLOAD = "download"
        const val CHANNEL_AGENT = "agent"
        lateinit var instance: PixelOperatorApp
            private set
    }
}
