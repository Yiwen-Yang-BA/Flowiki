@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class
)

package com.feng.suixinji.ui.editor

import android.graphics.BitmapFactory
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewFeature
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONTokener
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.Executor

private enum class SearchState { Idle, Searching, Results, Error }

@Composable
fun UnifiedImageSearchPanel(
    initialQuery: String,
    onInsert: (sources: List<String>, query: String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember(initialQuery) { mutableStateOf(initialQuery.trim()) }
    var state by remember { mutableStateOf(if (query.isBlank()) SearchState.Idle else SearchState.Searching) }
    var candidates by remember { mutableStateOf<List<String>>(emptyList()) }
    var results by remember { mutableStateOf<List<String>>(emptyList()) }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var controller by remember { mutableStateOf<WebView?>(null) }
    var searchNonce by remember { mutableStateOf(0) }

    fun startSearch() {
        val q = query.trim()
        if (q.isBlank()) return
        results = emptyList(); candidates = emptyList(); selected = emptySet(); state = SearchState.Searching
        searchNonce++
        controller?.loadUrl(
            "https://www.bing.com/images/search?q=${URLEncoder.encode(q, "UTF-8")}&form=HDRSC2&first=1"
        )
    }

    LaunchedEffect(controller, initialQuery) {
        if (controller != null && initialQuery.isNotBlank()) startSearch()
    }
    LaunchedEffect(candidates, searchNonce) {
        if (candidates.isEmpty()) return@LaunchedEffect
        val validated = withContext(Dispatchers.IO) { validateImages(candidates).take(5) }
        results = validated
        selected = validated.toSet()
        state = if (validated.isEmpty()) SearchState.Error else SearchState.Results
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 8.dp,
        shadowElevation = 10.dp
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("搜索图片", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, "关闭") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextField(
                    value = query, onValueChange = { query = it }, modifier = Modifier.weight(1f),
                    singleLine = true, placeholder = { Text("输入图片关键词") },
                    leadingIcon = { Icon(Icons.Filled.Search, null) }
                )
                FilledTonalButton(onClick = ::startSearch, enabled = query.isNotBlank()) { Text("搜索") }
            }
            when (state) {
                SearchState.Idle -> Text("圈选文字后会自动使用所选内容搜索；也可以直接输入关键词。", color = MaterialTheme.colorScheme.onSurfaceVariant)
                SearchState.Searching -> Row(verticalAlignment = Alignment.CenterVertically) {
                    LoadingIndicator(Modifier.size(34.dp)); Spacer(Modifier.width(12.dp)); Text("正在查找高质量图片…")
                }
                SearchState.Error -> Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("没有取得可用图片，请重试。", Modifier.weight(1f), color = MaterialTheme.colorScheme.onErrorContainer)
                        IconButton(onClick = ::startSearch) { Icon(Icons.Filled.Refresh, "重试") }
                    }
                }
                SearchState.Results -> {
                    HorizontalMultiBrowseCarousel(
                        state = rememberCarouselState { results.size }, modifier = Modifier.fillMaxWidth().height(220.dp),
                        preferredItemWidth = 210.dp, itemSpacing = 10.dp
                    ) { index ->
                        val source = results[index]
                        Box(
                            // maskClip 跟随轮播项的遮罩矩形做形状变形，
                            // 两端收缩的小项才会呈现 M3 规范的胶囊造型（普通 clip 只会裁成长方形）
                            Modifier.fillMaxSize().maskClip(MaterialTheme.shapes.extraLarge)
                                .clickable {
                                    selected = if (source in selected) selected - source
                                    else if (selected.size < 5) selected + source else selected
                                }
                        ) {
                            SearchResultImage(source, Modifier.fillMaxSize())
                            if (source in selected) Surface(
                                Modifier.align(Alignment.TopEnd).padding(8.dp).size(34.dp),
                                shape = CircleShape, color = MaterialTheme.colorScheme.primary
                            ) { Icon(Icons.Filled.Check, "已选择", Modifier.padding(6.dp), tint = MaterialTheme.colorScheme.onPrimary) }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Button(
                            enabled = selected.isNotEmpty(),
                            onClick = {
                                scope.launch {
                                    val stored = withContext(Dispatchers.IO) {
                                        selected.take(5).mapNotNull { downloadIntoApp(context, it) }
                                    }
                                    if (stored.isNotEmpty()) onInsert(stored, query.trim()) else state = SearchState.Error
                                }
                            }
                        ) { Text("插入 ${selected.size} 张") }
                    }
                }
            }
            AndroidView(
                modifier = Modifier.size(2.dp).alpha(.01f),
                factory = { webContext ->
                    if (WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
                        ProxyController.getInstance().setProxyOverride(
                            ProxyConfig.Builder().addDirect().build(), Executor { it.run() }
                        ) {}
                    }
                    WebView(webContext).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.userAgentString = "Mozilla/5.0 (Linux; Android 12; Mobile) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile Safari/537.36"
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView, url: String) {
                                scope.launch {
                                    delay(700)
                                    view.evaluateJavascript(BING_EXTRACT_SCRIPT) { raw ->
                                        candidates = decodeJavaScriptUrls(raw)
                                        if (candidates.isEmpty()) state = SearchState.Error
                                    }
                                }
                            }

                            override fun onReceivedError(view: WebView, request: android.webkit.WebResourceRequest, error: android.webkit.WebResourceError) {
                                if (request.isForMainFrame) state = SearchState.Error
                            }
                        }
                        controller = this
                    }
                },
                update = { controller = it }
            )
        }
    }
}

@Composable
private fun SearchResultImage(source: String, modifier: Modifier) {
    val bitmap by produceState<android.graphics.Bitmap?>(null, source) {
        value = withContext(Dispatchers.IO) { runCatching { URL(source).openStream().use(BitmapFactory::decodeStream) }.getOrNull() }
    }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
        bitmap?.let { Image(it.asImageBitmap(), "搜索图片", Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            ?: LoadingIndicator(Modifier.size(30.dp))
    }
}

private fun decodeJavaScriptUrls(raw: String): List<String> {
    var value: Any? = raw
    repeat(3) {
        if (value is String) value = runCatching { JSONTokener(value as String).nextValue() }.getOrElse { value }
    }
    val array = when (value) {
        is JSONArray -> value as JSONArray
        is String -> runCatching { JSONArray(value as String) }.getOrNull()
        else -> null
    } ?: return emptyList()
    return List(array.length()) { array.optString(it) }.filter { it.startsWith("http") }.distinct()
}

private fun validateImages(urls: List<String>): List<String> {
    val exactHashes = mutableSetOf<String>()
    val perceptualHashes = mutableListOf<Long>()
    return buildList {
        for (url in urls.distinct().take(20)) {
            val bytes = runCatching { downloadBytes(url) }.getOrNull() ?: continue
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth < 320 || bounds.outHeight < 200) continue
            val exact = MessageDigest.getInstance("SHA-256").digest(bytes).take(12).joinToString("") { "%02x".format(it) }
            if (!exactHashes.add(exact)) continue
            // 感知去重：同一照片的原图/缩略图/再压缩版本字节不同但内容相同，
            // 用差值哈希（dHash）按内容判重，汉明距离 <= 6 视为同一张图。
            val perceptual = perceptualHash(bytes, bounds.outWidth)
            if (perceptual != null) {
                if (perceptualHashes.any { (it xor perceptual).countOneBits() <= 6 }) continue
                perceptualHashes += perceptual
            }
            add(url)
            if (size >= 5) break
        }
    }
}

/** 9x8 灰度差值哈希：同一张图片的不同尺寸/压缩版本会得到几乎相同的 64 位哈希。 */
private fun perceptualHash(bytes: ByteArray, boundsWidth: Int): Long? {
    val options = BitmapFactory.Options().apply {
        var sample = 1
        while (boundsWidth / (sample * 2) >= 64) sample *= 2
        inSampleSize = sample
    }
    val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
    val scaled = android.graphics.Bitmap.createScaledBitmap(bitmap, 9, 8, true)
    if (scaled !== bitmap) bitmap.recycle()
    fun luma(pixel: Int): Int =
        (pixel shr 16 and 0xFF) * 299 + (pixel shr 8 and 0xFF) * 587 + (pixel and 0xFF) * 114
    var hash = 0L
    var bit = 0
    for (y in 0 until 8) {
        for (x in 0 until 8) {
            if (luma(scaled.getPixel(x, y)) > luma(scaled.getPixel(x + 1, y))) hash = hash or (1L shl bit)
            bit++
        }
    }
    scaled.recycle()
    return hash
}

private fun downloadBytes(source: String): ByteArray {
    val connection = (URL(source).openConnection() as HttpURLConnection).apply {
        connectTimeout = 6_000; readTimeout = 10_000; instanceFollowRedirects = true
        setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 12) AppleWebKit/537.36 Mobile Safari/537.36")
        setRequestProperty("Referer", "https://www.bing.com/")
        setRequestProperty("Accept", "image/avif,image/webp,image/*,*/*;q=0.8")
    }
    try {
        require(connection.responseCode in 200..299)
        val output = ByteArrayOutputStream()
        connection.inputStream.use { input ->
            val buffer = ByteArray(8192); var total = 0
            while (true) {
                val count = input.read(buffer); if (count < 0) break
                total += count; require(total <= 12 * 1024 * 1024)
                output.write(buffer, 0, count)
            }
        }
        return output.toByteArray().also { require(it.isNotEmpty()) }
    } finally { connection.disconnect() }
}

private fun downloadIntoApp(context: android.content.Context, source: String): String? = runCatching {
    val bytes = downloadBytes(source)
    val directory = java.io.File(context.filesDir, "note_images").apply { mkdirs() }
    val file = java.io.File(directory, "${System.currentTimeMillis()}-${source.hashCode()}.img")
    file.writeBytes(bytes)
    "file://${file.absolutePath}"
}.getOrNull()

private const val BING_EXTRACT_SCRIPT = """
(() => {
  // 每个结果只取一个地址：优先原图 murl，取不到再退回缩略图 turl。
  // 旧版把 murl 和 turl 同时放进候选，同一张照片两个不同 URL，
  // 字节级去重拦不住，结果页经常出现两张一模一样的图。
  const primary = [];
  for (const link of Array.from(document.querySelectorAll('a.iusc'))) {
    try {
      const data = JSON.parse(link.getAttribute('m') || '{}');
      const url = data.murl || data.turl;
      if (/^https?:\/\//i.test(url || '')) primary.push(url);
    } catch (_) {}
  }
  if (primary.length > 0) return JSON.stringify(Array.from(new Set(primary)).slice(0, 20));
  // 页面结构变化时的兜底：直接收集可见图片元素（多为缩略图）
  const fallback = [];
  for (const image of Array.from(document.querySelectorAll('img.mimg, img'))) {
    const url = image.currentSrc || image.src || '';
    if (/^https?:\/\//i.test(url) && (image.naturalWidth || 0) > 180 && (image.naturalHeight || 0) > 120) fallback.push(url);
  }
  return JSON.stringify(Array.from(new Set(fallback)).slice(0, 20));
})()
"""
