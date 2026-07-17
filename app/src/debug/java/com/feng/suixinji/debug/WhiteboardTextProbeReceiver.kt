package com.feng.suixinji.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.feng.suixinji.ai.AiToolCall
import com.feng.suixinji.ai.WhiteboardScene
import com.feng.suixinji.ai.WhiteboardTools
import com.feng.suixinji.ui.editor.FormulaElement
import com.feng.suixinji.ui.editor.StickyNoteElement
import com.feng.suixinji.ui.editor.TextElement
import org.json.JSONArray
import org.json.JSONObject

/**
 * Runs the exact on-device WhiteboardTools path without invoking ModelAiClient.
 *
 * This exists only in the debug source set, so release APKs expose no receiver. It is useful for
 * catching Android ICU/runtime differences that JVM unit tests cannot reproduce.
 */
class WhiteboardTextProbeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val cases = JSONArray()
            .put(runCase("plain_chinese", "add_text", JSONObject()
                .put("x", 24).put("y", 36).put("text", "中文说明")))
            .put(runCase("coordinate_label", "add_ellipse", JSONObject()
                .put("x", 100).put("y", 120).put("w", 240).put("h", 120)
                .put("text", "x(B,L,D)")))
            .put(runCase("latex", "add_text", JSONObject()
                .put("x", 40).put("y", 240).put("text", "\$\\frac{a}{b}\$")))
            .put(runCase("sticky_chinese", "add_sticky_note", JSONObject()
                .put("x", 50).put("y", 340).put("text", "便签里的中文会自动换行")))

        val first = WhiteboardScene(pageId = "probe_page")
        val second = WhiteboardScene(pageId = "probe_page")
        val firstOutput = WhiteboardTools.apply(
            first,
            AiToolCall("first", "add_text", JSONObject().put("x", 10).put("y", 10).put("text", "第一次").toString()),
        )
        val secondOutput = WhiteboardTools.apply(
            second,
            AiToolCall("second", "add_text", JSONObject().put("x", 10).put("y", 80).put("text", "第二次").toString()),
        )
        val firstIds = first.snapshot().map { it.id }.toSet()
        val secondIds = second.snapshot().map { it.id }.toSet()
        val uniqueAcrossRuns = firstIds.intersect(secondIds).isEmpty()
        val repeated = JSONObject()
            .put("name", "consecutive_runs")
            .put("ok", !firstOutput.isError && !secondOutput.isError && uniqueAcrossRuns)
            .put("first_id", firstIds.singleOrNull().orEmpty())
            .put("second_id", secondIds.singleOrNull().orEmpty())
        cases.put(repeated)

        val allOk = (0 until cases.length()).all { cases.getJSONObject(it).optBoolean("ok") }
        val result = JSONObject().put("ok", allOk).put("cases", cases)
        val encoded = result.toString()
        Log.i(TAG, encoded)
        resultCode = if (allOk) 1 else 0
        resultData = encoded
    }

    private fun runCase(name: String, tool: String, args: JSONObject): JSONObject {
        val scene = WhiteboardScene(pageId = "probe_page")
        val output = WhiteboardTools.apply(scene, AiToolCall(name, tool, args.toString()))
        val snapshot = scene.snapshot()
        val texts = snapshot.filterIsInstance<TextElement>()
        val formulas = snapshot.filterIsInstance<FormulaElement>()
        val contentIsCorrect = when (name) {
            "plain_chinese" -> texts.singleOrNull()?.text == "中文说明" && formulas.isEmpty()
            "coordinate_label" -> texts.singleOrNull()?.text == "x(B,L,D)" && formulas.isEmpty()
            "latex" -> formulas.singleOrNull()?.latex == "\\frac{a}{b}" && texts.isEmpty()
            "sticky_chinese" -> snapshot.filterIsInstance<StickyNoteElement>()
                .singleOrNull()?.text == "便签里的中文会自动换行"
            else -> true
        }
        return JSONObject()
            .put("name", name)
            .put("ok", !output.isError && contentIsCorrect)
            .put("error", if (output.isError) output.content else "")
            .put("elements", snapshot.size)
            .put("texts", texts.joinToString("|") { it.text })
            .put("formulas", formulas.joinToString("|") { it.latex })
    }

    private companion object {
        const val TAG = "SuixinjiAiTextProbe"
    }
}
