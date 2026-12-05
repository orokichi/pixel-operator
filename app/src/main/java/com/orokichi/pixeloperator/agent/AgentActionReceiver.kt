package com.orokichi.pixeloperator.agent

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Handles notification buttons (停止 / 許可 / 拒否). A broadcast receiver runs in-process even when
 * the service cannot be started from the background, so the buttons always reach the controller.
 * Registered in the manifest with exported=false and targeted by explicit intents.
 */
class AgentActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_STOP -> AgentController.stop()
            ACTION_APPROVE -> AgentController.answerConfirm(true)
            ACTION_DENY -> AgentController.answerConfirm(false)
        }
    }

    companion object {
        const val ACTION_STOP = "com.orokichi.pixeloperator.action.STOP"
        const val ACTION_APPROVE = "com.orokichi.pixeloperator.action.APPROVE"
        const val ACTION_DENY = "com.orokichi.pixeloperator.action.DENY"
    }
}
