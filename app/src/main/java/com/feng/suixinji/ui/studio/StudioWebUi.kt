@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package com.feng.suixinji.ui.studio

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.view.ViewGroup
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.key
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.geometry.Offset
import com.feng.suixinji.ui.editor.StreamingMarkdownContent
import com.feng.suixinji.web.SearchEngine
import com.feng.suixinji.web.SearchHit
import com.feng.suixinji.web.WebSearchRequest
import com.feng.suixinji.web.WebViewSearchCodec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

/** Search engines exposed by Studio's local, device-side WebView search runtime. */
enum class StudioSearchEngine(val displayName: String) {
    BING("Bing"),
    SOGOU("搜狗"),
    GOOGLE("Google"),
    BAIDU("百度"),
}

data class StudioWebSettings(
    val enabled: Boolean = false,
    val engines: Set<StudioSearchEngine> = setOf(StudioSearchEngine.BING),
) {
    val effectiveEngines: Set<StudioSearchEngine>
        get() = engines.ifEmpty { setOf(StudioSearchEngine.BING) }
}

/** One entry of the agent trajectory shown above the answer. */
enum class StudioTrailKind {
    THINKING,
    PLAN,
    SEARCH,
    READ,
    DRAW,
    ANSWER,
    ERROR,
}

@Immutable
data class StudioTrailStep(
    val id: String,
    val kind: StudioTrailKind,
    val text: String,
    val done: Boolean = false,
)

data class StudioSearchResultUi(
    val sourceId: String,
    val engine: StudioSearchEngine,
    val query: String,
    val rank: Int,
    val title: String,
    val url: String,
    val snippet: String = "",
)

data class StudioSourceUi(
    val id: String,
    val title: String,
    val url: String,
    val excerpt: String,
    val engine: StudioSearchEngine? = null,
    val fetchedAtMillis: Long? = null,
    val citationIndex: Int = 0,
)

/**
 * Claude-style agent trajectory: thinking, searches and page reads interleaved in the order they
 * actually happened. Auto-expanded while the run is active, collapses to a one-line summary once
 * the answer starts; tap the header to review the full trail at any time.
 */
@Composable
fun StudioAgentTrailCard(
    messageId: String,
    steps: List<StudioTrailStep>,
    active: Boolean,
    modifier: Modifier = Modifier,
) {
    if (steps.isEmpty()) return
    var expanded by rememberSaveable(messageId) { mutableStateOf(active) }
    var autoCollapsed by rememberSaveable(messageId) { mutableStateOf(!active) }
    LaunchedEffect(active) {
        if (!active && !autoCollapsed) {
            autoCollapsed = true
            expanded = false
        }
    }
    val hasError = steps.any { it.kind == StudioTrailKind.ERROR }
    val actionCount = steps.count { it.kind != StudioTrailKind.THINKING }
    val headline = when {
        active -> steps.lastOrNull { !it.done && it.kind != StudioTrailKind.THINKING }?.text
            ?: "正在思考…"
        hasError -> "联网检索中断"
        else -> "行动轨迹 · $actionCount 步"
    }
    val spatialFloatSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = spatialFloatSpec,
        label = "trailChevron"
    )
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = if (hasError) MaterialTheme.colorScheme.errorContainer.copy(alpha = .5f)
        else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = .42f),
    ) {
        Column {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (active) {
                    LoadingIndicator(Modifier.size(22.dp))
                } else {
                    Icon(
                        if (hasError) Icons.Filled.ErrorOutline else Icons.Filled.Route,
                        contentDescription = null,
                        Modifier.size(20.dp),
                        tint = if (hasError) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.primary,
                    )
                }
                Text(
                    headline,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Icon(
                    Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "收起" else "展开",
                    Modifier.size(20.dp).graphicsLayer { rotationZ = chevronRotation },
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val spatialSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntSize>()
            val effectsSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn(effectsSpec) + expandVertically(animationSpec = spatialSpec),
                exit = fadeOut(effectsSpec) + shrinkVertically(animationSpec = spatialSpec)
            ) {
                Column(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                    steps.forEachIndexed { index, step ->
                        key(step.id) {
                            val visibleState = remember {
                                MutableTransitionState(false).apply { targetState = true }
                            }
                            AnimatedVisibility(
                                visibleState = visibleState,
                                enter = fadeIn(effectsSpec) + expandVertically(animationSpec = spatialSpec)
                            ) {
                                StudioTrailStepRow(
                                    step = step,
                                    streamingThinking = active && index == steps.lastIndex &&
                                        step.kind == StudioTrailKind.THINKING && !step.done,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun Modifier.shimmerHighlight(progress: Float): Modifier = this
    .graphicsLayer(alpha = 0.99f)
    .drawWithContent {
        drawContent()
        val width = size.width
        val height = size.height
        val x = progress * width
        val brush = Brush.linearGradient(
            colors = listOf(
                Color.Transparent,
                Color.White.copy(alpha = 0.48f),
                Color.Transparent,
            ),
            start = Offset(x - width * 0.4f, 0f),
            end = Offset(x, height),
            tileMode = TileMode.Clamp
        )
        drawRect(
            brush = brush,
            blendMode = BlendMode.SrcAtop
        )
    }

@Composable
private fun StudioTrailStepRow(step: StudioTrailStep, streamingThinking: Boolean) {
    val isLatest = !step.done && step.kind != StudioTrailKind.THINKING
    val progress = if (isLatest) {
        val transition = rememberInfiniteTransition(label = "shimmer")
        val anim by transition.animateFloat(
            initialValue = -1.2f,
            targetValue = 2.2f,
            animationSpec = infiniteRepeatable(
                animation = keyframes {
                    durationMillis = 3200
                    -1.2f at 0
                    2.2f at 2800 using CubicBezierEasing(0.2f, 0f, 0f, 1f)
                    2.2f at 3200
                },
                repeatMode = RepeatMode.Restart
            ),
            label = "shimmerOffset"
        )
        anim
    } else 0f

    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .then(if (isLatest) Modifier.shimmerHighlight(progress) else Modifier),
        verticalAlignment = if (step.kind == StudioTrailKind.THINKING) Alignment.Top
        else Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            step.kind.trailIcon(),
            contentDescription = null,
            Modifier.size(18.dp).padding(top = if (step.kind == StudioTrailKind.THINKING) 2.dp else 0.dp),
            tint = when (step.kind) {
                StudioTrailKind.ERROR -> MaterialTheme.colorScheme.error
                StudioTrailKind.THINKING -> MaterialTheme.colorScheme.onSurfaceVariant
                else -> MaterialTheme.colorScheme.primary
            },
        )
        if (step.kind == StudioTrailKind.THINKING) {
            if (streamingThinking) {
                val thinkingScroll = rememberScrollState()
                val spatialSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
                LaunchedEffect(step.text.length) { thinkingScroll.animateScrollTo(thinkingScroll.maxValue, spatialSpec) }
                StreamingMarkdownContent(
                    markdown = step.text,
                    streaming = true,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(max = 200.dp)
                        .verticalScroll(thinkingScroll),
                    baseStyle = MaterialTheme.typography.bodySmall,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    showStreamingIndicator = false,
                    allowImages = false,
                )
            } else {
                Text(
                    step.text,
                    modifier = Modifier.weight(1f),
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            Text(
                step.text,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.labelLarge,
                color = if (step.kind == StudioTrailKind.ERROR) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

private fun StudioTrailKind.trailIcon() = when (this) {
    StudioTrailKind.THINKING -> Icons.Filled.Psychology
    StudioTrailKind.PLAN -> Icons.Filled.Checklist
    StudioTrailKind.SEARCH -> Icons.Filled.Search
    StudioTrailKind.READ -> Icons.AutoMirrored.Filled.MenuBook
    StudioTrailKind.DRAW -> Icons.Filled.Draw
    StudioTrailKind.ANSWER -> Icons.Filled.EditNote
    StudioTrailKind.ERROR -> Icons.Filled.ErrorOutline
}

@Composable
fun StudioSourceChips(
    sources: List<StudioSourceUi>,
    onSourceClick: (StudioSourceUi) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (sources.isEmpty()) return
    Row(
        modifier = modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        sources.forEachIndexed { index, source ->
            AssistChip(
                onClick = { onSourceClick(source) },
                modifier = Modifier.widthIn(max = 240.dp),
                label = {
                    Text(
                        "${source.citationIndex}  ${source.title.ifBlank { source.hostLabel() }}",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                leadingIcon = { Icon(Icons.Filled.Link, contentDescription = null, Modifier.size(16.dp)) },
            )
        }
    }
}

/** Adaptive source details: a standard side surface on tablets and a modal bottom sheet when narrow. */
@Composable
fun StudioSourceSheet(
    source: StudioSourceUi?,
    wide: Boolean,
    onDismiss: () -> Unit,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (source == null) return
    if (wide) {
        Surface(
            modifier = modifier.fillMaxHeight().widthIn(min = 340.dp, max = 420.dp),
            shape = RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 1.dp,
            shadowElevation = 6.dp,
        ) {
            StudioSourceSheetContent(source, onDismiss, onOpenUrl)
        }
    } else {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            StudioSourceSheetContent(
                source = source,
                onDismiss = onDismiss,
                onOpenUrl = onOpenUrl,
                modifier = Modifier.heightIn(max = 640.dp),
            )
        }
    }
}

@Composable
private fun StudioSourceSheetContent(
    source: StudioSourceUi,
    onDismiss: () -> Unit,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("来源 【${source.citationIndex}】", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Text(
                    source.title.ifBlank { source.hostLabel() },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = "关闭来源") }
        }
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
        ) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(source.hostLabel(), style = MaterialTheme.typography.labelLarge)
                source.engine?.let {
                    Text(
                        "经 ${it.displayName} 发现",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    source.url,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text("引用片段", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Text(
            source.excerpt.ifBlank { "此来源没有可显示的正文片段。" },
            style = MaterialTheme.typography.bodyLarge,
            color = if (source.excerpt.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant
            else MaterialTheme.colorScheme.onSurface,
        )
        TextButton(onClick = { onOpenUrl(source.url) }) {
            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("在网页中打开")
        }
    }
}

/** Controller retained by Studio while the hidden host is in Composition. */
class StudioWebSearchController internal constructor() {
    @Volatile
    private var runtime: StudioWebSearchRuntime? = null

    internal fun attach(next: StudioWebSearchRuntime) {
        runtime = next
    }

    internal fun detach(old: StudioWebSearchRuntime) {
        if (runtime === old) runtime = null
    }

    /** Concurrent calls are welcome: engines run in parallel; the same engine queues internally. */
    suspend fun search(
        query: String,
        engines: Set<StudioSearchEngine>,
    ): List<StudioSearchResultUi> {
        val normalizedQuery = query.trim()
        require(normalizedQuery.isNotEmpty()) { "搜索词不能为空" }
        val normalizedEngines = engines.ifEmpty { setOf(StudioSearchEngine.BING) }
        val active = runtime ?: error("Studio 本地搜索宿主尚未就绪")
        return active.search(normalizedQuery, normalizedEngines)
    }

    /** 回答配图检索：走与笔记贴纸搜图同一条 WebView 链路，返回 https 图片直链。 */
    suspend fun searchImages(query: String): List<String> {
        val normalizedQuery = query.trim()
        require(normalizedQuery.isNotEmpty()) { "搜索词不能为空" }
        val active = runtime ?: error("Studio 本地搜索宿主尚未就绪")
        return active.searchImages(normalizedQuery)
    }
}

@Composable
fun rememberStudioWebSearchController(): StudioWebSearchController = remember {
    StudioWebSearchController()
}

/**
 * Invisible local search host. It deliberately exposes no JavaScript bridge, denies file/content
 * access, and destroys every WebView when leaving Composition.
 */
@Composable
fun StudioLocalSearchHost(
    controller: StudioWebSearchController,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val runtime = remember(context) { StudioWebSearchRuntime(context) }
    DisposableEffect(controller, runtime) {
        controller.attach(runtime)
        onDispose {
            controller.detach(runtime)
            runtime.destroy()
        }
    }
    AndroidView(
        modifier = modifier.size(1.dp).alpha(.01f),
        factory = { viewContext ->
            FrameLayout(viewContext).also { container ->
                container.layoutParams = ViewGroup.LayoutParams(1, 1)
                runtime.attachContainer(container)
            }
        },
    )
}

internal class StudioWebSearchRuntime(private val context: android.content.Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val searchSlots = Semaphore(2)
    private val sessions = mutableMapOf<StudioSearchEngine, EngineSearchSession>()
    private val imageSlots = Semaphore(2)
    private val imageSessions = mutableListOf<ImageSearchSession>()
    private var imageRoundRobin = 0
    private var container: FrameLayout? = null
    private var destroyed = false

    fun attachContainer(value: FrameLayout) {
        check(!destroyed)
        container = value
    }

    suspend fun search(
        query: String,
        engines: Set<StudioSearchEngine>,
    ): List<StudioSearchResultUi> = withContext(Dispatchers.Main.immediate) {
        check(!destroyed) { "Studio 本地搜索宿主已销毁" }
        val parent = container ?: error("Studio 本地搜索 WebView 尚未挂载")
        val ordered = StudioSearchEngine.entries.filter { it in engines }
        val perEngine = coroutineScope {
            ordered.map { engine ->
                async {
                    searchSlots.withPermit {
                        val session = sessions.getOrPut(engine) {
                            EngineSearchSession(context, parent, engine, scope)
                        }
                        engine to session.search(query)
                    }
                }
            }.awaitAll()
        }.toMap()
        mergeRoundRobin(ordered, perEngine)
    }

    /** 最多两个图片 WebView 并行；同一 WebView 内的查询在会话锁上排队。 */
    suspend fun searchImages(query: String): List<String> = withContext(Dispatchers.Main.immediate) {
        check(!destroyed) { "Studio 本地搜索宿主已销毁" }
        val parent = container ?: error("Studio 本地搜索 WebView 尚未挂载")
        imageSlots.withPermit {
            val session = if (imageSessions.size < 2) {
                ImageSearchSession(context, parent, scope).also { imageSessions += it }
            } else {
                imageRoundRobin = (imageRoundRobin + 1) % imageSessions.size
                imageSessions[imageRoundRobin]
            }
            session.search(query)
        }
    }

    fun destroy() {
        if (destroyed) return
        destroyed = true
        scope.coroutineContext[Job]?.cancel()
        sessions.values.forEach(EngineSearchSession::destroy)
        sessions.clear()
        imageSessions.forEach(ImageSearchSession::destroy)
        imageSessions.clear()
        container?.removeAllViews()
        container = null
    }
}

@SuppressLint("SetJavaScriptEnabled")
private class EngineSearchSession(
    context: android.content.Context,
    parent: FrameLayout,
    private val engine: StudioSearchEngine,
    private val scope: CoroutineScope,
) {
    private var generation = 0L
    private var currentRequest: WebSearchRequest? = null
    private var pending: CompletableDeferred<List<StudioSearchResultUi>>? = null
    private var extractionJob: Job? = null

    /** One WebView can only render one query at a time; concurrent callers line up here. */
    private val queryLock = Mutex()

    private val webView = WebView(context).apply {
        // Keep a realistic layout viewport while the one-pixel parent clips the invisible view.
        // Several search pages omit result containers when measured at a one-pixel CSS viewport.
        layoutParams = FrameLayout.LayoutParams(1080, 1600)
        settings.apply {
            javaScriptEnabled = true
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            domStorageEnabled = true
            databaseEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            allowFileAccessFromFileURLs = false
            allowUniversalAccessFromFileURLs = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            cacheMode = WebSettings.LOAD_DEFAULT
            blockNetworkImage = true
            loadsImagesAutomatically = false
            mediaPlaybackRequiresUserGesture = true
            saveFormData = false
            setGeolocationEnabled(false)
            userAgentString = SEARCH_USER_AGENT
        }
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                if (!request.isForMainFrame) return false
                return currentRequest?.isAllowedMainFrameUrl(request.url.toString()) != true
            }

            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                extractionJob?.cancel()
            }

            override fun onPageFinished(view: WebView, url: String) {
                scheduleExtraction(generation, firstDelayMillis = 550L)
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) complete(generation, emptyList())
            }
        }
        parent.addView(this)
    }

    // Bing 的人机校验壳页面与重 JS 的 SERP 都需要时间：校验脚本自动通过后会整页重载
    // （onPageStarted 会取消旧的提取轮询并在新页面重新开始），单次加载内也持续轮询
    // 到接近 15 秒的会话上限，而不是两次就放弃。
    private val extractionAttempts = 12

    suspend fun search(query: String): List<StudioSearchResultUi> = queryLock.withLock {
        generation++
        val token = generation
        val request = WebViewSearchCodec.request(engine.toWebEngine(), query)
        currentRequest = request
        extractionJob?.cancel()
        pending?.completeExceptionally(CancellationException("Superseded by a newer Studio search"))
        val result = CompletableDeferred<List<StudioSearchResultUi>>()
        pending = result
        webView.stopLoading()
        webView.settings.userAgentString = request.userAgent
        webView.loadUrl(request.url)
        return withTimeoutOrNull(SEARCH_TIMEOUT_MILLIS) { result.await() }.orEmpty().also {
            if (!result.isCompleted) result.cancel()
            if (token == generation && pending === result) pending = null
        }
    }

    private fun scheduleExtraction(token: Long, firstDelayMillis: Long) {
        extractionJob?.cancel()
        extractionJob = scope.launch {
            delay(firstDelayMillis)
            extract(token, attemptsRemaining = extractionAttempts)
        }
    }

    private fun extract(token: Long, attemptsRemaining: Int) {
        if (token != generation || pending?.isCompleted != false) return
        val request = currentRequest ?: return
        webView.evaluateJavascript(request.extractionScript) { raw ->
            if (token != generation || pending?.isCompleted != false) return@evaluateJavascript
            val decoded = WebViewSearchCodec.decode(request.engine, request.query, raw).map(SearchHit::toStudioUi)
            // 诊断日志：landed URL 能直接暴露搜索被验证码/安全页劫持的情况。
            android.util.Log.d(
                "StudioSearch",
                "engine=${engine.name} query=\"${request.query}\" landed=${webView.url} " +
                    "items=${decoded.size} retriesLeft=$attemptsRemaining",
            )
            if (decoded.isNotEmpty() || attemptsRemaining <= 0) {
                complete(token, decoded)
            } else {
                extractionJob = scope.launch {
                    delay(700L)
                    extract(token, attemptsRemaining - 1)
                }
            }
        }
    }

    private fun complete(token: Long, value: List<StudioSearchResultUi>) {
        if (token != generation) return
        pending?.takeIf { !it.isCompleted }?.complete(value)
    }

    fun destroy() {
        generation++
        extractionJob?.cancel()
        pending?.cancel()
        pending = null
        webView.stopLoading()
        (webView.parent as? ViewGroup)?.removeView(webView)
        webView.removeAllViews()
        webView.destroy()
    }
}

/**
 * 隐藏 WebView 的 Bing 图片搜索会话。与笔记贴纸搜图使用完全相同的入口
 * （移动 UA + form=HDRSC2）与 DOM 提取脚本——那条链路在真机上长期可用；
 * 直连 HTTP 抓 HTML 的老路会被反爬壳页拦下，拿不到完整结果。
 */
@SuppressLint("SetJavaScriptEnabled")
private class ImageSearchSession(
    context: android.content.Context,
    parent: FrameLayout,
    private val scope: CoroutineScope,
) {
    private var generation = 0L
    private var pending: CompletableDeferred<List<String>>? = null
    private var extractionJob: Job? = null

    /** 一个 WebView 一次只渲染一个查询；并发调用在这里排队。 */
    private val queryLock = Mutex()

    private val webView = WebView(context).apply {
        layoutParams = FrameLayout.LayoutParams(1080, 1600)
        settings.apply {
            javaScriptEnabled = true
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            allowFileAccessFromFileURLs = false
            allowUniversalAccessFromFileURLs = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            mediaPlaybackRequiresUserGesture = true
            saveFormData = false
            setGeolocationEnabled(false)
            userAgentString = IMAGE_SEARCH_USER_AGENT
        }
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                if (!request.isForMainFrame) return false
                val host = request.url.host?.lowercase().orEmpty()
                return !(host == "bing.com" || host.endsWith(".bing.com"))
            }

            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                extractionJob?.cancel()
            }

            override fun onPageFinished(view: WebView, url: String) {
                scheduleExtraction(generation, firstDelayMillis = 700L)
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) complete(generation, emptyList())
            }
        }
        parent.addView(this)
    }

    suspend fun search(query: String): List<String> = queryLock.withLock {
        generation++
        val token = generation
        extractionJob?.cancel()
        pending?.completeExceptionally(CancellationException("Superseded by a newer Studio image search"))
        val result = CompletableDeferred<List<String>>()
        pending = result
        webView.stopLoading()
        val encoded = java.net.URLEncoder.encode(query.trim(), "UTF-8")
        webView.loadUrl("https://www.bing.com/images/search?q=$encoded&form=HDRSC2&first=1")
        return withTimeoutOrNull(SEARCH_TIMEOUT_MILLIS) { result.await() }.orEmpty().also {
            if (!result.isCompleted) result.cancel()
            if (token == generation && pending === result) pending = null
        }
    }

    private fun scheduleExtraction(token: Long, firstDelayMillis: Long) {
        extractionJob?.cancel()
        extractionJob = scope.launch {
            delay(firstDelayMillis)
            extract(token, attemptsRemaining = 10)
        }
    }

    private fun extract(token: Long, attemptsRemaining: Int) {
        if (token != generation || pending?.isCompleted != false) return
        webView.evaluateJavascript(IMAGE_EXTRACT_SCRIPT) { raw ->
            if (token != generation || pending?.isCompleted != false) return@evaluateJavascript
            // manifest 禁用明文流量：http 图源在端上加载不出来，这里直接过滤
            val decoded = decodeImageUrls(raw).filter { it.startsWith("https://") }
            android.util.Log.d(
                "StudioImageSearch",
                "landed=${webView.url} items=${decoded.size} retriesLeft=$attemptsRemaining",
            )
            if (decoded.isNotEmpty() || attemptsRemaining <= 0) {
                complete(token, decoded)
            } else {
                extractionJob = scope.launch {
                    delay(700L)
                    extract(token, attemptsRemaining - 1)
                }
            }
        }
    }

    private fun complete(token: Long, value: List<String>) {
        if (token != generation) return
        pending?.takeIf { !it.isCompleted }?.complete(value)
    }

    fun destroy() {
        generation++
        extractionJob?.cancel()
        pending?.cancel()
        pending = null
        webView.stopLoading()
        (webView.parent as? ViewGroup)?.removeView(webView)
        webView.removeAllViews()
        webView.destroy()
    }
}

/** 与贴纸搜图相同的解码：evaluateJavascript 返回 JSON-quoted 字符串，最多解三层。 */
private fun decodeImageUrls(raw: String): List<String> {
    var value: Any? = raw
    repeat(3) {
        if (value is String) {
            value = runCatching { org.json.JSONTokener(value as String).nextValue() }.getOrElse { value }
        }
    }
    val array = when (value) {
        is org.json.JSONArray -> value as org.json.JSONArray
        is String -> runCatching { org.json.JSONArray(value as String) }.getOrNull()
        else -> null
    } ?: return emptyList()
    return List(array.length()) { array.optString(it) }.filter { it.startsWith("http") }.distinct()
}

private const val IMAGE_SEARCH_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 12; Mobile) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile Safari/537.36"

/**
 * 与贴纸搜图同源的提取脚本：每个结果只取一个地址，优先原图 murl，取不到再退回缩略图 turl。
 */
private const val IMAGE_EXTRACT_SCRIPT = """
(() => {
  const primary = [];
  for (const link of Array.from(document.querySelectorAll('a.iusc'))) {
    try {
      const data = JSON.parse(link.getAttribute('m') || '{}');
      const url = data.murl || data.turl;
      if (/^https?:\/\//i.test(url || '')) primary.push(url);
    } catch (_) {}
  }
  if (primary.length > 0) return JSON.stringify(Array.from(new Set(primary)).slice(0, 20));
  const fallback = [];
  for (const image of Array.from(document.querySelectorAll('img.mimg, img'))) {
    const url = image.currentSrc || image.src || '';
    if (/^https?:\/\//i.test(url) && (image.naturalWidth || 0) > 180 && (image.naturalHeight || 0) > 120) fallback.push(url);
  }
  return JSON.stringify(Array.from(new Set(fallback)).slice(0, 20));
})()
"""

private fun StudioSearchEngine.toWebEngine(): SearchEngine = SearchEngine.valueOf(name)

private fun SearchHit.toStudioUi(): StudioSearchResultUi = StudioSearchResultUi(
    sourceId = sourceId,
    engine = StudioSearchEngine.valueOf(engine.name),
    query = query,
    rank = rank,
    title = title,
    url = url,
    snippet = snippet,
)

private fun mergeRoundRobin(
    engines: List<StudioSearchEngine>,
    results: Map<StudioSearchEngine, List<StudioSearchResultUi>>,
): List<StudioSearchResultUi> = buildList {
    val seen = hashSetOf<String>()
    val maxSize = results.values.maxOfOrNull(List<StudioSearchResultUi>::size) ?: 0
    for (rank in 0 until maxSize) {
        engines.forEach { engine ->
            val hit = results[engine]?.getOrNull(rank) ?: return@forEach
            val key = hit.url.substringBefore('#').lowercase(Locale.ROOT)
            if (seen.add(key)) add(hit)
        }
    }
}

private fun StudioSourceUi.hostLabel(): String = runCatching {
    Uri.parse(url).host?.removePrefix("www.")
}.getOrNull().orEmpty().ifBlank { "网页来源" }

private const val SEARCH_TIMEOUT_MILLIS = 15_000L
private const val SEARCH_USER_AGENT =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) " +
        "Chrome/128.0.0.0 Safari/537.36"
