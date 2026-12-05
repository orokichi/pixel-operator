package com.orokichi.pixeloperator.llm

import android.content.Context
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.SamplerConfig
import com.orokichi.pixeloperator.PixelOperatorApp
import com.orokichi.pixeloperator.agent.OperatorAccessibilityService
import com.orokichi.pixeloperator.agent.ScreenReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class SelfTestResult(
    val modelOk: Boolean,
    val backend: String,
    val reply: String,
    val tokensPerSecond: Double,
    val loadSeconds: Double,
    val screenOk: Boolean,
    val screenNodes: Int,
    val error: String? = null,
)

/** Loads the model, runs a tiny prompt, and checks the accessibility service can read the screen. */
object SelfTest {
    suspend fun run(context: Context, onStream: (String) -> Unit): SelfTestResult = withContext(Dispatchers.Default) {
        val app = context.applicationContext as PixelOperatorApp
        val settings = app.settings.current()

        val svc = OperatorAccessibilityService.instance
        val snap = svc?.let { withContext(Dispatchers.Main) { ScreenReader.capture(it) } }
        val screenOk = snap != null && snap.nodes.isNotEmpty()

        try {
            val t0 = System.nanoTime()
            val loaded = LlmRuntime.obtain(context, settings.model, settings.backend)
            val loadSec = (System.nanoTime() - t0) / 1e9
            val sb = StringBuilder()
            val t1 = System.nanoTime()
            var chunks = 0
            loaded.engine.createConversation(
                ConversationConfig(samplerConfig = SamplerConfig(topK = 40, topP = 0.95, temperature = 0.3))
            ).use { conv ->
                conv.sendMessageAsync(
                    Message.user("あなたはスマホ操作エージェントです。準備ができたら、日本語で一文だけ自己紹介してください。")
                ).collect { m ->
                    val t = m.toString()
                    if (t.isNotEmpty()) { sb.append(t); chunks++; onStream(sb.toString()) }
                }
            }
            val genSec = (System.nanoTime() - t1) / 1e9
            // Chunks approximate tokens closely enough for a speed hint.
            val tps = if (genSec > 0) chunks / genSec else 0.0
            SelfTestResult(true, loaded.backend, sb.toString().trim(), tps, loadSec, screenOk, snap?.nodes?.size ?: 0)
        } catch (t: Throwable) {
            SelfTestResult(false, "", "", 0.0, 0.0, screenOk, snap?.nodes?.size ?: 0, t.message ?: t.javaClass.simpleName)
        }
    }
}
