@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class
)

package com.feng.suixinji.ui.settings

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material3.OutlinedButton
import com.feng.suixinji.ai.AiCapability
import com.feng.suixinji.ai.AiEndpointConfig
import com.feng.suixinji.ai.AiProtocol
import com.feng.suixinji.ai.ModelProviderSettingsStore
import com.feng.suixinji.ai.ProviderCatalog
import com.feng.suixinji.ai.ProviderPreset
import com.feng.suixinji.ai.ModelAiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException
import java.net.URI

/**
 * Google 账号切换卡片式设置弹窗：居中浮层，头部大头像 + 问候语 + 信息胶囊，
 * 下方一张独立圆角卡片包裹能力列表（图标圆圈 + 标题 + 状态 + 箭头），
 * 点击某一行才下钻到该能力的接口编辑表单，返回箭头回到列表。
 */
@Composable
fun ModelSettingsDialog(
    avatar: android.graphics.Bitmap?,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    var draftSettings by remember { mutableStateOf(ModelProviderSettingsStore.load(context)) }
    var editingCapability by rememberSaveable { mutableStateOf<AiCapability?>(null) }
    var keyRevision by remember { mutableIntStateOf(0) }
    val maxHeight = (configuration.screenHeightDp * .82f).dp

    fun hasKey(config: AiEndpointConfig): Boolean = runCatching {
        ModelProviderSettingsStore.hasApiKey(context, config)
    }.getOrDefault(false)

    // 预测性返回手势：在下钻编辑页时，返回手势回到设置列表而非直接退出弹窗；
    // 拖动进度实时驱动编辑页向右滑出的预览动画。列表页时不拦截，交给弹窗默认关闭。
    var backProgress by remember { mutableFloatStateOf(0f) }
    PredictiveBackHandler(enabled = editingCapability != null) { progress ->
        try {
            progress.collect { backProgress = it.progress }
            editingCapability = null
            backProgress = 0f
        } catch (cancel: CancellationException) {
            backProgress = 0f
        }
    }

    BasicAlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        // 顶部对齐并留出与日历账号卡片一致的上边距；横屏时约束最大宽度后居中，
        // 与 Journal 内容区中心对齐。
        Box(
            Modifier.fillMaxSize().padding(horizontal = 24.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            Surface(
                modifier = Modifier
                    .padding(top = (configuration.screenHeightDp * .06f).dp)
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .heightIn(max = maxHeight),
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 3.dp,
                shadowElevation = 10.dp
            ) {
                AnimatedContent(
                    targetState = editingCapability,
                    transitionSpec = {
                        if (targetState != null) {
                            (fadeIn(spring(stiffness = Spring.StiffnessMedium)) +
                                slideInHorizontally(spring(stiffness = Spring.StiffnessMediumLow)) { it / 6 })
                                .togetherWith(fadeOut(spring(stiffness = Spring.StiffnessMedium)))
                        } else {
                            (fadeIn(spring(stiffness = Spring.StiffnessMedium)) +
                                slideInHorizontally(spring(stiffness = Spring.StiffnessMediumLow)) { -it / 6 })
                                .togetherWith(fadeOut(spring(stiffness = Spring.StiffnessMedium)))
                        }
                    },
                    label = "settingsDrilldown"
                ) { capability ->
                    if (capability == null) {
                        SettingsHub(
                            avatar = avatar,
                            settings = draftSettings,
                            hasKey = ::hasKey,
                            onClose = onDismiss,
                            onOpenCapability = { editingCapability = it }
                        )
                    } else {
                        Box(
                            Modifier.graphicsLayer {
                                // 预测性返回预览：随手势右滑并淡出
                                translationX = backProgress * size.width * .28f
                                alpha = 1f - backProgress * .35f
                            }
                        ) {
                            CapabilityEditor(
                                capability = capability,
                                settings = draftSettings,
                                onSettingsChanged = { draftSettings = it },
                                keyRevision = keyRevision,
                                onKeyChanged = { keyRevision++ },
                                onBack = { editingCapability = null }
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 首屏：Google 账号切换卡片风格——大头像、问候语、信息胶囊、能力列表卡片。 */
@Composable
private fun SettingsHub(
    avatar: android.graphics.Bitmap?,
    settings: com.feng.suixinji.ai.ModelProviderSettings,
    hasKey: (AiEndpointConfig) -> Boolean,
    onClose: () -> Unit,
    onOpenCapability: (AiCapability) -> Unit
) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        Box(Modifier.fillMaxWidth().padding(top = 8.dp, end = 8.dp)) {
            IconButton(onClick = onClose, modifier = Modifier.align(Alignment.TopEnd)) {
                Icon(Icons.Filled.Close, "关闭")
            }
        }
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                Modifier.size(84.dp).background(MaterialTheme.colorScheme.tertiaryContainer, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (avatar != null) {
                    Image(
                        bitmap = avatar.asImageBitmap(),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize().clip(CircleShape),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Icon(
                        Icons.Filled.Person, null, Modifier.size(44.dp),
                        tint = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
            }
            Text(
                "随心记，您好！",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Medium
            )
            AssistChip(
                onClick = {},
                enabled = false,
                label = { Text("密钥只保存在这台设备") },
                leadingIcon = { Icon(Icons.Filled.Lock, null, Modifier.size(16.dp)) },
                colors = AssistChipDefaults.assistChipColors(
                    disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    disabledLeadingIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                border = AssistChipDefaults.assistChipBorder(
                    enabled = true,
                    borderColor = MaterialTheme.colorScheme.outlineVariant
                )
            )
        }

        Spacer(Modifier.height(20.dp))

        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest
        ) {
            Column {
                Text(
                    "模型接口",
                    modifier = Modifier.padding(start = 20.dp, top = 16.dp, bottom = 4.dp),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                AiCapability.entries.forEachIndexed { index, capability ->
                    val config = settings[capability]
                    val configured = config.isLocallyValid && hasKey(config)
                    CapabilityRow(
                        capability = capability,
                        config = config,
                        configured = configured,
                        onClick = { onOpenCapability(capability) }
                    )
                    if (index != AiCapability.entries.lastIndex) {
                        HorizontalDivider(
                            Modifier.padding(start = 68.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .4f)
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
        }

        Spacer(Modifier.height(20.dp))

        Text(
            "本机加密存储 · 不上传、不同步",
            modifier = Modifier.fillMaxWidth().padding(bottom = 22.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun CapabilityRow(
    capability: AiCapability,
    config: AiEndpointConfig,
    configured: Boolean,
    onClick: () -> Unit
) {
    ListItem(
        modifier = Modifier.clip(RoundedCornerShape(4.dp)).clickable(onClick = onClick),
        leadingContent = {
            Box(
                Modifier.size(40.dp).background(
                    if (configured) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                    CircleShape
                ),
                contentAlignment = Alignment.Center
            ) {
                if (configured) {
                    ProviderLogo(
                        providerId = config.providerId,
                        contentDescription = config.providerName,
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                } else {
                    Icon(
                        capability.icon,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        headlineContent = { Text(capability.title) },
        supportingContent = {
            Text(
                if (configured) config.providerName else statusText(config),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        trailingContent = {
            Icon(
                Icons.Filled.ChevronRight, null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent)
    )
}

private fun statusText(config: AiEndpointConfig): String = when {
    config.endpoint.isBlank() -> "尚未接入"
    config.model.isBlank() -> "缺少模型 ID"
    else -> "缺少 API Key"
}

/** 下钻页：单个能力的协议 / 厂商 / 地址 / 模型 / 密钥表单。 */
@Composable
private fun CapabilityEditor(
    capability: AiCapability,
    settings: com.feng.suixinji.ai.ModelProviderSettings,
    onSettingsChanged: (com.feng.suixinji.ai.ModelProviderSettings) -> Unit,
    keyRevision: Int,
    onKeyChanged: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var keyDraft by remember(capability) { mutableStateOf("") }
    var keyVisible by remember(capability) { mutableStateOf(false) }
    var saveMessage by remember(capability) { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }

    val activeConfig = settings[capability]
    val endpointIsSecure = remember(activeConfig.endpoint) { isSecureEndpoint(activeConfig.endpoint) }
    val hasSavedKey = remember(activeConfig.capability, activeConfig.protocol, activeConfig.endpoint, keyRevision) {
        if (endpointIsSecure) runCatching {
            ModelProviderSettingsStore.hasApiKey(context, activeConfig)
        }.getOrDefault(false) else false
    }

    fun update(next: AiEndpointConfig) {
        onSettingsChanged(settings.with(capability, next))
    }

    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
            }
            Text(
                capability.title,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.width(48.dp))
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .5f))

        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (capability == AiCapability.CHAT) {
                SettingsGroupCard {
                    GroupLabel("接口协议")
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        AiProtocol.entries.forEachIndexed { index, protocol ->
                            SegmentedButton(
                                selected = activeConfig.protocol == protocol,
                                onClick = {
                                    val presetId = if (protocol == AiProtocol.OPENAI_COMPATIBLE) {
                                        "custom-openai"
                                    } else "custom-anthropic"
                                    val preset = ProviderCatalog.find(presetId)!!
                                    update(
                                        activeConfig.copy(
                                            providerId = preset.id,
                                            providerName = preset.name,
                                            protocol = protocol,
                                            endpoint = preset.endpoints[capability].orEmpty(),
                                            model = ""
                                        )
                                    )
                                    keyDraft = ""
                                    saveMessage = null
                                },
                                shape = SegmentedButtonDefaults.itemShape(index, AiProtocol.entries.size),
                                label = { Text(protocol.label, maxLines = 1) }
                            )
                        }
                    }
                }
            } else {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        Icons.Filled.Hub, null, Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "该能力使用 OpenAI 兼容协议",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            SettingsGroupCard {
                GroupLabel("模型厂商")
                ProviderSelector(
                    capability = capability,
                    activeConfig = activeConfig,
                    onSelect = { preset ->
                        update(
                            activeConfig.copy(
                                providerId = preset.id,
                                providerName = preset.name,
                                protocol = preset.protocol,
                                endpoint = preset.endpoints[capability].orEmpty(),
                                model = ""
                            )
                        )
                        keyDraft = ""
                        saveMessage = null
                    }
                )

                if (activeConfig.providerId.startsWith("custom")) {
                    OutlinedTextField(
                        value = activeConfig.providerName,
                        onValueChange = { update(activeConfig.copy(providerName = it.take(48))) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("厂商显示名称") },
                        shape = MaterialTheme.shapes.large,
                        singleLine = true
                    )
                }

                OutlinedTextField(
                    value = activeConfig.endpoint,
                    onValueChange = { update(activeConfig.copy(endpoint = it.trimStart())); saveMessage = null },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("完整 API 地址") },
                    placeholder = {
                        Text(
                            if (activeConfig.protocol == AiProtocol.ANTHROPIC_MESSAGES)
                                "https://example.com/v1/messages"
                            else when (capability) {
                                AiCapability.CHAT -> "https://example.com/v1/chat/completions"
                                AiCapability.IMAGE -> "https://example.com/v1/images/generations"
                                AiCapability.EMBEDDING -> "https://example.com/v1/embeddings"
                            }
                        )
                    },
                    supportingText = {
                        Text(
                            if (activeConfig.endpoint.isBlank() || endpointIsSecure)
                                "Base URL 与路径合并填写"
                            else "仅允许无内嵌账号信息的 HTTPS 地址"
                        )
                    },
                    isError = activeConfig.endpoint.isNotBlank() && !endpointIsSecure,
                    shape = MaterialTheme.shapes.large,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                    singleLine = true
                )

                OutlinedTextField(
                    value = activeConfig.model,
                    onValueChange = { update(activeConfig.copy(model = it.trim())); saveMessage = null },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("模型 ID") },
                    placeholder = { Text("厂商控制台中的原始模型 ID") },
                    shape = MaterialTheme.shapes.large,
                    singleLine = true
                )
            }

            SettingsGroupCard {
                GroupLabel("API Key")
                OutlinedTextField(
                    value = keyDraft,
                    onValueChange = { keyDraft = it.trimStart() },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(if (hasSavedKey) "已安全保存，留空不会替换" else "粘贴该接口的 API Key") },
                    leadingIcon = { Icon(Icons.Filled.Key, null) },
                    trailingIcon = {
                        IconButton(onClick = { keyVisible = !keyVisible }) {
                            Icon(
                                if (keyVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                if (keyVisible) "隐藏密钥" else "显示密钥"
                            )
                        }
                    },
                    visualTransformation = if (keyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    shape = MaterialTheme.shapes.large,
                    singleLine = true
                )
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Filled.Lock, null, Modifier.size(15.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        if (hasSavedKey) "已用 Keystore 加密并绑定当前域名"
                        else "密钥不会进入 APK、日志、云备份或迁移",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            AnimatedVisibility(
                visible = saveMessage != null,
                enter = fadeIn() + scaleIn(initialScale = .96f),
                exit = fadeOut() + scaleOut(targetScale = .96f)
            ) {
                val ok = saveMessage == "已安全保存"
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = if (ok) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            if (ok) Icons.Filled.CheckCircle else Icons.Filled.Close,
                            null, Modifier.size(20.dp),
                            tint = if (ok) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            saveMessage.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (ok) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (hasSavedKey) {
                    TextButton(onClick = {
                        runCatching { ModelProviderSettingsStore.clearApiKey(context, activeConfig) }
                        keyDraft = ""
                        onKeyChanged()
                        saveMessage = "已删除该厂商的密钥"
                    }) {
                        Icon(Icons.Filled.DeleteOutline, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("删除密钥")
                    }
                }
                Button(
                    onClick = {
                        val normalized = activeConfig.copy(
                            providerName = activeConfig.providerName.trim().ifBlank { "自定义兼容厂商" },
                            endpoint = activeConfig.endpoint.trim(),
                            model = activeConfig.model.trim(),
                            enabled = true
                        )
                        val error = validate(normalized)
                        if (error != null) { saveMessage = error; return@Button }
                        saving = true
                        scope.launch {
                            val result = withContext(Dispatchers.IO) {
                                runCatching {
                                    val next = settings.with(capability, normalized)
                                    ModelProviderSettingsStore.saveConfig(context, next)
                                    keyDraft.takeIf { it.isNotBlank() }?.let {
                                        ModelProviderSettingsStore.saveApiKey(context, normalized, it)
                                    }
                                    next
                                }
                            }
                            result.onSuccess { saved ->
                                onSettingsChanged(saved)
                                keyDraft = ""
                                keyVisible = false
                                onKeyChanged()
                                saveMessage = if (ModelProviderSettingsStore.hasApiKey(context, normalized))
                                    "已安全保存" else "接口已保存，请继续填写 API Key"
                            }.onFailure { saveMessage = it.message ?: "保存失败" }
                            delay(180)
                            saving = false
                        }
                    },
                    enabled = !saving,
                    contentPadding = ButtonDefaults.ButtonWithIconContentPadding
                ) {
                    if (saving) {
                        LoadingIndicator(Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                    }
                    Text("保存此接口")
                }
            }

            if (capability == AiCapability.EMBEDDING) {
                OutlinedButton(
                    onClick = {
                        saving = true
                        saveMessage = "正在测试向量接口…"

                        scope.launch {
                            val result =
                                ModelAiClient.createEmbedding(
                                    context = context,
                                    input = "Flowiki 向量接口测试"
                                )

                            result.onSuccess { vector ->
                                saveMessage =
                                    "连接成功，向量维度：${vector.size}"
                            }.onFailure { error ->
                                saveMessage =
                                    error.message ?: "向量接口测试失败"
                            }

                            saving = false
                        }
                    },
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("测试向量接口")
                }
            }

            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun SettingsGroupCard(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable
private fun GroupLabel(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun ProviderSelector(
    capability: AiCapability,
    activeConfig: AiEndpointConfig,
    onSelect: (ProviderPreset) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = activeConfig.providerName,
            onValueChange = {},
            readOnly = true,
            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
            label = { Text("选择厂商") },
            leadingIcon = {
                ProviderLogo(
                    providerId = activeConfig.providerId,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            shape = MaterialTheme.shapes.large,
            singleLine = true
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            ProviderCatalog.forCapability(capability)
                .filter { it.protocol == activeConfig.protocol }
                .forEach { preset ->
                    val selected = preset.id == activeConfig.providerId
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(preset.name)
                                if (preset.id.startsWith("custom")) {
                                    Text(
                                        "适用于未列出的任何兼容厂商",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        },
                        leadingIcon = {
                            ProviderLogo(
                                providerId = preset.id,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        trailingIcon = if (selected) {
                            {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = "已选择",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        } else null,
                        onClick = { expanded = false; onSelect(preset) }
                    )
                }
        }
    }
}

private val AiCapability.icon: ImageVector
    get() = when (this) {
        AiCapability.CHAT -> Icons.Filled.SmartToy
        AiCapability.IMAGE -> Icons.Filled.Image
        AiCapability.EMBEDDING -> Icons.Filled.Hub
    }

private fun isSecureEndpoint(value: String): Boolean = runCatching {
    val uri = URI(value.trim())
    uri.scheme.equals("https", ignoreCase = true) &&
        !uri.host.isNullOrBlank() &&
        uri.userInfo == null &&
        uri.fragment == null
}.getOrDefault(false)

private fun validate(config: AiEndpointConfig): String? = when {
    config.providerName.isBlank() -> "请填写厂商名称"
    !isSecureEndpoint(config.endpoint) -> "请填写有效的 HTTPS API 地址"
    config.model.isBlank() -> "请填写模型 ID"
    config.capability != AiCapability.CHAT && config.protocol != AiProtocol.OPENAI_COMPATIBLE ->
        "该能力需要 OpenAI 兼容接口"
    else -> null
}
