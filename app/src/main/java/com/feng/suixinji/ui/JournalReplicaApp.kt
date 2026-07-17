@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.ui.ExperimentalComposeUiApi::class
)

package com.feng.suixinji.ui

import android.view.MotionEvent
import android.webkit.WebView
import android.webkit.WebViewClient
import android.graphics.BitmapFactory
import android.content.Context
import android.content.res.Configuration
import com.feng.suixinji.ui.theme.SuixinjiTheme
import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalUriHandler
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.collect
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateTo
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.contextmenu.builder.item
import androidx.compose.foundation.text.contextmenu.modifier.appendTextContextMenuComponents
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.FormatPaint
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.Redo
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ViewWeek
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.filled.AccessTimeFilled
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Web
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Mouse
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.toShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.rememberBottomSheetScaffoldState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SearchBar
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.Saver
import org.json.JSONArray
import org.json.JSONObject
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle

import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.layout.ContentScale
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.async
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.collectLatest
import java.net.URL
import java.net.URLEncoder
import com.feng.suixinji.ai.ChatOptions
import com.feng.suixinji.ai.AiAgentMessage
import com.feng.suixinji.ai.ModelAiClient
import com.feng.suixinji.ai.ModelProviderSettingsStore
import com.feng.suixinji.ai.ModelReasoningProfile
import com.feng.suixinji.ai.ModelReasoningProfiles
import com.feng.suixinji.ai.ReasoningAvailability
import com.feng.suixinji.ai.TodoDraft
import com.feng.suixinji.ai.TodoIngest
import com.feng.suixinji.ai.StreamingImagePrefetcher
import com.feng.suixinji.ai.StudioImageSearchTool
import com.feng.suixinji.ai.WhiteboardAgent
import com.feng.suixinji.ai.StudioWebAgentEngine
import com.feng.suixinji.ai.StudioWebAgentResult
import com.feng.suixinji.ai.WebAgentEvent
import com.feng.suixinji.ai.WebAgentPhase
import com.feng.suixinji.web.FetchBatchResult
import com.feng.suixinji.web.LocalWebFetcher
import com.feng.suixinji.web.SearchEngine
import com.feng.suixinji.web.SearchHit
import com.feng.suixinji.ui.editor.CanvasElement
import com.feng.suixinji.ui.editor.DocumentV2
import com.feng.suixinji.ui.editor.NoteSummary
import com.feng.suixinji.ui.editor.PageV2
import com.feng.suixinji.ui.editor.WhiteboardScenePreview
import com.feng.suixinji.ui.editor.IncrementalMarkdownEngine
import com.feng.suixinji.ui.editor.MarkdownSnapshot
import com.feng.suixinji.ui.editor.MarkdownRenderBlock
import com.feng.suixinji.ui.editor.StreamingMarkdownBlock
import com.feng.suixinji.ui.editor.StreamingMarkdownContent
import com.feng.suixinji.ui.editor.UnifiedDocumentStore
import com.feng.suixinji.ui.editor.UnifiedJournalEditorScreen
import com.feng.suixinji.ui.editor.collectMarkdownStreamByFrame
import com.feng.suixinji.ui.editor.markdownBlockContentType
import com.feng.suixinji.ui.editor.uid
import com.feng.suixinji.ui.settings.ModelSettingsDialog
import com.feng.suixinji.ui.studio.StudioLocalSearchHost
import com.feng.suixinji.ui.studio.StudioSearchEngine
import com.feng.suixinji.ui.studio.StudioSourceChips
import com.feng.suixinji.ui.studio.StudioSourceSheet
import com.feng.suixinji.ui.studio.StudioSourceUi
import com.feng.suixinji.ui.studio.StudioAgentTrailCard
import com.feng.suixinji.ui.studio.StudioTrailKind
import com.feng.suixinji.ui.studio.StudioTrailStep
import com.feng.suixinji.ui.studio.StudioWebPreferences
import com.feng.suixinji.ui.studio.StudioWebSettings
import com.feng.suixinji.ui.studio.rememberStudioWebSearchController

private val GoogleSansFlex = FontFamily(android.graphics.Typeface.create("google-sans-flex", android.graphics.Typeface.NORMAL))

private enum class JournalRoute { Home, Search, Editor, NewPage }

enum class JournalTab(val label: String, val icon: ImageVector) {
    Notes("笔记", Icons.Filled.List),
    Studio("Studio", Icons.Filled.Forum),
    Insights("洞察", Icons.Filled.Analytics)
}
private fun formatNoteDate(timestamp: Long): String =
    java.text.SimpleDateFormat("yyyy年M月d日", java.util.Locale.CHINA)
        .format(java.util.Date(timestamp))

/**
 * PredictiveBackHandler 的 enabled 开关：开启即时生效，关闭延迟 600ms。
 * 系统 BackProgressAnimator 在手势提交/取消后仍会用弹簧动画把进度回归零，
 * 期间继续回调；若此时回调已被摘除（enabled 同帧翻 false），navigationevent
 * 会抛 "This input is not added to any dispatcher" 直接崩溃。
 */
@Composable
private fun rememberDeferredBackEnabled(target: Boolean): Boolean {
    var enabled by remember { mutableStateOf(target) }
    LaunchedEffect(target) {
        if (target) {
            enabled = true
        } else {
            delay(600)
            enabled = false
        }
    }
    return enabled
}

@Composable

fun SuixinjiApp() {
    SuixinjiTheme {
        var route by rememberSaveable { mutableStateOf(JournalRoute.Home) }
        var selectedTab by rememberSaveable { mutableStateOf(JournalTab.Notes) }
        val context = LocalContext.current
        var notes by remember { mutableStateOf(listOf<NoteSummary>()) }
        var activeNoteId by rememberSaveable { mutableStateOf("") }
        // 回到非编辑页面时刷新真实笔记列表（编辑器保存后由此同步）
        LaunchedEffect(route) {
            if (route != JournalRoute.Editor) {
                notes = withContext(Dispatchers.IO) { UnifiedDocumentStore.listNotes(context) }
            }
        }
        val openNote: (String) -> Unit = { id -> activeNoteId = id; route = JournalRoute.Editor }
        val newNote: () -> Unit = { activeNoteId = uid(); route = JournalRoute.Editor }
        val toggleBookmark: (String, Boolean) -> Unit = { id, value ->
            UnifiedDocumentStore.setBookmarked(context, id, value)
            notes = notes.map { if (it.id == id) it.copy(bookmarked = value) else it }
        }
        var rawBackProgress by remember { mutableFloatStateOf(0f) }
        var isBacking by remember { mutableStateOf(false) }
        var backingRoute by remember { mutableStateOf(JournalRoute.Home) }
        var swipeEdge by remember { mutableIntStateOf(BackEventCompat.EDGE_LEFT) }
        var touchY by remember { mutableFloatStateOf(0f) }
        val density = LocalDensity.current
        val configuration = LocalConfiguration.current
        val screenHeightPx = with(density) { configuration.screenHeightDp.dp.toPx() }
        // 使用 Animatable 显式控制：手势期间 snapTo 即时跟随，松手后 animateTo 平滑恢复
        val backProgressAnim = remember { Animatable(0f) }
        val backSpringSpec = spring<Float>(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        )
        LaunchedEffect(rawBackProgress, isBacking) {
            if (isBacking) {
                backProgressAnim.snapTo(rawBackProgress)
            } else {
                backProgressAnim.animateTo(rawBackProgress, backSpringSpec)
            }
        }
        val backProgress = backProgressAnim.value
        // backProgress 归零后清除 backingRoute，避免残留
        LaunchedEffect(backProgress) {
            if (backProgress < 0.001f && !isBacking) {
                backingRoute = JournalRoute.Home
            }
        }
        // 崩溃修复：手势提交时 route 立刻变化会让 enabled 同帧翻 false、回调被
        // 从系统派发器摘除，而系统 BackProgressAnimator 仍在回弹进度并继续调用
        // 已摘除的回调，抛 "This input is not added to any dispatcher"。
        // 这里对 enabled 的“关闭”做延迟（开启仍即时），等动画器归零后再摘除。
        val editorBackEnabled = rememberDeferredBackEnabled(route == JournalRoute.Editor)
        val overlayBackEnabled = rememberDeferredBackEnabled(
            route != JournalRoute.Home && route != JournalRoute.Editor
        )
        PredictiveBackHandler(enabled = editorBackEnabled) { progressFlow ->
            progressFlow.collect { /* 笔记编辑期间吞掉系统返回手势，避免误退出和丢失墨迹。 */ }
        }
        PredictiveBackHandler(enabled = overlayBackEnabled) { progressFlow ->
            try {
                isBacking = true
                backingRoute = route
                progressFlow.collect { event ->
                    rawBackProgress = event.progress
                    swipeEdge = event.swipeEdge
                    touchY = event.touchY
                }
                // 宽限窗口内已回到首页时不再重复导航
                if (route != JournalRoute.Home && route != JournalRoute.Editor) {
                    route = JournalRoute.Home
                }
            } catch (e: CancellationException) {
                // Cancelled
            } finally {
                isBacking = false
                rawBackProgress = 0f
            }
        }
        // backProgress 已通过 Animatable 动画化，直接派生 scale 和 dim
        val backgroundScale = 1f - (backProgress * 0.05f)
        // 搜索页打开期间底层首页常驻压暗：预测性返回手势的全过程（以及组件内部
        // 收起路径）背景都保持暗色、随退出动画平滑变亮；手势拖动时再用 sqrt 曲线
        // 加深——小进度就有明显压暗，而不是拖到最深才勉强可见。
        val searchDim by animateFloatAsState(
            targetValue = if (route == JournalRoute.Search) 0.32f else 0f,
            animationSpec = tween(300),
            label = "searchDim"
        )
        val dimAlpha = maxOf(searchDim, 0.6f * kotlin.math.sqrt(backProgress))
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surfaceContainer) // 最外层底色与主页对齐
        ) {
            // 底座常驻主页
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = backgroundScale
                        scaleY = backgroundScale
                    }
            ) {
                JournalHomeScreen(
                    selectedTab = selectedTab,
                    onTabSelected = { selectedTab = it },
                    onSearch = { route = JournalRoute.Search },
                    notes = notes,
                    onNewNote = newNote,
                    onOpenNote = openNote,
                    onToggleBookmark = toggleBookmark
                )
            }
            // 背景压暗层（使用平滑渐变）
            if (dimAlpha > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = dimAlpha))
                )
            }
            // 搜索页覆盖层
            AnimatedVisibility(
                visible = route == JournalRoute.Search,
                enter = fadeIn(animationSpec = tween(260)) + scaleIn(initialScale = 0.985f, animationSpec = tween(360)),
                exit = fadeOut(animationSpec = tween(300))
            ) {
                // 用 backingRoute 追踪：手势期间和松手退出期间都驱动 scale，消除跳跃
                val isScaling = (isBacking && route == JournalRoute.Search) || (!isBacking && backingRoute == JournalRoute.Search)
                // 搜索页缩放与 studio 一致：0.18f
                val scale = if (isScaling && backProgress > 0.001f) 1f - (backProgress * 0.18f) else 1f
                val cornerRadius = if (isScaling && backProgress > 0.001f) (backProgress * 32).dp else 0.dp
                val translationXValue = if (isScaling && backProgress > 0.001f) {
                    val maxShift = with(density) { 48.dp.toPx() }
                    if (swipeEdge == BackEventCompat.EDGE_LEFT) backProgress * maxShift else -backProgress * maxShift
                } else 0f
                val verticalDeltaFraction = if (screenHeightPx > 0f) (touchY - screenHeightPx / 2f) / (screenHeightPx / 2f) else 0f
                val translationYValue = if (isScaling && backProgress > 0.001f) {
                    val maxShiftY = with(density) { 24.dp.toPx() }
                    verticalDeltaFraction * backProgress * maxShiftY
                } else 0f
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = translationXValue
                            translationY = translationYValue
                            transformOrigin = TransformOrigin.Center
                            shape = RoundedCornerShape(cornerRadius)
                            clip = true
                        }
                ) {
                    JournalSearchScreen(
                        notes = notes,
                        onBack = { route = JournalRoute.Home },
                        onOpenNote = openNote,
                        onToggleBookmark = toggleBookmark
                    )
                }
            }
            // 编辑器覆盖层
            AnimatedVisibility(
                visible = route == JournalRoute.Editor,
                enter = fadeIn(animationSpec = tween(260)) + scaleIn(initialScale = 0.985f, animationSpec = tween(360)),
                exit = fadeOut(animationSpec = tween(300))
            ) {
                val isScaling = (isBacking && route == JournalRoute.Editor) || (!isBacking && backingRoute == JournalRoute.Editor)
                val scale = if (isScaling && backProgress > 0.001f) 1f - (backProgress * 0.18f) else 1f
                val cornerRadius = if (isScaling && backProgress > 0.001f) (backProgress * 32).dp else 0.dp
                val translationXValue = if (isScaling && backProgress > 0.001f) {
                    val maxShift = with(density) { 48.dp.toPx() }
                    if (swipeEdge == BackEventCompat.EDGE_LEFT) backProgress * maxShift else -backProgress * maxShift
                } else 0f
                val verticalDeltaFraction = if (screenHeightPx > 0f) (touchY - screenHeightPx / 2f) / (screenHeightPx / 2f) else 0f
                val translationYValue = if (isScaling && backProgress > 0.001f) {
                    val maxShiftY = with(density) { 24.dp.toPx() }
                    verticalDeltaFraction * backProgress * maxShiftY
                } else 0f
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = translationXValue
                            translationY = translationYValue
                            transformOrigin = TransformOrigin.Center
                            shape = RoundedCornerShape(cornerRadius)
                            clip = true
                        }
                ) {
                    UnifiedJournalEditorScreen(
                        noteId = activeNoteId.ifBlank { "current_note" },
                        onClose = { route = JournalRoute.Home }
                    )
                }
            }
            // 新的分栏容器页覆盖层
            AnimatedVisibility(
                visible = route == JournalRoute.NewPage,
                enter = fadeIn(animationSpec = tween(260)) + scaleIn(initialScale = 0.985f, animationSpec = tween(360)),
                exit = fadeOut(animationSpec = tween(300))
            ) {
                val isScaling = (isBacking && route == JournalRoute.NewPage) || (!isBacking && backingRoute == JournalRoute.NewPage)
                val scale = if (isScaling && backProgress > 0.001f) 1f - (backProgress * 0.18f) else 1f
                val cornerRadius = if (isScaling && backProgress > 0.001f) (backProgress * 32).dp else 0.dp
                val translationXValue = if (isScaling && backProgress > 0.001f) {
                    val maxShift = with(density) { 48.dp.toPx() }
                    if (swipeEdge == BackEventCompat.EDGE_LEFT) backProgress * maxShift else -backProgress * maxShift
                } else 0f
                val verticalDeltaFraction = if (screenHeightPx > 0f) (touchY - screenHeightPx / 2f) / (screenHeightPx / 2f) else 0f
                val translationYValue = if (isScaling && backProgress > 0.001f) {
                    val maxShiftY = with(density) { 24.dp.toPx() }
                    verticalDeltaFraction * backProgress * maxShiftY
                } else 0f
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = translationXValue
                            translationY = translationYValue
                            transformOrigin = TransformOrigin.Center
                            shape = RoundedCornerShape(cornerRadius)
                            clip = true
                        }
                ) {
                    NewPageScreen(
                        notes = notes,
                        onBack = { route = JournalRoute.Home },
                        onOpenNote = openNote,
                        onNewNote = newNote,
                        onToggleBookmark = toggleBookmark
                    )
                }
            }
        }
    }
}

@Composable

private fun JournalHomeScreen(
    selectedTab: JournalTab,
    onTabSelected: (JournalTab) -> Unit,
    onSearch: () -> Unit,
    notes: List<NoteSummary>,
    onNewNote: () -> Unit,
    onOpenNote: (String) -> Unit,
    onToggleBookmark: (String, Boolean) -> Unit
) {
    val context = LocalContext.current
    val avatarSeed = remember { loadAvatarSeed(context) }
    val avatar by produceState<android.graphics.Bitmap?>(null, avatarSeed) {
        value = withContext(Dispatchers.IO) { loadDiceBearAvatar(context, avatarSeed) }
    }
    var selectedCategory by rememberSaveable { mutableIntStateOf(0) }
    var showChatHistory by remember { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var chatConfig by remember { mutableStateOf(ModelProviderSettingsStore.load(context).chat) }
    var studioWebSettings by remember { mutableStateOf(StudioWebPreferences.load(context)) }
    fun updateStudioWebSettings(next: StudioWebSettings) {
        studioWebSettings = next
        StudioWebPreferences.save(context, next)
    }
    val reasoningProfile = remember(
        chatConfig.providerId,
        chatConfig.protocol,
        chatConfig.endpoint,
        chatConfig.model,
    ) { ModelReasoningProfiles.resolve(chatConfig) }
    val reasoningPreferenceKey = remember(chatConfig.providerId, chatConfig.endpoint, chatConfig.model) {
        "${chatConfig.providerId}|${chatConfig.endpoint}|${chatConfig.model}"
    }
    // 每个模型拥有独立状态，切换后不会沿用上一个模型不兼容的档位。
    var studioThinking by rememberSaveable(reasoningPreferenceKey) {
        mutableStateOf(reasoningProfile.defaultEnabled)
    }
    var studioEffortId by rememberSaveable(reasoningPreferenceKey) {
        mutableStateOf(reasoningProfile.defaultEffortId)
    }
    val studioReasoning = reasoningProfile.normalize(studioThinking, studioEffortId)
    val studioChatOptions = ChatOptions(
        thinking = studioReasoning.enabled,
        effortId = studioReasoning.effortId,
    )
    if (showSettings) {
        ModelSettingsDialog(
            avatar = avatar,
            onDismiss = {
                chatConfig = ModelProviderSettingsStore.load(context).chat
                showSettings = false
            }
        )
    }
    // Studio 对话记录抽屉（对话功能接入前的占位列表）
    if (showChatHistory) {
        ModalBottomSheet(
            onDismissRequest = { showChatHistory = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("对话记录", style = MaterialTheme.typography.titleLarge)
                Text(
                    "暂无对话记录，去 Studio 开始第一次对话吧。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(24.dp))
            }
        }
    }
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    if (isLandscape) {
        // 横屏：左侧 NavigationRail + 右侧内容，顶部区域与侧边栏同色
        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
        ) {
            NavigationRail(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.statusBarsPadding()
            ) {
                Spacer(Modifier.weight(1f))
                JournalTab.entries.forEach { tab ->
                    NavigationRailItem(
                        selected = selectedTab == tab,
                        onClick = { onTabSelected(tab) },
                        icon = { Icon(tab.icon, contentDescription = null, Modifier.size(25.dp)) },
                        label = { Text(tab.label, fontSize = 14.sp) },
                        colors = NavigationRailItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                            selectedTextColor = MaterialTheme.colorScheme.onSurface,
                            indicatorColor = MaterialTheme.colorScheme.primary,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }
                Spacer(Modifier.weight(1f))
            }
            // 右侧内容区
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
            ) {
                // 顶部区域 — 与侧边栏同色背景
                JournalTopBar(
                    title = when (selectedTab) {
                        JournalTab.Notes -> "Journal"
                        JournalTab.Studio -> "Studio"
                        JournalTab.Insights -> "Insights"
                    },
                    onSearch = onSearch,
                    studioMode = selectedTab == JournalTab.Studio,
                    onChatHistory = { showChatHistory = true },
                    onOpenSettings = { showSettings = true },
                    avatar = avatar,
                    titleContent = if (selectedTab == JournalTab.Studio) {
                        {
                            StudioTitle(
                                modelId = chatConfig.model,
                                profile = reasoningProfile,
                                thinking = studioReasoning.enabled,
                                effortId = studioReasoning.effortId,
                                webSettings = studioWebSettings,
                                onThinkingChange = { studioThinking = it },
                                onEffortChange = { studioEffortId = it },
                                onWebEnabledChange = { enabled ->
                                    updateStudioWebSettings(studioWebSettings.copy(enabled = enabled))
                                },
                                onWebEnginesChange = { engines ->
                                    updateStudioWebSettings(studioWebSettings.copy(engines = engines))
                                }
                            )
                        }
                    } else null,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                )
                // 个人/协作胶囊 — 同色背景，仅笔记标签时显示
                AnimatedVisibility(visible = selectedTab == JournalTab.Notes) {
                    CategoryToggleRow(
                        selectedCategory = selectedCategory,
                        onCategorySelected = { selectedCategory = it }
                    )
                }
                // 内容区域 — 圆角矩形卡片包裹
                Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer
                    ) {
                        AnimatedContent(
                            targetState = selectedTab,
                            modifier = Modifier.fillMaxSize(),
                            transitionSpec = {
                                // M3 Fade Through：顶层导航推荐 — fade + scale，无 slide
                                (fadeIn(tween(220)) + scaleIn(initialScale = 0.92f, animationSpec = tween(280)))
                                    .togetherWith(fadeOut(tween(120)) + scaleOut(targetScale = 1.08f, animationSpec = tween(180)))
                            },
                            label = "journal tab"
                        ) { tab ->
                            when (tab) {
                                JournalTab.Notes -> JournalList(
                                    notes = if (selectedCategory == 1) notes.filter { it.bookmarked } else notes,
                                    onOpenNote = onOpenNote,
                                    onToggleBookmark = onToggleBookmark
                                )
                                JournalTab.Studio -> StudioTabContent(notes, studioChatOptions, studioWebSettings, onOpenNote)
                                JournalTab.Insights -> LearningInsights(notes)
                            }
                        }
                    }
                    // FAB — 横屏抬高
                    androidx.compose.animation.AnimatedVisibility(
                        visible = selectedTab == JournalTab.Notes,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 24.dp, bottom = 32.dp),
                        enter = fadeIn() + scaleIn(initialScale = .72f),
                        exit = fadeOut() + scaleOut(targetScale = .72f)
                    ) {
                        FloatingActionButton(
                            onClick = onNewNote,
                            modifier = Modifier.size(80.dp),
                            shape = RoundedCornerShape(24.dp),
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ) {
                            Icon(Icons.Filled.Edit, contentDescription = "新建笔记", Modifier.size(30.dp))
                        }
                    }
                }
            }
        }
    } else {
        // 竖屏：底部 NavigationBar
        val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            contentWindowInsets = WindowInsets(0),
            topBar = {
                JournalTopBar(
                    title = when (selectedTab) {
                        JournalTab.Notes -> "Journal"
                        JournalTab.Studio -> "Studio"
                        JournalTab.Insights -> "Insights"
                    },
                    onSearch = onSearch,
                    studioMode = selectedTab == JournalTab.Studio,
                    onChatHistory = { showChatHistory = true },
                    onOpenSettings = { showSettings = true },
                    avatar = avatar,
                    titleContent = if (selectedTab == JournalTab.Studio) {
                        {
                            StudioTitle(
                                modelId = chatConfig.model,
                                profile = reasoningProfile,
                                thinking = studioReasoning.enabled,
                                effortId = studioReasoning.effortId,
                                webSettings = studioWebSettings,
                                onThinkingChange = { studioThinking = it },
                                onEffortChange = { studioEffortId = it },
                                onWebEnabledChange = { enabled ->
                                    updateStudioWebSettings(studioWebSettings.copy(enabled = enabled))
                                },
                                onWebEnginesChange = { engines ->
                                    updateStudioWebSettings(studioWebSettings.copy(engines = engines))
                                }
                            )
                        }
                    } else null
                )
            },
            bottomBar = {
                val effectsSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
                val spatialSizeSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntSize>()
                AnimatedVisibility(
                    visible = !imeVisible,
                    enter = fadeIn(effectsSpec) + expandVertically(
                        expandFrom = Alignment.Bottom,
                        animationSpec = spatialSizeSpec
                    ),
                    exit = fadeOut(effectsSpec) + shrinkVertically(
                        shrinkTowards = Alignment.Bottom,
                        animationSpec = spatialSizeSpec
                    )
                ) {
                    JournalBottomBar(
                        selected = selectedTab,
                        onSelected = onTabSelected
                    )
                }
            },
            floatingActionButton = {
                AnimatedVisibility(
                    visible = selectedTab == JournalTab.Notes,
                    enter = fadeIn() + scaleIn(initialScale = .72f),
                    exit = fadeOut() + scaleOut(targetScale = .72f)
                ) {
                    FloatingActionButton(
                        onClick = onNewNote,
                        modifier = Modifier.size(80.dp),
                        shape = RoundedCornerShape(24.dp),
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = "新建笔记", Modifier.size(30.dp))
                    }
                }
            }
        ) { innerPadding ->
            AnimatedContent(
                targetState = selectedTab,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                transitionSpec = {
                    // M3 Fade Through：顶层导航推荐 — fade + scale，无 slide
                    (fadeIn(tween(220)) + scaleIn(initialScale = 0.92f, animationSpec = tween(280)))
                        .togetherWith(fadeOut(tween(120)) + scaleOut(targetScale = 1.08f, animationSpec = tween(180)))
                },
                label = "journal tab"
            ) { tab ->
                when (tab) {
                    JournalTab.Notes -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            CategoryToggleRow(
                                    selectedCategory = selectedCategory,
                                    onCategorySelected = { selectedCategory = it }
                            )
                            JournalList(
                                    notes = if (selectedCategory == 1) notes.filter { it.bookmarked } else notes,
                                    onOpenNote = onOpenNote,
                                    onToggleBookmark = onToggleBookmark
                            )
                        }
                    }
                    JournalTab.Studio -> StudioTabContent(notes, studioChatOptions, studioWebSettings, onOpenNote)
                    JournalTab.Insights -> LearningInsights(notes)
                }
            }
        }
    }
}

@Composable

private fun JournalTopBar(
    title: String,
    onSearch: () -> Unit,
    studioMode: Boolean = false,
    onChatHistory: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    avatar: android.graphics.Bitmap? = null,
    titleContent: (@Composable () -> Unit)? = null,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer
) {
    CenterAlignedTopAppBar(
        title = {
            if (titleContent != null) {
                titleContent()
            } else {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = GoogleSansFlex
                    )
                )
            }
        },
        navigationIcon = {
            if (studioMode) {
                // Studio 页左上角是对话记录入口，替代搜索
                IconButton(onClick = onChatHistory) {
                    Icon(Icons.Filled.History, contentDescription = "对话记录", Modifier.size(26.dp))
                }
            } else {
                IconButton(onClick = onSearch) {
                    Icon(Icons.Filled.Search, contentDescription = "搜索", Modifier.size(28.dp))
                }
            }
        },
        actions = {
            Box(Modifier.padding(end = 12.dp)) {
                JournalAvatar(avatar = avatar, onClick = onOpenSettings)
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = containerColor,
            scrolledContainerColor = containerColor
        )
    )
}

/**
 * Studio 标题：文字 + 书名号式展开键，点击弹出 Studio 控制卡片
 * （深度思考 + 联网搜索），全部 M3 Expressive 组件与动画。
 */
@Composable
private fun StudioTitle(
    modelId: String,
    profile: ModelReasoningProfile,
    thinking: Boolean,
    effortId: String?,
    webSettings: StudioWebSettings,
    onThinkingChange: (Boolean) -> Unit,
    onEffortChange: (String) -> Unit,
    onWebEnabledChange: (Boolean) -> Unit,
    onWebEnginesChange: (Set<StudioSearchEngine>) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var titleAnchorSize by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    val menuWidth = 340.dp
    val centeredMenuOffset = with(density) {
        (titleAnchorSize.width.toDp() - menuWidth) / 2
    }
    val normalized = profile.normalize(thinking, effortId)
    val reasoningActive = normalized.enabled
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "studioChevron"
    )
    Box(
        modifier = Modifier.onSizeChanged { titleAnchorSize = it }
    ) {
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .clickable { expanded = true }
                .padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                "Studio",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.SemiBold, fontFamily = GoogleSansFlex
                )
            )
            // 联网已开启时在标题旁亮一枚小地球，顶栏不再有独立联网控件
            AnimatedVisibility(
                visible = webSettings.enabled,
                enter = fadeIn() + scaleIn(initialScale = .6f),
                exit = fadeOut() + scaleOut(targetScale = .6f)
            ) {
                Icon(
                    Icons.Filled.Public, "联网已开启",
                    Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            Icon(
                Icons.Filled.ExpandMore, "Studio 设置",
                Modifier.size(22.dp).graphicsLayer { rotationZ = chevronRotation },
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.width(menuWidth),
            offset = DpOffset(x = centeredMenuOffset, y = 0.dp),
            shape = MaterialTheme.shapes.extraLarge,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 3.dp
        ) {
            val effectsSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
            val spatialSizeSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntSize>()
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // —— 深度思考 ——
                StudioControlHeader(
                    icon = if (profile.availability == ReasoningAvailability.UNKNOWN) Icons.Filled.Info
                    else Icons.Filled.AutoAwesome,
                    iconShape = MaterialShapes.Cookie9Sided.toShape(),
                    title = when (profile.availability) {
                        ReasoningAvailability.UNKNOWN -> "使用模型默认设置"
                        ReasoningAvailability.UNSUPPORTED -> "无思考设置"
                        else -> "深度思考"
                    },
                    subtitle = when (profile.availability) {
                        ReasoningAvailability.REQUIRED -> "此模型始终先推理再作答"
                        ReasoningAvailability.OPTIONAL -> "按需要启用模型推理"
                        ReasoningAvailability.UNSUPPORTED -> "当前模型不支持可配置的推理能力"
                        ReasoningAvailability.UNKNOWN -> "未发现可靠能力信息，不发送额外推理参数"
                    }
                ) {
                    when (profile.availability) {
                        ReasoningAvailability.OPTIONAL -> Switch(
                            checked = reasoningActive,
                            onCheckedChange = onThinkingChange,
                            thumbContent = if (reasoningActive) {
                                { Icon(Icons.Filled.Check, null, Modifier.size(SwitchDefaults.IconSize)) }
                            } else null
                        )
                        ReasoningAvailability.REQUIRED -> Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ) {
                            Text(
                                "始终开启",
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                        else -> Unit
                    }
                }

                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest
                ) {
                    Text(
                        modelId.ifBlank { "尚未配置聊天模型" },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // 档位数量完全由模型档案决定；连体 ToggleButton 组，四、五档时横向滚动。
                AnimatedVisibility(
                    visible = reasoningActive && profile.hasEffortSelector,
                    enter = fadeIn(effectsSpec) + expandVertically(animationSpec = spatialSizeSpec),
                    exit = fadeOut(effectsSpec) + shrinkVertically(animationSpec = spatialSizeSpec)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val usesTokenBudget = profile.efforts.any { it.budgetTokens != null }
                        Text(
                            if (usesTokenBudget) "思考预算" else "思考强度",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
                        ) {
                            profile.efforts.forEachIndexed { index, option ->
                                ToggleButton(
                                    checked = normalized.effortId == option.id,
                                    onCheckedChange = { onEffortChange(option.id) },
                                    shapes = when (index) {
                                        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                        profile.efforts.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                                    }
                                ) {
                                    Text(
                                        option.budgetTokens?.let { budget ->
                                            if (budget % 1_024 == 0) "${budget / 1_024}K" else budget.toString()
                                        } ?: option.label,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                if (reasoningActive && profile.efforts.size == 1) {
                    Text(
                        "固定强度：${profile.efforts.first().label}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // —— 联网搜索（自顶栏移入）——
                StudioControlHeader(
                    icon = Icons.Filled.Public,
                    iconShape = MaterialShapes.Clover8Leaf.toShape(),
                    title = "联网搜索",
                    subtitle = "查询只从本机发往所选搜索服务"
                ) {
                    Switch(
                        checked = webSettings.enabled,
                        onCheckedChange = onWebEnabledChange,
                        thumbContent = if (webSettings.enabled) {
                            { Icon(Icons.Filled.Check, null, Modifier.size(SwitchDefaults.IconSize)) }
                        } else null
                    )
                }

                AnimatedVisibility(
                    visible = webSettings.enabled,
                    enter = fadeIn(effectsSpec) + expandVertically(animationSpec = spatialSizeSpec),
                    exit = fadeOut(effectsSpec) + shrinkVertically(animationSpec = spatialSizeSpec)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "搜索引擎",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val selected = webSettings.effectiveEngines
                        val engines = StudioSearchEngine.entries
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
                        ) {
                            engines.forEachIndexed { index, engine ->
                                val checked = engine in selected
                                ToggleButton(
                                    checked = checked,
                                    onCheckedChange = {
                                        // 至少保留一个引擎，避免开启联网却没有可用搜索服务
                                        val next = if (checked) selected - engine else selected + engine
                                        if (next.isNotEmpty()) onWebEnginesChange(next)
                                    },
                                    modifier = Modifier.weight(1f),
                                    shapes = when (index) {
                                        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                        engines.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                                ) {
                                    Text(engine.displayName, maxLines = 1)
                                }
                            }
                        }
                        AnimatedVisibility(
                            visible = selected.size > 1,
                            enter = fadeIn(effectsSpec) + expandVertically(animationSpec = spatialSizeSpec),
                            exit = fadeOut(effectsSpec) + shrinkVertically(animationSpec = spatialSizeSpec)
                        ) {
                            Text(
                                "同一查询会发送给 ${selected.size} 个搜索服务",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 卡片区块头：Expressive 形状图标容器 + 标题/副标题 + 尾部控件。
 */
@Composable
private fun StudioControlHeader(
    icon: ImageVector,
    iconShape: Shape,
    title: String,
    subtitle: String,
    trailing: @Composable () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = iconShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        ) {
            Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                Icon(icon, null, Modifier.size(18.dp))
            }
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        trailing()
    }
}

@Composable

private fun JournalAvatar(
    avatar: android.graphics.Bitmap?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    // DiceBear 头像只作为设置入口；更换头像不再绑定到单击手势。
    FilledTonalIconButton(
        onClick = onClick,
        modifier = modifier.size(44.dp),
        shape = CircleShape,
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        )
    ) {
        val bitmap = avatar
        if (bitmap != null) {
            Image(
                bitmap.asImageBitmap(),
                contentDescription = "打开设置",
                modifier = Modifier.fillMaxSize().clip(CircleShape),
                contentScale = ContentScale.Crop
            )
        } else {
            Text(
                "随",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

private const val PROFILE_PREFS = "profile"
private const val AVATAR_SEED_KEY = "avatar_seed"

private fun loadAvatarSeed(context: Context): String {
    val prefs = context.getSharedPreferences(PROFILE_PREFS, Context.MODE_PRIVATE)
    prefs.getString(AVATAR_SEED_KEY, null)?.let { return it }
    return java.util.UUID.randomUUID().toString().take(8).also {
        prefs.edit().putString(AVATAR_SEED_KEY, it).apply()
    }
}

private fun loadDiceBearAvatar(context: Context, seed: String): android.graphics.Bitmap? {
    val cache = java.io.File(context.filesDir, "dicebear-$seed.png")
    if (cache.exists()) {
        BitmapFactory.decodeFile(cache.absolutePath)?.let { return it }
    }
    return runCatching {
        val url = "https://api.dicebear.com/9.x/notionists/png" +
            "?seed=$seed&size=128&backgroundColor=b6e3f4,c0aede,d1d4f9,ffd5dc,ffdfbf"
        val connection = (URL(url).openConnection() as java.net.HttpURLConnection).apply {
            connectTimeout = 6_000; readTimeout = 8_000
        }
        try {
            connection.inputStream.use { input -> cache.outputStream().use { input.copyTo(it) } }
        } finally {
            connection.disconnect()
        }
        BitmapFactory.decodeFile(cache.absolutePath)
    }.getOrNull()
}

@Composable

private fun JournalBottomBar(
    selected: JournalTab,
    onSelected: (JournalTab) -> Unit
) {
    NavigationBar(
        // 竖屏下整体略微上移，与系统手势条保持呼吸距离
        modifier = Modifier.padding(bottom = 10.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 0.dp,
        windowInsets = WindowInsets.navigationBars
    ) {
        JournalTab.entries.forEach { tab ->
            NavigationBarItem(
                selected = selected == tab,
                onClick = { onSelected(tab) },
                icon = { Icon(tab.icon, contentDescription = null, Modifier.size(25.dp)) },
                label = { Text(tab.label, fontSize = 14.sp) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                    selectedTextColor = MaterialTheme.colorScheme.onSurface,
                    indicatorColor = MaterialTheme.colorScheme.primary,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            )
        }
    }
}

@Composable

private fun JournalList(
    notes: List<NoteSummary>,
    onOpenNote: (String) -> Unit,
    onToggleBookmark: (String, Boolean) -> Unit
) {
    if (notes.isEmpty()) {
        Box(
            Modifier.fillMaxSize().padding(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    Icons.AutoMirrored.Filled.MenuBook, null,
                    Modifier.size(56.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .5f)
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    "还没有笔记",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "点击右下角按钮开始书写",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .7f)
                )
            }
        }
        return
    }
    val rest = notes.drop(1)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp)
    ) {
        item {
            JournalSectionLabel("近期")
            Spacer(Modifier.height(8.dp))
            JournalNoteRow(notes.first(), onClick = onOpenNote, onToggleBookmark = onToggleBookmark)
            if (rest.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                JournalSectionLabel("全部笔记")
                Spacer(Modifier.height(8.dp))
            }
        }
        items(rest.size, key = { rest[it].id }) { index ->
            JournalNoteRow(rest[index], onClick = onOpenNote, onToggleBookmark = onToggleBookmark)
            if (index != rest.lastIndex) Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable

private fun JournalSectionLabel(text: String) {
    Text(
        text = text,
        modifier = Modifier.padding(start = 16.dp),
        style = MaterialTheme.typography.titleLarge.copy(
            fontSize = 20.sp,
            fontWeight = FontWeight.Medium
        ),
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable

private fun JournalNoteRow(
    note: NoteSummary,
    onClick: (String) -> Unit,
    onToggleBookmark: (String, Boolean) -> Unit
) {
    Card(
        onClick = { onClick(note.id) },
        modifier = Modifier
            .fillMaxWidth()
            .height(88.dp),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            contentColor = MaterialTheme.colorScheme.onSurface
        )
    ) {
        ListItem(
            modifier = Modifier.fillMaxSize(),
            headlineContent = {
                Text(
                    note.title.ifBlank { "未命名笔记" },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMedium
                )
            },
            supportingContent = if (note.preview.isBlank()) null else ({
                Text(
                    note.preview,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }),
            overlineContent = {
                Text(
                    formatNoteDate(note.updatedAt),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            leadingContent = {
                JournalThumbnail(Modifier.size(width = 100.dp, height = 64.dp))
            },
            trailingContent = {
                FilledTonalIconToggleButton(
                    checked = note.bookmarked,
                    onCheckedChange = { onToggleBookmark(note.id, it) },
                    modifier = Modifier.size(48.dp),
                    colors = IconButtonDefaults.filledTonalIconToggleButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .72f),
                        checkedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        checkedContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .72f)
                    )
                ) {
                    Icon(
                        if (note.bookmarked) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                        contentDescription = if (note.bookmarked) "取消收藏" else "收藏",
                        modifier = Modifier.size(22.dp)
                    )
                }
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent)
        )
    }
}

@Composable

private fun JournalThumbnail(modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.72f)
        )
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(
                Icons.AutoMirrored.Filled.MenuBook,
                contentDescription = null,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

@Composable

private fun LearningInsights(notes: List<NoteSummary>) {
    val context = LocalContext.current
    var period by remember { mutableIntStateOf(0) }
    var weekOffset by remember { mutableIntStateOf(0) }
    var todos by remember { mutableStateOf(TodoStore.load(context)) }
    fun updateTodos(updated: List<TodoItem>) {
        todos = updated
        TodoStore.save(context, updated)
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = period == 0,
                    onClick = { period = 0 },
                    label = { Text("周") },
                    leadingIcon = { Icon(Icons.Filled.ViewWeek, null, Modifier.size(20.dp)) }
                )
                FilterChip(
                    selected = period == 1,
                    onClick = { period = 1 },
                    label = { Text("月") },
                    leadingIcon = { Icon(Icons.Filled.CalendarMonth, null, Modifier.size(20.dp)) }
                )
            }
        }
        item { InsightStatsCard(notes, period, todos) }
        item {
            InsightCalendarCard(
                notes = notes,
                todos = todos,
                weekOffset = weekOffset,
                onPrevWeek = { weekOffset-- },
                onNextWeek = { weekOffset++ }
            )
        }
        item { InsightTodoCard(notes, todos, ::updateTodos) }
    }
}

@Composable

private fun InsightStatsCard(notes: List<NoteSummary>, period: Int, todos: List<TodoItem>) {
    val now = System.currentTimeMillis()
    val windowMillis = if (period == 0) 7L * 24 * 3_600_000 else 30L * 24 * 3_600_000
    val recent = notes.filter { now - it.updatedAt <= windowMillis }
    val activeHour = recent.groupingBy { note ->
        java.util.Calendar.getInstance().apply { timeInMillis = note.updatedAt }
            .get(java.util.Calendar.HOUR_OF_DAY)
    }.eachCount().maxByOrNull { it.value }?.key
    val doneRate = if (todos.isEmpty()) null else todos.count { it.done } * 100 / todos.size
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(104.dp),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            contentColor = MaterialTheme.colorScheme.onSurface
        )
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            InsightMetric(activeHour?.let { "${it}时" } ?: "—", "最活跃时间", Modifier.weight(1f))
            InsightMetric("${recent.size}", if (period == 0) "本周笔记" else "本月笔记", Modifier.weight(1f))
            InsightMetric(doneRate?.let { "$it%" } ?: "—", "待办完成", Modifier.weight(1f))
        }
    }
}

@Composable

private fun InsightMetric(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            value,
            style = MaterialTheme.typography.headlineMedium.copy(
                fontSize = 28.sp,
                fontWeight = FontWeight.Normal
            )
        )
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable

private fun InsightCalendarCard(
    notes: List<NoteSummary>,
    todos: List<TodoItem>,
    weekOffset: Int,
    onPrevWeek: () -> Unit,
    onNextWeek: () -> Unit
) {
    fun dayKey(calendar: java.util.Calendar) =
        calendar.get(java.util.Calendar.YEAR) * 1000 + calendar.get(java.util.Calendar.DAY_OF_YEAR)
    val today = remember { java.util.Calendar.getInstance() }
    val weekStart = remember(weekOffset) {
        java.util.Calendar.getInstance().apply {
            firstDayOfWeek = java.util.Calendar.MONDAY
            add(java.util.Calendar.WEEK_OF_YEAR, weekOffset)
            set(java.util.Calendar.DAY_OF_WEEK, java.util.Calendar.MONDAY)
        }
    }
    val activeDays = remember(notes) {
        notes.map { note ->
            dayKey(java.util.Calendar.getInstance().apply { timeInMillis = note.updatedAt })
        }.toSet()
    }
    val days = remember(weekOffset, activeDays, todos) {
        List(7) { offset ->
            val day = (weekStart.clone() as java.util.Calendar)
                .apply { add(java.util.Calendar.DAY_OF_YEAR, offset) }
            InsightDay(
                label = day.get(java.util.Calendar.DAY_OF_MONTH),
                isToday = dayKey(day) == dayKey(today),
                hasNotes = dayKey(day) in activeDays,
                hasTodos = todos.any { !it.done && it.isDueOn(day) }
            )
        }
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(212.dp),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            contentColor = MaterialTheme.colorScheme.onSurface
        )
    ) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    java.text.SimpleDateFormat("M月 d, yyyy", java.util.Locale.CHINA)
                        .format(today.time),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                RoundIcon(Icons.AutoMirrored.Filled.ArrowBack, "上一周", filled = true, onClick = onPrevWeek)
                Spacer(Modifier.width(8.dp))
                RoundIcon(Icons.AutoMirrored.Filled.ArrowBack, "下一周", filled = true, rotation = 180f, onClick = onNextWeek)
            }
            Text(
                "${weekStart.get(java.util.Calendar.MONTH) + 1}月",
                modifier = Modifier.align(Alignment.CenterHorizontally),
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Normal)
            )
            Spacer(Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                days.forEachIndexed { index, day ->
                    // 今天高亮为 primary；有笔记活动的日期为 secondaryContainer
                    Surface(
                        modifier = Modifier.size(48.dp),
                        shape = CircleShape,
                        color = when {
                            day.isToday -> MaterialTheme.colorScheme.primary
                            day.hasNotes -> MaterialTheme.colorScheme.secondaryContainer
                            else -> Color.Transparent
                        },
                        contentColor = when {
                            day.isToday -> MaterialTheme.colorScheme.onPrimary
                            day.hasNotes -> MaterialTheme.colorScheme.onSecondaryContainer
                            else -> MaterialTheme.colorScheme.onSurface
                        }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("${day.label}", fontWeight = FontWeight.SemiBold)
                                // 有到期待办的日期显示小圆点（待办与日历联动）
                                if (day.hasTodos) {
                                    Box(
                                        Modifier
                                            .padding(top = 1.dp)
                                            .size(5.dp)
                                            .background(
                                                if (day.isToday) MaterialTheme.colorScheme.onPrimary
                                                else MaterialTheme.colorScheme.primary,
                                                CircleShape
                                            )
                                    )
                                }
                            }
                        }
                    }
                    if (index != days.lastIndex) Spacer(Modifier.width(2.dp))
                }
            }
        }
    }
}

private data class InsightDay(
    val label: Int,
    val isToday: Boolean,
    val hasNotes: Boolean,
    val hasTodos: Boolean
)

data class TodoItem(
    val id: String,
    val text: String,
    val done: Boolean,
    val createdAt: Long,
    val hour: Int = -1,                    // -1 表示未指定时间
    val minute: Int = 0,
    val repeat: String = "none",           // none | daily | weekly
    val weekdays: List<Int> = emptyList(), // java.util.Calendar.MONDAY..SUNDAY
    val startDate: Long = createdAt,       // 计划起始日
    val durationDays: Int = 0              // 计划周期（天），0 = 不限
)

/** 判断待办在某一天是否到期（与洞察页日历联动）。 */
private fun TodoItem.isDueOn(day: java.util.Calendar): Boolean {
    fun startOfDay(calendar: java.util.Calendar): Long =
        (calendar.clone() as java.util.Calendar).apply {
            set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
    val start = java.util.Calendar.getInstance().apply { timeInMillis = startDate }
    val diffDays = ((startOfDay(day) - startOfDay(start)) / 86_400_000L).toInt()
    if (diffDays < 0) return false
    if (durationDays > 0 && diffDays >= durationDays) return false
    return when (repeat) {
        "daily" -> true
        "weekly" -> day.get(java.util.Calendar.DAY_OF_WEEK) in weekdays
        else -> diffDays == 0
    }
}

private fun weekdayName(calendarDay: Int): String = when (calendarDay) {
    java.util.Calendar.MONDAY -> "周一"
    java.util.Calendar.TUESDAY -> "周二"
    java.util.Calendar.WEDNESDAY -> "周三"
    java.util.Calendar.THURSDAY -> "周四"
    java.util.Calendar.FRIDAY -> "周五"
    java.util.Calendar.SATURDAY -> "周六"
    java.util.Calendar.SUNDAY -> "周日"
    else -> ""
}

/** 列表项下方的计划摘要，如 “08:00 · 每周一、三 · 2周”。 */
private fun TodoItem.scheduleLabel(): String? {
    val parts = mutableListOf<String>()
    if (hour >= 0) parts += "%02d:%02d".format(hour, minute)
    when (repeat) {
        "daily" -> parts += "每天"
        "weekly" -> if (weekdays.isNotEmpty()) {
            parts += "每" + weekdays.sorted().joinToString("、") { weekdayName(it) }
        }
    }
    if (repeat != "none") {
        parts += when (durationDays) {
            0 -> "不限"
            7 -> "1周"; 14 -> "2周"; 30 -> "1个月"
            else -> "${durationDays}天"
        }
    }
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
}

private object TodoStore {
    private const val PREFS = "insight_todos"
    private const val KEY = "todos_v1"

    fun load(context: Context): List<TodoItem> = runCatching {
        val array = org.json.JSONArray(
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "[]") ?: "[]"
        )
        List(array.length()) { index ->
            val item = array.getJSONObject(index)
            val weekdaysArray = item.optJSONArray("weekdays")
            TodoItem(
                id = item.optString("id"),
                text = item.optString("text"),
                done = item.optBoolean("done"),
                createdAt = item.optLong("created_at"),
                hour = item.optInt("hour", -1),
                minute = item.optInt("minute", 0),
                repeat = item.optString("repeat", "none"),
                weekdays = List(weekdaysArray?.length() ?: 0) { weekdaysArray!!.optInt(it) },
                startDate = item.optLong("start_date", item.optLong("created_at")),
                durationDays = item.optInt("duration_days", 0)
            )
        }
    }.getOrDefault(emptyList())

    fun save(context: Context, todos: List<TodoItem>) {
        val array = org.json.JSONArray()
        todos.forEach { todo ->
            array.put(
                org.json.JSONObject()
                    .put("id", todo.id).put("text", todo.text)
                    .put("done", todo.done).put("created_at", todo.createdAt)
                    .put("hour", todo.hour).put("minute", todo.minute)
                    .put("repeat", todo.repeat)
                    .put("weekdays", org.json.JSONArray(todo.weekdays))
                    .put("start_date", todo.startDate)
                    .put("duration_days", todo.durationDays)
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, array.toString()).apply()
    }
}

@Composable
private fun InsightTodoCard(
    notes: List<NoteSummary>,
    todos: List<TodoItem>,
    onTodosChanged: (List<TodoItem>) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var draft by remember { mutableStateOf("") }
    var busyLabel by remember { mutableStateOf<String?>(null) }
    var showSchedule by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    fun addDraft() {
        val text = draft.trim()
        if (text.isEmpty()) return
        onTodosChanged(todos + TodoItem(java.util.UUID.randomUUID().toString(), text, false, System.currentTimeMillis()))
        draft = ""
    }

    // 抽取结果落地：把 AI 从真实输入中提取的草稿转成待办
    fun applyDrafts(drafts: List<TodoDraft>) {
        if (drafts.isEmpty()) { errorMessage = "没有识别到可添加的待办"; return }
        val now = System.currentTimeMillis()
        val items = drafts.map {
            TodoItem(
                id = java.util.UUID.randomUUID().toString(),
                text = it.text, done = false, createdAt = now,
                hour = it.hour, minute = it.minute
            )
        }
        onTodosChanged(todos + items)
    }
    fun ingest(rawText: String, emptyHint: String) {
        if (rawText.isBlank()) { busyLabel = null; errorMessage = emptyHint; return }
        scope.launch {
            TodoIngest.extractTodos(context, rawText)
                .onSuccess { applyDrafts(it) }
                .onFailure { errorMessage = it.message ?: "AI 抽取失败" }
            busyLabel = null
        }
    }

    // 拍照录入：拍下计划/白板/手写清单 → OCR → AI 抽取
    var todoCameraUri by remember { mutableStateOf<android.net.Uri?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val uri = todoCameraUri
        if (success && uri != null) {
            busyLabel = "识别照片中…"; errorMessage = null
            scope.launch {
                val text = withContext(Dispatchers.IO) { TodoIngest.recognizeText(context, uri) }
                ingest(text, "照片里没有识别到文字")
            }
        }
    }
    // 语音录入：口述计划 → 系统语音转写 → AI 抽取
    val voiceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val spoken = result.data
            ?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
            .orEmpty()
        if (spoken.isNotBlank()) {
            busyLabel = "AI 整理中…"; errorMessage = null
            ingest(spoken, "没有听清，请再试一次")
        }
    }
    fun launchCamera() {
        val file = java.io.File(context.cacheDir, "todo_capture_${System.currentTimeMillis()}.jpg")
        val uri = androidx.core.content.FileProvider.getUriForFile(context, "com.feng.suixinji.fileprovider", file)
        todoCameraUri = uri
        cameraLauncher.launch(uri)
    }
    fun launchVoice() {
        val intent = android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "zh-CN")
            putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "说出你的计划，例如：明天下午三点开会")
        }
        runCatching { voiceLauncher.launch(intent) }
            .onFailure { errorMessage = "此设备不支持语音输入" }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            contentColor = MaterialTheme.colorScheme.onSurface
        )
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            // ── 标题 + 完成度 ──
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("待办清单", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                if (todos.isNotEmpty()) {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
                        Text(
                            "${todos.count { it.done }} / ${todos.size}",
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }
            if (todos.isNotEmpty()) {
                LinearWavyProgressIndicator(
                    progress = { todos.count { it.done } / todos.size.toFloat() },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // ── AI 录入区：拍照 / 语音 从真实输入抽取 ──
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = .5f)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.AutoAwesome, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                        Text("AI 帮你录入", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    }
                    val busy = busyLabel != null
                    androidx.compose.animation.AnimatedContent(targetState = busy, label = "ingestBusy") { isBusy ->
                        if (isBusy) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                LoadingIndicator(Modifier.size(28.dp))
                                Text(busyLabel.orEmpty(), style = MaterialTheme.typography.bodyMedium)
                            }
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = { launchCamera() },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = androidx.compose.material3.ButtonDefaults.ButtonWithIconContentPadding
                                ) {
                                    Icon(Icons.Filled.CameraAlt, null, Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("拍照识别")
                                }
                                FilledTonalButton(
                                    onClick = { launchVoice() },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = androidx.compose.material3.ButtonDefaults.ButtonWithIconContentPadding
                                ) {
                                    Icon(Icons.Filled.Mic, null, Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("语音描述")
                                }
                            }
                        }
                    }
                    Text(
                        "拍下便签/白板/手写计划，或口述你的安排，AI 会提取其中真实的待办。",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            androidx.compose.animation.AnimatedVisibility(visible = errorMessage != null) {
                Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.errorContainer) {
                    Text(
                        errorMessage.orEmpty(),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }

            // ── 待办条目 ──
            if (todos.isEmpty()) {
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.Outlined.CheckCircle, null, Modifier.size(40.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .45f)
                    )
                    Text(
                        "还没有待办",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    todos.forEach { todo ->
                        key(todo.id) {
                            TodoRow(
                                todo = todo,
                                onToggle = { checked ->
                                    onTodosChanged(todos.map { if (it.id == todo.id) it.copy(done = checked) else it })
                                },
                                onDelete = { onTodosChanged(todos.filterNot { it.id == todo.id }) }
                            )
                        }
                    }
                }
            }

            // ── 手动添加 ──
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    placeholder = { Text("手动添加一条…") },
                    shape = MaterialTheme.shapes.large,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { addDraft() })
                )
                FilledTonalIconButton(onClick = { showSchedule = true }, enabled = draft.isNotBlank()) {
                    Icon(Icons.Filled.AccessTimeFilled, "安排时间")
                }
                FilledIconButton(onClick = ::addDraft, enabled = draft.isNotBlank()) {
                    Icon(Icons.Filled.Add, "添加")
                }
            }
        }
    }
    if (showSchedule) {
        TodoScheduleDialog(
            onDismiss = { showSchedule = false },
            onConfirm = { hour, minute, repeat, weekdays, durationDays ->
                showSchedule = false
                val text = draft.trim()
                if (text.isNotEmpty()) {
                    val now = System.currentTimeMillis()
                    onTodosChanged(
                        todos + TodoItem(
                            id = java.util.UUID.randomUUID().toString(),
                            text = text, done = false, createdAt = now,
                            hour = hour, minute = minute, repeat = repeat,
                            weekdays = weekdays, startDate = now, durationDays = durationDays
                        )
                    )
                    draft = ""
                }
            }
        )
    }
}

@Composable
private fun TodoRow(todo: TodoItem, onToggle: (Boolean) -> Unit, onDelete: () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = if (todo.done) MaterialTheme.colorScheme.surfaceContainerHigh
        else MaterialTheme.colorScheme.surfaceContainer
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 6.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(checked = todo.done, onCheckedChange = onToggle)
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text(
                    todo.text,
                    style = MaterialTheme.typography.bodyLarge,
                    textDecoration = if (todo.done) TextDecoration.LineThrough else TextDecoration.None,
                    color = if (todo.done) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.onSurface
                )
                todo.scheduleLabel()?.let { label ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(
                            Icons.Filled.AccessTimeFilled, null, Modifier.size(13.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Close, "删除", Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** M3 Expressive 风格的待办计划对话框：TimePicker 指定时间 + 重复/周几/计划周期。 */
@Composable
private fun TodoScheduleDialog(
    onDismiss: () -> Unit,
    onConfirm: (hour: Int, minute: Int, repeat: String, weekdays: List<Int>, durationDays: Int) -> Unit
) {
    val timeState = rememberTimePickerState(initialHour = 9, initialMinute = 0, is24Hour = true)
    var useTime by remember { mutableStateOf(true) }
    var repeatIndex by remember { mutableIntStateOf(0) } // 0 不重复 / 1 每天 / 2 每周
    var weekdays by remember { mutableStateOf(setOf<Int>()) }
    var duration by remember { mutableIntStateOf(7) }
    BasicAlertDialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp
        ) {
            Column(
                Modifier
                    .padding(24.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("安排待办", style = MaterialTheme.typography.titleLarge)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("指定时间", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Switch(useTime, { useTime = it })
                }
                if (useTime) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        TimePicker(state = timeState)
                    }
                }
                Text("重复", style = MaterialTheme.typography.labelLarge)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    listOf("不重复", "每天", "每周").forEachIndexed { index, label ->
                        SegmentedButton(
                            selected = repeatIndex == index,
                            onClick = { repeatIndex = index },
                            shape = SegmentedButtonDefaults.itemShape(index, 3),
                            label = { Text(label) }
                        )
                    }
                }
                if (repeatIndex == 2) {
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            java.util.Calendar.MONDAY to "一",
                            java.util.Calendar.TUESDAY to "二",
                            java.util.Calendar.WEDNESDAY to "三",
                            java.util.Calendar.THURSDAY to "四",
                            java.util.Calendar.FRIDAY to "五",
                            java.util.Calendar.SATURDAY to "六",
                            java.util.Calendar.SUNDAY to "日"
                        ).forEach { (day, label) ->
                            FilterChip(
                                selected = day in weekdays,
                                onClick = {
                                    weekdays = if (day in weekdays) weekdays - day else weekdays + day
                                },
                                label = { Text(label) }
                            )
                        }
                    }
                }
                if (repeatIndex > 0) {
                    Text("计划周期", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(7 to "1周", 14 to "2周", 30 to "1个月", 0 to "不限").forEach { (days, label) ->
                            FilterChip(
                                selected = duration == days,
                                onClick = { duration = days },
                                label = { Text(label) }
                            )
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("取消") }
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = {
                        val today = java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_WEEK)
                        onConfirm(
                            if (useTime) timeState.hour else -1,
                            if (useTime) timeState.minute else 0,
                            when (repeatIndex) { 1 -> "daily"; 2 -> "weekly"; else -> "none" },
                            if (repeatIndex == 2) weekdays.ifEmpty { setOf(today) }.toList() else emptyList(),
                            if (repeatIndex == 0) 0 else duration
                        )
                    }) { Text("添加") }
                }
            }
        }
    }
}

@Composable

private fun RoundIcon(
    icon: ImageVector,
    description: String,
    filled: Boolean = false,
    rotation: Float = 0f,
    onClick: () -> Unit = {}
) {
    FilledTonalIconButton(
        onClick = onClick,
        modifier = Modifier.size(44.dp),
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = if (filled) MaterialTheme.colorScheme.secondaryContainer
            else MaterialTheme.colorScheme.surfaceContainerHigh
        )
    ) {
        Icon(icon, description, Modifier.size(22.dp).graphicsLayer { rotationZ = rotation })
    }
}

@Composable

private fun NewPageScreen(
    notes: List<NoteSummary>,
    onBack: () -> Unit,
    onOpenNote: (String) -> Unit,
    onNewNote: () -> Unit,
    onToggleBookmark: (String, Boolean) -> Unit
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            CenterAlignedTopAppBar(
                navigationIcon = {
                    Box(Modifier.padding(start = 12.dp)) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                        }
                    }
                },
                title = {
                    SingleChoiceSegmentedButtonRow {
                        listOf("笔记", "文库", "studio").forEachIndexed { index, label ->
                            SegmentedButton(
                                selected = selectedTab == index,
                                onClick = { selectedTab = index },
                                shape = SegmentedButtonDefaults.itemShape(index, 3),
                                label = { Text(label, fontWeight = FontWeight.SemiBold) }
                            )
                        }
                    }
                },
                actions = {
                    Spacer(Modifier.width(48.dp))
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                )
            )
        },
        floatingActionButton = {
            // M3 Expressive 变形动画：纯 fade 交叉淡入，避免 scale 导致圆角变尖锐和阴影渲染异常
            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = {
                    fadeIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow))
                        .togetherWith(fadeOut(spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)))
                },
                modifier = Modifier.padding(bottom = if (isLandscape) 24.dp else 28.dp),
                label = "fabMorph"
            ) { tab ->
                when (tab) {
                    0 -> FloatingActionButton(
                        onClick = onNewNote,
                        modifier = Modifier.size(80.dp),
                        shape = RoundedCornerShape(24.dp),
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = "新建笔记", Modifier.size(30.dp))
                    }
                    1 -> FloatingActionButton(
                        onClick = onNewNote,
                        modifier = Modifier.height(56.dp),
                        shape = RoundedCornerShape(16.dp),
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 20.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.AddCircleOutline, contentDescription = null, Modifier.size(24.dp))
                            Spacer(Modifier.width(10.dp))
                            Text("New chat", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold, fontSize = 16.sp))
                        }
                    }
                    else -> Spacer(Modifier.size(0.dp))
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (selectedTab) {
                0 -> JournalList(notes = notes, onOpenNote = onOpenNote, onToggleBookmark = onToggleBookmark)
                1 -> MaterialsTabContent(isLandscape = isLandscape, onOpenNote = onNewNote)
                2 -> StudioTabContent(notes, ChatOptions(), onOpenNote = onOpenNote)
            }
        }
    }
}

@Composable

private fun MaterialsTabContent(isLandscape: Boolean, onOpenNote: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 简介 (formerly Memory)
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.extraLarge,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    )
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(
                            "简介",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Akira 正在学习算法基础和竞赛编程，重点是 Python 中的 ACM 模式解题（手动处理输入/输出）。目前的学习旅程似乎处于早期阶段，正在攻克经典的算法问题。中文是 Akira 技术学习和讲解的首选语言。",
                            style = MaterialTheme.typography.bodyLarge,
                            lineHeight = 24.sp
                        )
                    }
                }
            }
            // Project knowledge & Custom instructions (Adaptive Row/Column)
            item {
                if (isLandscape) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            ProjectKnowledgeCard()
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            CustomInstructionsCard()
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        ProjectKnowledgeCard()
                        CustomInstructionsCard()
                    }
                }
            }
            // Recent chats Header
            item {
                Text(
                    "Recent chats",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                )
            }
            // Recent chats items
            item {
                RecentChatItem("两数之和的数组下标", "2026年4月13日", onClick = onOpenNote)
            }
            item {
                RecentChatItem("最长公共子序列的动态规划解法", "2026年4月11日", onClick = onOpenNote)
            }
        }
    }
}

@Composable

private fun ProjectKnowledgeCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            contentColor = MaterialTheme.colorScheme.onSurface
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp)
        ) {
            Text(
                "Project knowledge",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(14.dp))
            // Mock file items
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Filled.MenuBook, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("LeetCode_Solutions.pdf", style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Filled.MenuBook, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("ACM_Python_Template.md", style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(18.dp))
            Text(
                "+ Add knowledge",
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clickable { }
                    .padding(vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun CustomInstructionsCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            contentColor = MaterialTheme.colorScheme.onSurface
        )
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                "Custom instructions",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "我要准备笔试算法题，但是我已经很久没学过。如果我给你一道算法题，请你从0教会我acm模式的python代码怎么写，先拆解题目要干嘛，然后解析代码和知识点，1. 每个单词/字母是...",
                style = MaterialTheme.typography.bodyLarge,
                lineHeight = 24.sp,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable

private fun RecentChatItem(title: String, date: String, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            contentColor = MaterialTheme.colorScheme.onSurface
        )
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Text(date, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable

private fun StudioTabContent(
    notes: List<NoteSummary>,
    chatOptions: ChatOptions = ChatOptions(),
    webSettings: StudioWebSettings = StudioWebSettings(),
    onOpenNote: (String) -> Unit = {},
) {
    // NotebookLM 式布局：顶部沿用 Journal 页的胶囊分段（对话 / 文库）
    var section by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        CategoryToggleRow(
            selectedCategory = section,
            labels = listOf("对话", "文库"),
            shiftDividerTowardUnselected = true,
            onCategorySelected = { section = it }
        )
        Crossfade(
            targetState = section,
            animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>(),
            label = "studioSection"
        ) { current ->
            when (current) {
                0 -> StudioChatSection(chatOptions, webSettings, onOpenNote)
                else -> StudioSourcesSection(notes)
            }
        }
    }
}

private enum class StudioMessageRole { User, Assistant }

@Immutable
private data class StudioChatMessage(
    val id: String = uid(),
    val role: StudioMessageRole,
    val markdown: String,
    val streaming: Boolean = false,
    val failed: Boolean = false,
    val renderSnapshot: MarkdownSnapshot? = null,
    /** 深度思考的推理内容（流式累加），空串表示无思考。 */
    val reasoning: String = "",
    /** 联网检索的行动轨迹：思考、搜索、读取按实际发生顺序交错。 */
    val trail: List<StudioTrailStep> = emptyList(),
    val sources: List<StudioSourceUi> = emptyList(),
    /** 白板 agent 画出的场景元素（模型自主调用白板工具时生成，为空则无图）。 */
    val board: List<CanvasElement> = emptyList(),
)

private fun buildStudioSystemPrompt(): String =
    "你是随心记 Studio 助手。请使用清晰、自然的中文回答，并使用标准 Markdown " +
        "组织标题、列表、引用、代码或表格。直接回答用户的问题，不要假设已读取用户的既有笔记，也不要在回答中提及模型厂商。\n\n" +
        "你的工具箱（function calling 工具，可在思考阶段自主调用）：\n" +
        "1. search_image(query) — 搜索网络图片，返回图片直链 URL 列表。用于配图。\n" +
        "2. add_rectangle / add_ellipse / add_diamond — 在白板上画矩形/椭圆/菱形节点。\n" +
        "3. add_cuboid / add_sphere / add_cylinder / add_cone — 画长方体/球体/圆柱体/圆锥体等三维图形。\n" +
        "4. add_text — 在白板上写文字标签；其中的 LaTeX 会自动分流成公式元素。\n" +
        "5. add_sticky_note / add_sticker — 贴便签或应用内置真实贴纸。\n" +
        "6. add_arrow / connect — 按坐标或节点句柄连线，支持 solid/dashed/dotted/wavy。\n" +
        "7. add_ink / add_highlighter — 手绘自由笔迹或半透明荧光笔标记。\n" +
        "8. add_formula — 在白板上原生渲染 LaTeX 公式/化学方程式/有机结构式。\n" +
        "9. draw_flowchart — 传节点数组+连线数组，一次自动布局画出整张流程/结构图（首选）。\n" +
        "10. clear_board — 清空白板。\n" +
        "你不必每次都用工具——纯文本能讲清楚就不配图也不画图；只在确实有帮助时才调用。\n\n" +
        "正文公式规范：数学/物理/化学公式一律用 \$...\$（行内）或 \$\$...\$\$（独立成行）包裹的 LaTeX，" +
        "正文区会原生渲染：支持 \\frac、上下标、\\sqrt、\\sum/\\int、矩阵环境；化学式用 \\ce{...}" +
        "（自动下标、<=> 可逆箭头、->[条件] 反应条件）；有机键线式结构用 \\chemfig{...}" +
        "（键 - = ~、方向 [:角度]、支链 (...)、苯环 *6(=-=-=)、苯酚 *6(=-=(-OH)-=)）。" +
        "严禁把公式放进反引号代码或代码块——那样只会显示源码不会渲染。\n" +
        "公式不是开白板的理由：单纯展示公式、方程式、结构式（哪怕很多条）时，直接写在正文里渲染即可，" +
        "不要调用白板工具。只有需要流程图/结构关系图等空间布局的图示时才动用白板。\n\n" +
        "正文流程图规范：需要在回答正文中给出可复用流程图源码时，使用 ```mermaid 围栏，" +
        "首行写 flowchart TD/TB/LR/RL/BT；支持矩形、圆角、圆形、菱形节点，以及 -->、---、-.->、==> 连线和 |条件| 标签。" +
        "节点使用简短纯文字；公式放在图前或图后的 Markdown 公式中。不要在 Mermaid 中输出 click、HTML、脚本或外部链接。" +
        "普通图解仍优先使用上面的原生白板工具。\n\n" +
        "工作流程（agent loop 范式，务必严格遵守）：\n" +
        "第 0 阶段·规划：先在思考里判断本题是否需要配图、是否需要画图、需要搜几个什么关键词。" +
        "不要跳过规划直接写正文，也不要在没想清楚时就调用工具。\n" +
        "第 1 阶段·搜图（如需要）：每轮思考后调用一次 search_image，等结果返回再决定下一步。" +
        "不要在同一轮里同时调用多个 search_image，也不要在调用 search_image 的同一轮里写最终正文。\n" +
        "第 2 阶段·画图（如需要）：画节点+连线的图优先一次 draw_flowchart 成图，再按需补充标注；" +
        "只有自由构图（示意图、坐标系、3D 空间结构）才逐个调用基础工具。\n" +
        "第 3 阶段·写正文：所有工具调用完成后，起一轮专门写最终正文，不再调用任何工具。\n\n" +
        "图片配图规则：\n" +
        "拿到 search_image 返回的 URL 后，在最终回答的对应位置用 " +
        "`![简短描述](image_resolved:url1|url2)` 插入图片。\n" +
        "- 短回答（1-3 段）通常搜 1-2 次即可，长回答最多搜 6 次。不需要配图时一次都不调用。\n" +
        "- 关键词要简短（1-4 个字），指向不同事物，不要相似或重复。\n" +
        "- 如果搜索未找到图片，换一个关键词或直接不要配图，不要执着。\n" +
        "示例（注意是分多轮调用，不是同一轮批量调用）：\n" +
        "第 1 轮：思考后调用 search_image(query=东京) → 拿到 URL。\n" +
        "第 2 轮：继续思考，调用 search_image(query=大阪) → 拿到 URL。\n" +
        "第 3 轮：不再调用工具，直接写最终正文：\n" +
        "大阪是日本重要的商业港口。![大阪街景](image_resolved:https://...|https://...)\n" +
        "东京是日本的首都。![东京街景](image_resolved:https://...|https://...)\n\n" +
        buildWhiteboardToolGuide()

/** 白板绘图工具用法说明，Studio 与笔记编辑器共用。 */
internal fun buildWhiteboardToolGuide(): String =
    "白板绘图规则：\n" +
        "当问题适合用图示解释时（流程、结构、时序、关系、算法步骤、概念对比等），你可以调用白板工具在画布上画图，" +
        "配合文字回答让概念更直观。工具：add_rectangle / add_ellipse / add_diamond（平面节点）、" +
        "add_cuboid / add_sphere / add_cylinder / add_cone（三维图形）、add_text（文字/公式混排标签）、" +
        "add_sticky_note（便签要点）、add_sticker（内置真实贴纸）、add_arrow（按坐标连线）、connect（按节点句柄连线）、" +
        "add_ink（自由手绘）、add_highlighter（半透明荧光标记）、add_formula（LaTeX 公式/结构式）、" +
        "draw_flowchart（整图预设）、clear_board（清空重画）。\n" +
        "- 首选预设：凡是\"若干节点 + 文字 + 箭头\"的图（流程图、结构图、关系图、算法步骤、概念对比），" +
        "必须用一次 draw_flowchart 完成：传 nodes=[{id,text,shape,color}...] 和 edges=[{from,to,label}...]，" +
        "它会自动计算节点尺寸、分层布局、居中对齐、防止重叠并连好线——不要再逐个 add_rectangle 摆坐标然后 connect，" +
        "那样既慢又容易重叠。画完后如需补充，仍可用返回的节点句柄 connect 或在旁边加 add_text/add_formula。\n" +
        "- 工具多样性：不要只用矩形！根据语义选合适形状——" +
        "起止/状态用 add_ellipse（圆/椭圆），判断/分支用 add_diamond（菱形），" +
        "普通步骤/概念用 add_rectangle（矩形），要点/提示/注释用 add_sticky_note（便签，自带底色更醒目），" +
        "标注/说明用 add_text（无边框文字），强调/圈划/手绘曲线用 add_ink，重点句或区域用 add_highlighter。" +
        "需要轻量视觉提示时可用 add_sticker，但不要为了装饰堆满贴纸。一张图通常应混用 2-3 种形状。\n" +
        "- 3D 图形只在空间维度本身有解释价值时优先使用：空间几何、三维坐标、体积/表面积、机械部件或分子空间结构。" +
        "盒体/三维坐标框架用 add_cuboid，球体/原子/行星用 add_sphere，管道/轴/圆柱容器用 add_cylinder，" +
        "圆锥、视锥或漏斗结构用 add_cone。普通流程图、抽象关系图和二维算法步骤仍使用平面节点，不要为了装饰强行 3D。\n" +
        "- 图示里需要内嵌公式/结构式时用 add_formula（原生 LaTeX 排版），不要用 add_text 写公式源码：" +
        "数学如 latex=\"\\\\frac{-b\\\\pm\\\\sqrt{b^2-4ac}}{2a}\"；化学方程式如 latex=\"\\\\ce{2H2 + O2 ->[点燃] 2H2O}\"；" +
        "有机键线式如苯环 latex=\"\\\\chemfig{*6(=-=-=)}\"、乙醇 latex=\"\\\\chemfig{CH_3-CH_2-OH}\"、" +
        "苯酚 latex=\"\\\\chemfig{*6(=-=(-OH)-=)}\"（键 - = ~、方向 [:角度]、支链括号）。" +
        "但如果回答的主体只是公式本身而非图示，直接在正文用 \$...\$ 写，不要为公式启用白板。\n" +
        "- 坐标系：画布默认 1000（宽）× 1400（高），左上角为原点，y 向下。节点之间留足间距（水平≥60、垂直≥40），不要重叠。\n" +
        "- 每个平面或 3D 形状工具都会返回一个句柄（如 rect_1、cuboid_1），之后用 connect(from=rect_1, to=rect_2) 连接节点，" +
        "箭头会自动吸附到两节点边缘——你不需要手算边缘交点。这是连接两个节点的首选方式，不要用 add_arrow 硬连。\n" +
        "- 多条箭头要共用同一个起点时，给它们相同的 (x1,y1) 即可；要从同一个节点出发多条连线，请用 connect 配合不同 to 句柄。\n" +
        "- 线型：solid 表示确定主路径，dashed 表示假设/可选关系，dotted 表示辅助关联，wavy 表示波动、传播或非线性过程。" +
        "形状边框、add_arrow 和 connect 都可传 line_style；不要只为装饰使用波浪线。\n" +
        "- 便签可传 style：classic、folder、pin、paperclip、torn、speech、bookmark、notebook。" +
        "贴纸 add_sticker 可直接传素材中文名或目录 id，例如“篮球”“富士山”“思考猫头鹰”。\n" +
        "- 节点内文字用参数 text 传入，会自动换行并自动放大节点以容纳文字；w/h 给期望最小尺寸即可。" +
        "文字颜色会自动取形状填充色或描边色的超深色，保证可读——你不需要单独指定节点内文字颜色。\n" +
        "- 颜色：几乎所有工具都能传颜色（stroke_color/fill_color/color，接受 #RRGGBB 或“蓝/红/绿/橙/紫”等色名）。" +
        "强烈建议每张图都用 2-3 种颜色区分层次：不同类别用不同色，关键节点/路径用醒目色（红/橙）。不要全部用同一种颜色。\n" +
        "- 倾斜：节点和文字可传 angle（顺时针度数）做斜向排版，默认 0。\n" +
        "- add_ink 传一串点 points=[[x,y],…] 画自由笔迹，可设 color 与 width；曲线就多给几个点让它平滑。\n" +
        "- 先画节点再连线；每一步工具调用都会即时、可见地画到画布上，所以按你希望别人看到的顺序逐步作图。\n" +
        "- 每次工具调用后会回传[画布现状]：整体占用范围、各节点坐标尺寸、以及新元素是否与已有节点重叠。" +
        "据此判断“图画了多大、组件之间距离多远、有没有撞在一起”，及时调整后续坐标。\n" +
        "- 严禁在画完图后、写正文阶段调用 clear_board！clear_board 只用于你一开始就画错了、需要推倒重来的情况。" +
        "画完图之后直接写正文即可，不要清空画布。\n" +
        "- 画图和搜图是两件事：需要真实照片配图才用 search_image；需要结构示意图/流程图就用白板工具。" +
        "不要在画图时顺手搜图，也不要在搜图时画白板。\n" +
        "- 画完图后必须在最终正文里写一段文字解释这张图：图示表达了什么、各部分含义、读者应该怎么看。" +
        "不要只画图不写解释——纯图无说明对用户没有帮助。文字解释支持完整 Markdown 语法（标题、列表、公式等），" +
        "会渲染在画布下方的正文区。只在图示确实有帮助时才画；纯文本能讲清楚就不必画，也不要为很简单的内容硬凑图。\n" +
        "示例（三步流程，混用形状+颜色）：add_ellipse(x=120,y=200,w=200,h=90,text=\"开始\",stroke_color=\"蓝\") → ellip_1；" +
        "add_diamond(x=120,y=380,w=200,h=90,text=\"是否成功?\",stroke_color=\"橙\",fill_color=\"黄\") → dia_1；" +
        "add_rectangle(x=380,y=380,w=200,h=90,text=\"重试\",stroke_color=\"红\") → rect_1；" +
        "connect(from=ellip_1,to=dia_1,color=\"蓝\")；connect(from=dia_1,to=rect_1,color=\"红\")。\n" +
        "示例（空间几何，使用 3D 而非平面矩形）：add_cuboid(x=120,y=180,w=360,h=260,text=\"长方体 a×b×c\",stroke_color=\"蓝\") → cuboid_1；" +
        "add_formula(x=180,y=500,latex=\"V=abc,\\\\quad S=2(ab+bc+ca)\",color=\"蓝\")。"

private fun StudioSearchEngine.toWebSearchEngine(): SearchEngine = when (this) {
    StudioSearchEngine.BING -> SearchEngine.BING
    StudioSearchEngine.SOGOU -> SearchEngine.SOGOU
    StudioSearchEngine.GOOGLE -> SearchEngine.GOOGLE
    StudioSearchEngine.BAIDU -> SearchEngine.BAIDU
}

private fun WebAgentPhase.toTrailKind(): StudioTrailKind = when (this) {
    WebAgentPhase.PLANNING -> StudioTrailKind.PLAN
    WebAgentPhase.SEARCHING -> StudioTrailKind.SEARCH
    WebAgentPhase.READING -> StudioTrailKind.READ
    WebAgentPhase.SYNTHESIZING -> StudioTrailKind.ANSWER
}

/** 按引擎事件推进轨迹。步骤可并行进行，完成事件按 id 找到自己的步骤原地收尾。 */
private fun List<StudioTrailStep>.advance(event: WebAgentEvent): List<StudioTrailStep> = when (event) {
    is WebAgentEvent.StepStarted ->
        this + StudioTrailStep(
            id = "step-${event.id}",
            kind = event.phase.toTrailKind(),
            text = event.detail,
        )

    is WebAgentEvent.StepCompleted -> map { step ->
        if (step.id == "step-${event.id}") step.copy(text = "${step.text} · ${event.summary}", done = true)
        else step
    }
}

/** 思考增量拼进轨迹：紧随上一条未完成思考，否则开新思考步骤。 */
private fun List<StudioTrailStep>.appendThinking(chunk: String): List<StudioTrailStep> {
    val last = lastOrNull()
    return if (last != null && last.kind == StudioTrailKind.THINKING && !last.done) {
        dropLast(1) + last.copy(text = last.text + chunk)
    } else {
        this + StudioTrailStep(id = uid(), kind = StudioTrailKind.THINKING, text = chunk)
    }
}

/**
 * 一次白板绘制作为一步行动轨迹。文本由 [WhiteboardAgent] 上报的 ToolResult 摘要转换而来，
 * 突出"画了什么"——工具名+句柄+位置尺寸，让用户看到每一步画了哪个元素。
 */
private fun List<StudioTrailStep>.appendDraw(toolName: String, toolResult: String): List<StudioTrailStep> {
    val label = when (toolName) {
        "add_rectangle" -> "画矩形"
        "add_ellipse" -> "画椭圆"
        "add_diamond" -> "画菱形"
        "add_cuboid" -> "画长方体"
        "add_sphere" -> "画球体"
        "add_cylinder" -> "画圆柱体"
        "add_cone" -> "画圆锥体"
        "add_text" -> "写文字"
        "add_sticky_note" -> "贴便签"
        "add_arrow" -> "画箭头"
        "connect" -> "连线"
        "add_ink" -> "手绘笔迹"
        "add_highlighter" -> "添加荧光标记"
        "add_sticker" -> "添加贴纸"
        "add_formula" -> "排版公式"
        "clear_board" -> "清空画布"
        else -> toolName
    }
    // toolResult 形如 "已添加rectangle 句柄=rect_1 位置=(120,200) 尺寸=(200×90)\n[画布现状] ..."
    // 取首行核心信息作为轨迹文案，画布现状太长不放进轨迹。
    val firstLine = toolResult.substringBefore("\n").takeIf { it.isNotBlank() } ?: label
    val text = if (firstLine.startsWith("已添加") || firstLine.startsWith("已") || firstLine.startsWith("已清空")) {
        "$label · ${firstLine.substringAfter(" ").take(60)}"
    } else {
        "$label · ${firstLine.take(60)}"
    }
    return this + StudioTrailStep(
        id = uid(),
        kind = StudioTrailKind.DRAW,
        text = text,
        done = true,
    )
}

@Composable
private fun StudioChatSection(
    chatOptions: ChatOptions = ChatOptions(),
    webSettings: StudioWebSettings = StudioWebSettings(),
    onOpenNote: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentOptions by rememberUpdatedState(chatOptions)
    val currentWebSettings by rememberUpdatedState(webSettings)
    val listState = rememberLazyListState()
    val messages = rememberSaveable(
        saver = Saver<androidx.compose.runtime.snapshots.SnapshotStateList<StudioChatMessage>, String>(
            save = { list ->
                val array = JSONArray()
                list.forEach { msg ->
                    val obj = JSONObject()
                    obj.put("id", msg.id)
                    obj.put("role", msg.role.name)
                    obj.put("markdown", msg.markdown)
                    obj.put("streaming", msg.streaming)
                    obj.put("failed", msg.failed)
                    obj.put("reasoning", msg.reasoning)
                    array.put(obj)
                }
                array.toString()
            },
            restore = { json ->
                val list = androidx.compose.runtime.mutableStateListOf<StudioChatMessage>()
                runCatching {
                    val array = JSONArray(json)
                    for (i in 0 until array.length()) {
                        val obj = array.getJSONObject(i)
                        val id = obj.getString("id")
                        val role = StudioMessageRole.valueOf(obj.getString("role"))
                        val markdown = obj.getString("markdown")
                        val streaming = obj.optBoolean("streaming", false)
                        val failed = obj.optBoolean("failed", false)
                        val reasoning = obj.optString("reasoning", "")
                        val snapshot = if (markdown.isNotEmpty()) {
                            com.feng.suixinji.ui.editor.IncrementalMarkdownEngine().update(markdown, streaming)
                        } else null
                        list.add(
                            StudioChatMessage(
                                id = id,
                                role = role,
                                markdown = markdown,
                                streaming = streaming,
                                failed = failed,
                                renderSnapshot = snapshot,
                                reasoning = reasoning
                            )
                        )
                    }
                }
                list
            }
        )
    ) { mutableStateListOf() }
    val webSearchController = rememberStudioWebSearchController()
    val localWebFetcher = remember { LocalWebFetcher() }
    val uriHandler = LocalUriHandler.current
    val wideSourceSheet = LocalConfiguration.current.screenWidthDp >= 840
    var selectedSource by remember { mutableStateOf<StudioSourceUi?>(null) }
    var draft by rememberSaveable { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }

    fun updateAssistant(id: String, transform: (StudioChatMessage) -> StudioChatMessage) {
        val index = messages.indexOfFirst { it.id == id }
        if (index >= 0) messages[index] = transform(messages[index])
    }

    // 把 Studio 白板 agent 画出的场景落成一篇真正的笔记并打开，元素据自身 pageId 建页。
    fun openBoardInNote(board: List<CanvasElement>) {
        if (board.isEmpty()) return
        val pageId = board.firstOrNull()?.pageId ?: uid()
        val document = DocumentV2(
            id = uid(),
            title = "AI 白板讲解",
            pages = listOf(PageV2(id = pageId, elements = board)),
        )
        scope.launch {
            withContext(Dispatchers.IO) { UnifiedDocumentStore.save(context, document) }
            onOpenNote(document.id)
        }
    }

    fun submit() {
        val question = draft.trim()
        if (question.isBlank() || sending) return
        val agentHistory = messages.mapNotNull { message ->
            if (message.streaming || message.failed || message.markdown.isBlank()) return@mapNotNull null
            when (message.role) {
                StudioMessageRole.User -> AiAgentMessage.user(message.markdown)
                StudioMessageRole.Assistant -> AiAgentMessage.assistant(message.markdown)
            }
        }
        val useWeb = currentWebSettings.enabled
        draft = ""
        val assistantId = uid()
        // 白板 agent 画出的元素统一挂在这个页面 id 上，插入笔记时据此建页，保证 page.id 与元素 pageId 一致。
        val boardPageId = uid()
        messages += StudioChatMessage(role = StudioMessageRole.User, markdown = question)
        messages += StudioChatMessage(
            id = assistantId,
            role = StudioMessageRole.Assistant,
            markdown = "",
            streaming = true,
        )
        sending = true
        scope.launch {
            try {
                val systemPrompt = buildStudioSystemPrompt()
                var webRunResult: StudioWebAgentResult? = null
                val discoveredEngines = mutableMapOf<String, StudioSearchEngine>()
                val streamed = collectMarkdownStreamByFrame(
                    stream = { onDelta ->
                        // 思考增量统一进轨迹（联网和非联网模式一致）
                        val reasoningCallback: suspend (String) -> Unit = { chunk ->
                            updateAssistant(assistantId) {
                                it.copy(trail = it.trail.appendThinking(chunk))
                            }
                        }
                        if (useWeb) {
                            StudioWebAgentEngine.run(
                                context = context,
                                question = question,
                                history = agentHistory,
                                options = currentOptions,
                                search = { query, maxResults ->
                                    webSearchController.search(query, currentWebSettings.effectiveEngines)
                                        .take(maxResults)
                                        .map { result ->
                                            discoveredEngines[result.sourceId] = result.engine
                                            SearchHit(
                                                sourceId = result.sourceId,
                                                engine = result.engine.toWebSearchEngine(),
                                                query = result.query,
                                                rank = result.rank,
                                                title = result.title,
                                                url = result.url,
                                                snippet = result.snippet,
                                            )
                                        }
                                },
                                fetch = { hits -> localWebFetcher.fetchAll(context, hits) },
                                searchImages = { imageQuery ->
                                    // 配图与贴纸搜图共用 WebView 链路；WebView 不可用或无结果时退回直连抓取
                                    runCatching { webSearchController.searchImages(imageQuery) }
                                        .getOrElse { emptyList() }
                                        .ifEmpty {
                                            runCatching { LocalWebFetcher.searchImageUrls(imageQuery) }
                                                .getOrElse { emptyList() }
                                        }
                                },
                                onEvent = { event ->
                                    updateAssistant(assistantId) {
                                        it.copy(trail = it.trail.advance(event))
                                    }
                                },
                                onReasoning = reasoningCallback,
                                onDelta = onDelta,
                            ).onSuccess { webRunResult = it }.map { it.finalText }
                        } else {
                            // 非联网模式：function calling agent loop，模型自主调用搜图 + 白板绘图工具。
                            // 思考→调用工具→再思考的循环；配图与白板图示均由模型按需决定。
                            runCatching {
                                WhiteboardAgent.run(
                                    context = context,
                                    systemPrompt = systemPrompt,
                                    question = question,
                                    history = agentHistory,
                                    options = currentOptions,
                                    includeImageSearch = true,
                                    controller = webSearchController,
                                    pageId = boardPageId,
                                    scope = this,
                                    drawPaceMs = 220,
                                    onReasoning = reasoningCallback,
                                    onDelta = onDelta,
                                    onBoard = { board ->
                                        updateAssistant(assistantId) { it.copy(board = board) }
                                    },
                                    onDraw = { toolName, toolResult ->
                                        updateAssistant(assistantId) {
                                            it.copy(trail = it.trail.appendDraw(toolName, toolResult))
                                        }
                                    },
                                    onSearch = { query, urls ->
                                        val stepId = uid()
                                        updateAssistant(assistantId) {
                                            it.copy(
                                                trail = it.trail + StudioTrailStep(
                                                    id = stepId,
                                                    kind = StudioTrailKind.SEARCH,
                                                    text = "搜索“$query”配图 · " +
                                                        if (urls.isEmpty()) "未找到" else "找到 ${urls.size} 张",
                                                    done = true,
                                                ),
                                            )
                                        }
                                    },
                                )
                            }.mapCatching { it.answer }
                        }
                    },
                    onFirstDelta = {
                        updateAssistant(assistantId) { it.copy(streaming = true) }
                    },
                    onFrame = { snapshot ->
                        updateAssistant(assistantId) {
                            it.copy(renderSnapshot = snapshot, streaming = snapshot.streaming)
                        }
                    },
                )
                streamed.result.fold(
                    onSuccess = {
                        val rawAnswer = streamed.text
                        // 模型可能只画图没写正文（例如纯图示讲解），此时 rawAnswer 为空但 board 非空。
                        // 不要因为正文空就报错——有 board 就算成功，正文空就给占位文本让 UI 不报"没有收到回答"。
                        val currentBoard = messages.firstOrNull { it.id == assistantId }?.board.orEmpty()
                        if (rawAnswer.isBlank() && currentBoard.isEmpty()) {
                            updateAssistant(assistantId) {
                                it.copy(
                                    markdown = "没有收到可显示的回答，请重试。",
                                    streaming = false,
                                    failed = true,
                                    renderSnapshot = null,
                                )
                            }
                        } else {
                            // 联网模式：webRunResult.finalText 已由 StudioWebAgentEngine 注入完成
                            // 非联网模式：WhiteboardAgent 已用 function calling 完成搜图/白板绘制，answer 已含 image_resolved:
                            val answer = rawAnswer

                            val sourceUi = webRunResult?.sources.orEmpty().mapIndexedNotNull { index, source ->
                                val citation1 = "【${index + 1}】"
                                val citation2 = "[${index + 1}]"
                                if (answer.contains(citation1) || answer.contains(citation2)) {
                                    StudioSourceUi(
                                        id = source.sourceId,
                                        title = source.title,
                                        url = source.finalUrl,
                                        excerpt = source.blocks.take(3).joinToString("\n\n") { it.text }
                                            .ifBlank { source.text.take(1_200) },
                                        engine = discoveredEngines[source.sourceId],
                                        fetchedAtMillis = source.fetchedAtMillis,
                                        citationIndex = index + 1,
                                    )
                                } else null
                            }
                            // 配图在流结束后才注入（image: → image_resolved:），
                            // 而增量快照是从原始流构建的、仍含未解析占位符；
                            // 必须用最终文本重建一次快照，否则配图永远不会上屏。
                            val resolvedSnapshot = withContext(Dispatchers.Default) {
                                IncrementalMarkdownEngine().run {
                                    beginStream()
                                    appendChunk(answer)
                                    finishStream()
                                }
                            }
                            updateAssistant(assistantId) {
                                it.copy(
                                    markdown = answer,
                                    streaming = false,
                                    renderSnapshot = resolvedSnapshot,
                                    trail = it.trail.map { step -> step.copy(done = true) },
                                    sources = sourceUi,
                                )
                            }
                        }
                    },
                    onFailure = { error ->
                        updateAssistant(assistantId) {
                            val failedTrail =
                                if (!useWeb) it.trail
                                else it.trail.map { step -> step.copy(done = true) } + StudioTrailStep(
                                    id = uid(),
                                    kind = StudioTrailKind.ERROR,
                                    text = error.message?.takeIf(String::isNotBlank) ?: "联网检索失败",
                                    done = true,
                                )
                            if (streamed.text.isNotBlank()) {
                                it.copy(
                                    markdown = streamed.text,
                                    renderSnapshot = streamed.snapshot,
                                    streaming = false,
                                    failed = true,
                                    trail = failedTrail,
                                )
                            } else {
                                it.copy(
                                    markdown = error.message?.takeIf(String::isNotBlank)
                                        ?: "回答失败，请检查模型设置后重试。",
                                    renderSnapshot = null,
                                    streaming = false,
                                    failed = true,
                                    trail = failedTrail,
                                )
                            }
                        }
                    }
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                updateAssistant(assistantId) {
                    it.copy(
                        markdown = error.message?.takeIf(String::isNotBlank)
                            ?: "回答失败，请稍后重试。",
                        streaming = false,
                        failed = true,
                        trail = if (!useWeb) it.trail
                        else it.trail.map { step -> step.copy(done = true) } + StudioTrailStep(
                            id = uid(),
                            kind = StudioTrailKind.ERROR,
                            text = error.message?.takeIf(String::isNotBlank) ?: "联网检索失败",
                            done = true,
                        ),
                    )
                }
            } finally {
                sending = false
            }
        }
    }

    var autoScrollLocked by remember { mutableStateOf(true) }
    val density = LocalDensity.current
    val isAtBottom by remember {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val totalItems = layoutInfo.totalItemsCount
            if (totalItems == 0) true else {
                val lastItem = layoutInfo.visibleItemsInfo.lastOrNull()
                if (lastItem == null) false else {
                    val isLastIndex = lastItem.index == totalItems - 1
                    val thresholdPx = with(density) { 100.dp.toPx() }
                    val distanceFromBottom = (lastItem.offset + lastItem.size) - layoutInfo.viewportEndOffset
                    isLastIndex && distanceFromBottom <= thresholdPx
                }
            }
        }
    }

    LaunchedEffect(isAtBottom) {
        if (isAtBottom) {
            autoScrollLocked = true
        }
    }

    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress && !isAtBottom) {
            autoScrollLocked = false
        }
    }

    val latestRevision = messages.lastOrNull()?.renderSnapshot?.blocks?.lastOrNull()?.revision
        ?: messages.lastOrNull()?.markdown?.length?.toLong()
        ?: 0L
    LaunchedEffect(messages.size, latestRevision) {
        if (messages.isEmpty() || !autoScrollLocked || listState.isScrollInProgress) return@LaunchedEffect
        kotlinx.coroutines.yield()
        val lastItem = listState.layoutInfo.totalItemsCount - 1
        if (lastItem >= 0) {
            listState.animateScrollToItem(lastItem)
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .imePadding()
                .padding(horizontal = 16.dp)
        ) {
        val effectsSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
        Crossfade(
            targetState = messages.isEmpty(),
            modifier = Modifier.weight(1f).fillMaxWidth(),
            animationSpec = effectsSpec,
            label = "studioConversation"
        ) { empty ->
            if (empty) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Filled.Forum, null,
                            Modifier.size(52.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .45f)
                        )
                        Text("开始一段对话", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "直接向 AI 提问、总结、创作或延伸思考。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("帮我制定学习计划", "解释一个复杂概念").forEach { suggestion ->
                                SuggestionChip(onClick = { draft = suggestion }, label = { Text(suggestion) })
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    messages.forEach { message ->
                        val snapshot = message.renderSnapshot
                        // 联网检索的行动轨迹：思考、搜索、读取按发生顺序交错展示，
                        // 检索进行中自动展开，回答开始后收起为一行摘要。
                        if (message.role == StudioMessageRole.Assistant && message.trail.isNotEmpty()) {
                            item(key = "${message.id}:trail", contentType = "trail") {
                                StudioAgentTrailCard(
                                    messageId = message.id,
                                    steps = message.trail,
                                    active = message.streaming &&
                                        message.renderSnapshot?.blocks.isNullOrEmpty(),
                                )
                            }
                        }
                        // 深度思考内容：显示在回答上方，流式展开、回答开始后自动收起。
                        // 展开状态由卡片按消息持久保存，滚出屏幕后不会重置。
                        if (message.role == StudioMessageRole.Assistant && message.reasoning.isNotBlank()) {
                            item(key = "${message.id}:reasoning", contentType = "reasoning") {
                                StudioReasoningCard(
                                    messageId = message.id,
                                    reasoning = message.reasoning,
                                    active = message.streaming &&
                                        message.renderSnapshot?.blocks.isNullOrEmpty()
                                )
                            }
                        }
                        // 白板卡片（小红书风格）：顶部 header + 画布。
                        // 卡片只承载画布；模型的文字解释走下方正文 markdown blocks，不放在卡片内。
                        if (message.role == StudioMessageRole.Assistant && message.board.isNotEmpty()) {
                            item(key = "${message.id}:board", contentType = "board") {
                                StudioBoardCard(
                                    board = message.board,
                                    message = message,
                                    onOpenInWhiteboard = { openBoardInNote(message.board) },
                                )
                            }
                        }
                        // 正文 markdown blocks：解释放在这里（board 非空时也渲染，图在文前、解释在文后）
                        if (
                            message.role == StudioMessageRole.Assistant &&
                            snapshot != null && snapshot.blocks.isNotEmpty()
                        ) {
                            items(
                                count = snapshot.blocks.size,
                                key = { index -> "${message.id}:${snapshot.blocks[index].key}" },
                                contentType = { index -> markdownBlockContentType(snapshot.blocks[index]) },
                            ) { index ->
                                StudioAssistantBlockCard(
                                    message = message,
                                    block = snapshot.blocks[index],
                                    activeTail = snapshot.streaming && index == snapshot.blocks.lastIndex,
                                )
                            }
                        } else {
                            // 兜底：user 消息、或 assistant 没有生成 markdown blocks 时
                            // 用户气泡始终渲染；assistant 仅在确实有内容或正在流式时渲染
                            val showMessage = message.role == StudioMessageRole.User ||
                                message.markdown.isNotBlank() ||
                                (message.streaming && message.reasoning.isBlank() && message.trail.isEmpty() && message.board.isEmpty())
                            if (showMessage) {
                                item(key = message.id, contentType = "message") {
                                    StudioMessageCard(message)
                                }
                            }
                        }
                        if (message.role == StudioMessageRole.Assistant && message.sources.isNotEmpty()) {
                            item(key = "${message.id}:sources", contentType = "sources") {
                                StudioSourceChips(
                                    sources = message.sources,
                                    onSourceClick = { selectedSource = it },
                                )
                            }
                        }
                        item(key = "${message.id}:gap", contentType = "gap") {
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                }
            }
        }
        Surface(
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = 4.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TextField(
                    value = draft,
                    onValueChange = { draft = it },
                    modifier = Modifier.weight(1f),
                    minLines = 1,
                    maxLines = 4,
                    placeholder = { Text(if (webSettings.enabled) "联网提问…" else "向 AI 提问…") },
                    shape = MaterialTheme.shapes.extraLarge,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { submit() }),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent
                    )
                )
                FilledIconButton(
                    onClick = { submit() },
                    enabled = draft.isNotBlank() && !sending,
                    modifier = Modifier.padding(bottom = 4.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, "发送")
                }
            }
        }
        }
        StudioLocalSearchHost(
            controller = webSearchController,
            modifier = Modifier.align(Alignment.BottomStart),
        )
        StudioSourceSheet(
            source = selectedSource,
            wide = wideSourceSheet,
            onDismiss = { selectedSource = null },
            onOpenUrl = { url -> runCatching { uriHandler.openUri(url) } },
            modifier = Modifier.align(Alignment.CenterEnd).padding(12.dp),
        )
    }
}

/**
 * 深度思考卡片：M3 Expressive 的可折叠推理面板。
 * 思考进行中自动展开并显示 LoadingIndicator，回答开始后自动收起为一行摘要；
 * 随时可点击头部重新展开查看完整推理。
 */
@Composable
private fun StudioReasoningCard(messageId: String, reasoning: String, active: Boolean) {
    // LazyColumn 会释放离屏 item。rememberSaveable 保留用户的展开选择，且已完成
    // 的思考初次进入屏幕时直接保持收起，避免“先展开再收回”的滚动闪动。
    var expanded by rememberSaveable(messageId) { mutableStateOf(active) }
    var autoCollapsed by rememberSaveable(messageId) { mutableStateOf(!active) }
    val reasoningScrollState = rememberScrollState()
    val autoScrollSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    LaunchedEffect(active) {
        if (!active && !autoCollapsed) {
            autoCollapsed = true
            expanded = false
        }
    }
    // 流式推理超过最大高度后，跟随内容底部。maxValue 在文字重新布局后更新，
    // collectLatest 会中断上一段动画并使用 M3 Expressive 当前主题的 MotionScheme。
    LaunchedEffect(active, expanded, reasoningScrollState) {
        if (!active || !expanded) return@LaunchedEffect
        snapshotFlow { reasoningScrollState.maxValue }
            .collectLatest { maxValue ->
                if (maxValue > reasoningScrollState.value) {
                    reasoningScrollState.animateScrollTo(maxValue, autoScrollSpec)
                }
            }
    }
    val spatialFloatSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = spatialFloatSpec,
        label = "reasoningChevron"
    )
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = .42f)
    ) {
        Column {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (active) {
                    LoadingIndicator(Modifier.size(22.dp))
                } else {
                    Icon(
                        Icons.Filled.Psychology, null, Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                Text(
                    if (active) "正在思考…" else "思考过程",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Icon(
                    Icons.Filled.ExpandMore, if (expanded) "收起" else "展开",
                    Modifier.size(20.dp).graphicsLayer { rotationZ = chevronRotation },
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            val spatialSpec = MaterialTheme.motionScheme.defaultSpatialSpec<androidx.compose.ui.unit.IntSize>()
            val effectsSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn(effectsSpec) + expandVertically(animationSpec = spatialSpec),
                exit = fadeOut(effectsSpec) + shrinkVertically(animationSpec = spatialSpec)
            ) {
                StreamingMarkdownContent(
                    markdown = reasoning,
                    streaming = active,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                        .verticalScroll(reasoningScrollState)
                        .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                    baseStyle = MaterialTheme.typography.bodySmall,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    showStreamingIndicator = false,
                    allowImages = false,
                )
            }
        }
    }
}

/**
 * Studio 白板图卡片（小红书风格）。
 *
 * 结构：顶部 header（左：彩色 app icon + "Suixinji"；右：放大按钮，点击在白板中打开）
 *       中部 画布（WhiteboardScenePreview，按比例缩放内联只读展示）
 *
 * 卡片只承载画布；模型的文字解释走下方的正文 markdown blocks，不放在卡片内。
 * 画布用 Canvas 原生绘制，只承载图形/线条/标签；复杂 Markdown、数学公式等
 * 文字解释通过正文 StreamingMarkdownContent 渲染。
 */
@Composable
private fun StudioBoardCard(
    board: List<CanvasElement>,
    message: StudioChatMessage,
    onOpenInWhiteboard: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.fillMaxWidth()) {
            // 顶部 header：左 彩色 icon + "Suixinji"，右 放大按钮（在白板中打开）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // 彩色 icon：用 Image 而非 Icon，保留 launcher foreground 的彩色，不施加 tint。
                    androidx.compose.foundation.Image(
                        painter = androidx.compose.ui.res.painterResource(
                            com.feng.suixinji.R.drawable.ic_launcher_foreground
                        ),
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                    )
                    Text(
                        "Suixinji",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                IconButton(
                    onClick = onOpenInWhiteboard,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.OpenInFull,
                        contentDescription = "在白板中打开",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant,
                thickness = 0.5.dp,
            )
            // 画布区域
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface,
            ) {
                WhiteboardScenePreview(
                    elements = board,
                    modifier = Modifier.padding(10.dp),
                    animate = true,
                )
            }
        }
    }
}

@Composable
private fun StudioAssistantBlockCard(
    message: StudioChatMessage,
    block: MarkdownRenderBlock,
    activeTail: Boolean,
) {
    val content = if (message.failed) MaterialTheme.colorScheme.error
    else MaterialTheme.colorScheme.onSurface
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
        Column(
            modifier = Modifier
                .fillMaxWidth(.94f)
                .widthIn(max = 840.dp)
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            StreamingMarkdownBlock(
                block = block,
                bodyStyle = MaterialTheme.typography.bodyLarge,
                baseStyle = null,
                contentColor = content,
                activeTail = activeTail,
            )
            // 已有独立思考内容时，正文不再重复显示进度动画和提示。
            if (activeTail && message.reasoning.isBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LoadingIndicator(Modifier.size(20.dp))
                    Text("回答", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun StudioMessageCard(message: StudioChatMessage) {
    val userMessage = message.role == StudioMessageRole.User
    if (userMessage) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(.82f).widthIn(max = 680.dp),
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            ) {
                Text(
                    text = message.markdown,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        }
        return
    }

    val snapshot = message.renderSnapshot
    val hasAnswer = message.markdown.isNotBlank() || snapshot?.blocks?.isNotEmpty() == true
    val contentColor = if (message.failed) MaterialTheme.colorScheme.error
    else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(.94f)
                .widthIn(max = 840.dp)
                .padding(horizontal = 4.dp, vertical = 2.dp)
        ) {
            if (!hasAnswer && message.streaming && message.reasoning.isBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LoadingIndicator(Modifier.size(24.dp))
                    Text("思考", style = MaterialTheme.typography.labelLarge)
                }
            } else if (hasAnswer) {
                if (snapshot != null) {
                    StreamingMarkdownContent(
                        snapshot = snapshot,
                        modifier = Modifier.fillMaxWidth(),
                        contentColor = contentColor,
                    )
                } else {
                    StreamingMarkdownContent(
                        markdown = message.markdown,
                        streaming = message.streaming,
                        modifier = Modifier.fillMaxWidth(),
                        contentColor = contentColor,
                    )
                }
            }
        }
    }
}

@Composable
private fun StudioSourcesSection(notes: List<NoteSummary>) {
    if (notes.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    Icons.AutoMirrored.Filled.MenuBook, null,
                    Modifier.size(52.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .5f)
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "文库为空",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "你的笔记会自动成为对话的知识来源。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .7f)
                )
            }
        }
        return
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text(
                "${notes.size} 个来源 · 全部笔记自动同步",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)
            )
        }
        items(notes.size, key = { notes[it].id }) { index ->
            val note = notes[index]
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    contentColor = MaterialTheme.colorScheme.onSurface
                )
            ) {
                ListItem(
                    headlineContent = {
                        Text(
                            note.title.ifBlank { "未命名笔记" },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    supportingContent = {
                        Text(
                            formatNoteDate(note.updatedAt),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    leadingContent = {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.AutoMirrored.Filled.MenuBook, null,
                                    Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                )
            }
        }
    }
}

@Composable

private fun StudioCanvasMock() {
    Card(
        modifier = Modifier.fillMaxSize(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            contentColor = MaterialTheme.colorScheme.onSurface
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.Draw, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                Text("Studio 画布", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                listOf(Color.Black, Color(0xFFE53935), Color(0xFF43A047), Color(0xFF1E88E5)).forEach { color ->
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .background(color, CircleShape)
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.9f))
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Filled.Draw,
                        null,
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(
                        "新建您的手写绘图画布",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "点击任意颜色或工具即可在此书写公式、画草图",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                }
            }
        }
    }
}

@Composable

private fun StudioAiPanel() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(8.dp))
            Text("Studio AI 助手", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(16.dp))
        Text(
            "AI 已经为您准备就绪。在这里，您可以框选屏幕上的公式进行求解，或者一键对当前大纲生成复习闪卡。",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = {},
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium
        ) {
            Text("智能识别圈选内容")
        }
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = {},
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
            ),
            shape = MaterialTheme.shapes.medium
        ) {
            Text("一键智能生成闪卡")
        }
    }
}

@Composable
private fun JournalSearchScreen(
    notes: List<NoteSummary>,
    onBack: () -> Unit,
    onOpenNote: (String) -> Unit,
    onToggleBookmark: (String, Boolean) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf(true) }
    var bookmarkedOnly by remember { mutableStateOf(false) }

    SearchBar(
        inputField = {
            SearchBarDefaults.InputField(
                query = query,
                onQueryChange = { query = it },
                onSearch = { expanded = true },
                expanded = expanded,
                onExpandedChange = { state ->
                    if (!state && query.isEmpty()) onBack()
                    expanded = state
                },
                placeholder = { Text("搜索笔记") },
                leadingIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, "返回")
                    }
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Filled.Close, "清除")
                        }
                    }
                }
            )
        },
        expanded = expanded,
        onExpandedChange = { state ->
            if (!state && query.isEmpty()) onBack()
            expanded = state
        },
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = bookmarkedOnly,
                    onClick = { bookmarkedOnly = !bookmarkedOnly },
                    label = { Text("仅收藏") }
                )
            }
            Spacer(Modifier.height(8.dp))
            // 真实搜索：匹配标题与内容摘要（含手写识别文本）
            val results = remember(query, bookmarkedOnly, notes) {
                notes.filter { note ->
                    (!bookmarkedOnly || note.bookmarked) && (
                        query.isBlank() ||
                            note.title.contains(query, ignoreCase = true) ||
                            note.preview.contains(query, ignoreCase = true)
                        )
                }.take(30)
            }
            JournalSectionLabel(if (query.isBlank()) "近期笔记" else "搜索结果（${results.size}）")
            Spacer(Modifier.height(8.dp))
            if (results.isEmpty()) {
                Text(
                    if (notes.isEmpty()) "还没有笔记，先去首页创建一篇吧。" else "没有找到相关笔记。",
                    modifier = Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            // P2: 搜索结果 staggered 入场动画
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                results.forEachIndexed { index, note ->
                    androidx.compose.runtime.key(note.id) {
                        var visible by remember { mutableStateOf(false) }
                        LaunchedEffect(note.id) {
                            delay(index * 60L)
                            visible = true
                        }
                        AnimatedVisibility(
                            visible = visible,
                            enter = fadeIn(tween(240)) + slideInVertically(tween(300)) { it / 6 }
                        ) {
                            JournalNoteRow(note, onClick = onOpenNote, onToggleBookmark = onToggleBookmark)
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

data class FolderData(
    val name: String,
    val count: Int,
    val color: Color,
    val icon: ImageVector
)

@Composable
private fun CategoryToggleRow(
    selectedCategory: Int,
    onCategorySelected: (Int) -> Unit,
    labels: List<String> = listOf("全部", "收藏"),
    shiftDividerTowardUnselected: Boolean = false
) {
    val density = LocalDensity.current
    var naturalRowWidthPx by remember(labels, density.density, density.fontScale) {
        mutableIntStateOf(0)
    }
    val keepOriginalOuterWidth = shiftDividerTowardUnselected && naturalRowWidthPx > 0
    val segmentedRowModifier = when {
        keepOriginalOuterWidth -> Modifier.width(with(density) { naturalRowWidthPx.toDp() })
        shiftDividerTowardUnselected -> Modifier
            .widthIn(max = 360.dp)
            .onSizeChanged { size ->
                if (size.width > 0 && naturalRowWidthPx == 0) {
                    naturalRowWidthPx = size.width
                }
            }
        else -> Modifier.widthIn(max = 360.dp)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        SingleChoiceSegmentedButtonRow(
            modifier = segmentedRowModifier
        ) {
            labels.forEachIndexed { index, label ->
                val segmentWeight by animateFloatAsState(
                    targetValue = if (selectedCategory == index) 1.3f else 1f,
                    animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                    label = "categoryDividerWeight"
                )
                SegmentedButton(
                    modifier = if (keepOriginalOuterWidth) {
                        Modifier.weight(segmentWeight)
                    } else {
                        Modifier
                    },
                    selected = selectedCategory == index,
                    onClick = { onCategorySelected(index) },
                    shape = SegmentedButtonDefaults.itemShape(index, labels.size),
                    icon = {
                        if (selectedCategory == index) {
                            Box(modifier = Modifier.offset(y = 1.2.dp)) {
                                SegmentedButtonDefaults.ActiveIcon()
                            }
                        }
                    },
                    label = {
                        Text(
                            text = label,
                            fontFamily = GoogleSansFlex,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                )
            }
        }
    }
}

@Composable
private fun FolderGrid(
    selectedCategory: Int,
    onFolderClick: () -> Unit
) {
    val personalFolders = listOf(
        FolderData("Figma", 4, Color(0xFFF24E1E), Icons.Filled.Brush),
        FolderData("Mobbin", 12, Color(0xFF000000), Icons.Filled.PhoneAndroid),
        FolderData("Framer", 5, Color(0xFF0052FF), Icons.Filled.Web),
        FolderData("Dropbox", 2, Color(0xFF0061FF), Icons.Filled.CloudQueue)
    )
    val collaborativeFolders = listOf(
        FolderData("Team_Sync", 8, Color(0xFFE91E63), Icons.Filled.People),
        FolderData("Design_System", 15, Color(0xFFFF9800), Icons.Filled.Star),
        FolderData("Launch_Plan", 3, Color(0xFF4CAF50), Icons.Filled.PlayArrow)
    )
    // P3: 分类切换 Crossfade 过渡
    Crossfade(targetState = selectedCategory, animationSpec = tween(240), label = "category") { category ->
        val folders = if (category == 0) personalFolders else collaborativeFolders
        androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
            columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(2),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 88.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            items(folders) { folder ->
                FolderCard(folder = folder, onClick = onFolderClick)
            }
        }
    }
}

@Composable
private fun FolderCard(folder: FolderData, onClick: () -> Unit) {
    // P1: 卡片按压缩放反馈（container transform 前奏）
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val cardScale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "cardScale"
    )
    ElevatedCard(
        onClick = onClick,
        interactionSource = interaction,
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1.2f)
            .graphicsLayer { scaleX = cardScale; scaleY = cardScale },
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Row: Logo & Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Brand Logo container
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    when (folder.name) {
                        "Figma" -> FigmaLogo(Modifier.size(22.dp))
                        "Mobbin" -> MobbinLogo(Modifier.size(22.dp))
                        "Framer" -> FramerLogo(Modifier.size(22.dp))
                        "Dropbox" -> DropboxLogo(Modifier.size(22.dp))
                        else -> Icon(
                            imageVector = folder.icon,
                            contentDescription = null,
                            tint = folder.color,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                // Count badge
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ) {
                    Text(
                        text = "${folder.count} files",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        fontFamily = GoogleSansFlex
                    )
                }
            }

            // Center Visual Area: stacked document preview
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.BottomCenter
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.82f)
                        .height(14.dp)
                        .graphicsLayer { rotationZ = -4f; translationY = -8f }
                        .background(
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f),
                            shape = RoundedCornerShape(4.dp)
                        )
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.9f)
                        .height(14.dp)
                        .graphicsLayer { rotationZ = 4f; translationY = -4f }
                        .background(
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                            shape = RoundedCornerShape(4.dp)
                        )
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(16.dp)
                        .background(
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(4.dp)
                        )
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Gesture,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.size(10.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.6f)
                            .height(3.dp)
                            .background(
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f),
                                shape = CircleShape
                            )
                    )
                }
            }

            // Bottom Name
            Text(
                text = folder.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                fontFamily = GoogleSansFlex,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 2.dp)
            )
        }
    }
}

@Composable
private fun FigmaLogo(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val r = size.width / 4
        drawCircle(Color(0xFFF24E1E), radius = r, center = Offset(r, r))
        drawCircle(Color(0xFFFF7262), radius = r, center = Offset(3 * r, r))
        drawCircle(Color(0xFFA259FF), radius = r, center = Offset(r, 2 * r))
        drawCircle(Color(0xFF1ABC9C), radius = r, center = Offset(3 * r, 2 * r))
        drawCircle(Color(0xFF0ACF83), radius = r, center = Offset(r, 3 * r))
    }
}

@Composable
private fun MobbinLogo(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(0f, h)
            lineTo(w * 0.25f, 0f)
            lineTo(w * 0.5f, h * 0.6f)
            lineTo(w * 0.75f, 0f)
            lineTo(w, h)
            lineTo(w * 0.8f, h)
            lineTo(w * 0.75f, h * 0.35f)
            lineTo(w * 0.5f, h * 0.85f)
            lineTo(w * 0.25f, h * 0.35f)
            lineTo(w * 0.2f, h)
            close()
        }
        drawPath(path, color = Color.Black)
    }
}

@Composable
private fun FramerLogo(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(0f, 0f)
            lineTo(w, 0f)
            lineTo(0.5f * w, 0.33f * h)
            close()
            moveTo(0.5f * w, 0.33f * h)
            lineTo(w, 0.33f * h)
            lineTo(0.5f * w, 0.67f * h)
            lineTo(0f, 0.67f * h)
            close()
            moveTo(0f, 0.67f * h)
            lineTo(0.5f * w, 0.67f * h)
            lineTo(0f, h)
            close()
        }
        drawPath(path, color = Color.Black)
    }
}

@Composable
private fun DropboxLogo(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val c = Color(0xFF0061FF)
        val lt = Path().apply {
            moveTo(w * 0.25f, h * 0.15f)
            lineTo(w * 0.5f, h * 0.3f)
            lineTo(w * 0.25f, h * 0.45f)
            lineTo(0f, h * 0.3f)
            close()
        }
        val rt = Path().apply {
            moveTo(w * 0.75f, h * 0.15f)
            lineTo(w, h * 0.3f)
            lineTo(w * 0.75f, h * 0.45f)
            lineTo(w * 0.5f, h * 0.3f)
            close()
        }
        val lb = Path().apply {
            moveTo(0f, h * 0.5f)
            lineTo(w * 0.25f, h * 0.35f)
            lineTo(w * 0.5f, h * 0.5f)
            lineTo(w * 0.25f, h * 0.65f)
            close()
        }
        val rb = Path().apply {
            moveTo(w * 0.5f, h * 0.5f)
            lineTo(w * 0.75f, h * 0.35f)
            lineTo(w, h * 0.5f)
            lineTo(w * 0.75f, h * 0.65f)
            close()
        }
        val bottom = Path().apply {
            moveTo(w * 0.25f, h * 0.65f)
            lineTo(w * 0.5f, h * 0.5f)
            lineTo(w * 0.75f, h * 0.65f)
            lineTo(w * 0.5f, h * 0.85f)
            close()
        }
        drawPath(lt, color = c)
        drawPath(rt, color = c)
        drawPath(lb, color = c)
        drawPath(rb, color = c)
        drawPath(bottom, color = c)
    }
}
