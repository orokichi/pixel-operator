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
            NotificationChannel(CHANNEL_AGENT, "エージェントの実行（ライブアップデート）", NotificationManager.IMPORTANCE_LOW)
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_RESULT, "実行結果", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "アプリに自動で戻れなかったとき、実行結果を知らせます"
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_CONFIRM, "操作の確認", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "送信・購入・削除などの前に許可を求めます"
            }
        )
    }

    companion object {
        const val CHANNEL_DOWNLOAD = "download"
        const val CHANNEL_AGENT = "agent"
        const val CHANNEL_CONFIRM = "confirm"
        const val CHANNEL_RESULT = "result"
        lateinit var instance: PixelOperatorApp
            private set
    }
}
