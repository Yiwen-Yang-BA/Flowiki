package com.feng.suixinji.ai

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONArray
import kotlin.coroutines.resume

/** AI 抽取出的一条待办草稿；time 为空表示未指定时间。 */
data class TodoDraft(val text: String, val hour: Int = -1, val minute: Int = 0)

/**
 * 待办录入：把「照片文字」或「语音转写」这类真实输入，交给聊天模型**抽取**成
 * 待办条目——只提取用户已经写下/说出的事项，绝不编造未提及的日常。
 */
object TodoIngest {

    /** 本地 OCR：识别照片中的文字（中文 + 拉丁）。 */
    suspend fun recognizeText(context: Context, uri: Uri): String {
        val image = InputImage.fromFilePath(context, uri)
        val recognizer = TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
        return suspendCancellableCoroutine { cont ->
            recognizer.process(image)
                .addOnSuccessListener { result -> if (cont.isActive) cont.resume(result.text) }
                .addOnFailureListener { if (cont.isActive) cont.resume("") }
                .addOnCompleteListener { recognizer.close() }
        }
    }

    /**
     * 把原始文字交给 AI 抽取为待办。返回空列表表示没有可提取的事项。
     * 用 JSON 数组约定输出，解析失败时回退到逐行文本。
     */
    suspend fun extractTodos(context: Context, rawText: String): Result<List<TodoDraft>> {
        if (rawText.isBlank()) return Result.success(emptyList())
        val instruction = buildString {
            append("你是待办事项抽取助手。用户会给你一段来自照片文字识别或语音转写的原始内容，")
            append("其中可能夹杂噪声。请只提取用户明确写下或说出的、可执行的待办/计划事项，")
            append("不要新增、不要编造、不要补全用户没有提到的日常事项。")
            append("如果原文里带有时间（如“下午三点”“08:00”“晚上八点半”），把它归一化为 24 小时制 HH:mm。")
            append("以 JSON 数组输出，每个元素形如 {\"text\":\"事项文本\",\"time\":\"HH:mm 或空字符串\"}。")
            append("事项文本要简洁。只输出 JSON，不要解释、不要代码块围栏。")
            append("如果没有任何可提取的待办，输出 []。")
        }
        return ModelAiClient.streamChat(context, instruction, rawText, onDelta = {}).map { answer ->
            parse(answer)
        }
    }

    private fun parse(answer: String): List<TodoDraft> {
        val jsonText = answer.substringAfter("```json", answer).substringAfter('[', "")
            .let { if (it.isEmpty()) answer else "[$it" }
            .let { text ->
                val start = text.indexOf('[')
                val end = text.lastIndexOf(']')
                if (start >= 0 && end > start) text.substring(start, end + 1) else text
            }
        runCatching {
            val array = JSONArray(jsonText)
            val drafts = buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val text = obj.optString("text").trim()
                    if (text.isBlank()) continue
                    val time = obj.optString("time").trim()
                    val (h, m) = parseTime(time)
                    add(TodoDraft(text.take(80), h, m))
                }
            }
            if (drafts.isNotEmpty()) return drafts
        }
        // 回退：逐行清洗
        return answer.lines()
            .map { it.replace(Regex("^[\\s\\-*•·\\d.、)）\\[\\]]+"), "").trim() }
            .filter { it.isNotBlank() && it.length <= 80 && !it.startsWith("{") && !it.startsWith("[") }
            .take(8)
            .map { TodoDraft(it) }
    }

    private fun parseTime(value: String): Pair<Int, Int> {
        val match = Regex("(\\d{1,2}):(\\d{2})").find(value) ?: return -1 to 0
        val h = match.groupValues[1].toIntOrNull()?.coerceIn(0, 23) ?: return -1 to 0
        val m = match.groupValues[2].toIntOrNull()?.coerceIn(0, 59) ?: 0
        return h to m
    }
}
