package dev.local.veil.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import dev.local.veil.core.ProxyConfig
import dev.local.veil.core.AppLanguage
import dev.local.veil.platform.VpnStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

internal enum class SheetPage { ACTIONS, DETAILS, QR }

internal class SheetAction(
    val icon: ImageVector,
    val title: String,
    val subtitle: String? = null,
    val destructive: Boolean = false,

    val confirmText: String? = null,
    val enabled: Boolean = true,
    val selected: Boolean? = null,
    val group: Int = 0,
    val onClick: () -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
internal class SheetController(
    private val scope: CoroutineScope,
    private val sheetState: SheetState,
    private val dismiss: () -> Unit,
    val navigate: (SheetPage) -> Unit,
) {

    fun close(after: () -> Unit = {}) {
        after()
        scope.launch {
            sheetState.hide()
            dismiss()
        }
    }

    fun closeThen(after: () -> Unit) {
        scope.launch {
            try {
                sheetState.hide()
            } finally {
                dismiss()
                after()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ActionsSheet(
    icon: ImageVector,
    title: String,
    subtitle: String,
    qrText: String?,
    qrCaption: String,
    onShareQr: (() -> Unit)?,
    details: (@Composable (reveal: Boolean) -> Unit)?,
    buildActions: (SheetController) -> List<SheetAction>,
    onDismiss: () -> Unit,
    onRename: ((String) -> Unit)? = null,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var page by remember { mutableStateOf(SheetPage.ACTIONS) }
    var reveal by remember { mutableStateOf(false) }
    var confirming by remember { mutableStateOf<SheetAction?>(null) }
    var renaming by remember { mutableStateOf(false) }
    var newName by remember(title) { mutableStateOf(title) }
    val seen = remember { mutableSetOf<Any>() }
    val controller = remember { SheetController(scope, sheetState, onDismiss) { page = it } }
    if (renaming) AlertDialog(
        onDismissRequest = { renaming = false },
        title = { Text(tr("Переименовать", "Rename")) },
        text = {
            OutlinedTextField(
                value = newName,
                onValueChange = { newName = it },
                label = { Text(tr("Название", "Name")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(enabled = newName.isNotBlank(), onClick = {
                onRename?.invoke(newName.trim())
                renaming = false
                controller.close()
            }) { Text(tr("Сохранить", "Save")) }
        },
        dismissButton = {
            TextButton(onClick = { renaming = false }) { Text(tr("Отмена", "Cancel")) }
        },
    )

    LaunchedEffect(page) {
        if (page != SheetPage.ACTIONS && sheetState.isVisible && sheetState.currentValue != SheetValue.Expanded) {
            delay(220)
            runCatching { sheetState.expand() }
        }
    }

    val blockUpwardPull = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset = if (available.y < 0f) Offset(0f, available.y) else Offset.Zero

            override suspend fun onPostFling(
                consumed: Velocity,
                available: Velocity,
            ): Velocity = if (available.y < 0f) Velocity(0f, available.y) else Velocity.Zero
        }
    }

    CompositionLocalProvider(LocalOverscrollFactory provides null) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp),
    ) {
        CompositionLocalProvider(LocalOverscrollFactory provides null) {
        Column(
            Modifier
                .fillMaxWidth()
                .nestedScroll(blockUpwardPull)
                .verticalScroll(rememberScrollState(), overscrollEffect = null)
                .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SheetHeader(icon = icon, title = title, subtitle = subtitle)

            val sheetSlide = remember { tween<androidx.compose.ui.unit.IntOffset>(durationMillis = 220, easing = FastOutSlowInEasing) }
            val sheetFade = remember { tween<Float>(durationMillis = 180, easing = FastOutSlowInEasing) }
            AnimatedContent(
                targetState = page,
                transitionSpec = {
                    val contentTransform = if (targetState.ordinal > initialState.ordinal) {
                        (slideInHorizontally(sheetSlide) { it / 4 } + fadeIn(sheetFade)) togetherWith
                            (slideOutHorizontally(sheetSlide) { -it / 4 } + fadeOut(sheetFade))
                    } else {
                        (slideInHorizontally(sheetSlide) { -it / 4 } + fadeIn(sheetFade)) togetherWith
                            (slideOutHorizontally(sheetSlide) { it / 4 } + fadeOut(sheetFade))
                    }
                    contentTransform using SizeTransform(clip = false) { _, _ ->
                        tween(durationMillis = 220, easing = FastOutSlowInEasing)
                    }
                },
                label = "sheet-page",
            ) { current ->
                when (current) {
                    SheetPage.ACTIONS -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        val actions = buildList {
                            if (onRename != null) add(SheetAction(AppIcons.Edit, tr("Переименовать", "Rename")) {
                                newName = title
                                renaming = true
                            })
                            addAll(buildActions(controller))
                        }
                        val grouped = actions.groupBy { it.group }.values.toList()
                        Column(
                            modifier = if (actions.any { it.selected != null }) Modifier.selectableGroup() else Modifier,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            grouped.forEach { items ->
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    items.forEachIndexed { index, action ->
                                        ActionTile(
                                            action = action,
                                            index = index,
                                            last = items.lastIndex,
                                            seen = seen,
                                            onClick = {
                                                if (action.confirmText != null) confirming = action else action.onClick()
                                            },
                                        )
                                    }
                                }
                            }
                        }
                        AnimatedVisibility(
                            visible = confirming != null,
                            enter = expandVertically(MaterialTheme.motionScheme.fastSpatialSpec()) + fadeIn(sheetFade),
                            exit = shrinkVertically(MaterialTheme.motionScheme.fastSpatialSpec()) + fadeOut(sheetFade),
                        ) {
                            val pending = confirming
                            Surface(
                                shape = RoundedCornerShape(24.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    Modifier.fillMaxWidth().padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Text(
                                        pending?.confirmText.orEmpty(),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        FilledTonalButton(
                                            onClick = { confirming = null },
                                            shapes = ButtonDefaults.shapes(),
                                            colors = ButtonDefaults.filledTonalButtonColors(
                                                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                                contentColor = MaterialTheme.colorScheme.onSurface,
                                            ),
                                            modifier = Modifier.weight(1f).height(46.dp),
                                        ) {
                                            Text(tr("Отмена", "Cancel"), fontWeight = FontWeight.SemiBold)
                                        }
                                        Button(
                                            onClick = { pending?.onClick(); confirming = null },
                                            shapes = ButtonDefaults.shapes(),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = MaterialTheme.colorScheme.error,
                                                contentColor = MaterialTheme.colorScheme.onError,
                                            ),
                                            modifier = Modifier.weight(1f).height(46.dp),
                                        ) {
                                            AppIcon(AppIcons.Trash, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.size(6.dp))
                                            Text(tr("Удалить", "Delete"), fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    SheetPage.DETAILS -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        PageBar(title = tr("Подробности", "Details"), onBack = { page = SheetPage.ACTIONS }) {
                            TextButton(modifier = Modifier.tvFocusRing(CircleShape), onClick = { reveal = !reveal }) {
                                AppIcon(
                                    if (reveal) AppIcons.EyeOff else AppIcons.Eye,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.size(6.dp))
                                Text(if (reveal) tr("Скрыть ключи", "Hide keys") else tr("Показать ключи", "Show keys"))
                            }
                        }
                        val detailScroll = rememberScrollState()
                        Column(
                            Modifier
                                .heightIn(max = if (LocalTvMode.current) 300.dp else 460.dp)
                                .tvKeyScroll(detailScroll)
                                .verticalScroll(detailScroll),
                        ) {
                            details?.invoke(reveal)
                        }
                    }

                    SheetPage.QR -> {
                        val clipboard = LocalClipboardManager.current
                        val haptic = LocalHapticFeedback.current
                        var copied by remember(qrText) { mutableStateOf(false) }
                        val protocolBadge = remember(qrText) {
                            val raw = qrText?.substringBefore("://")?.trim().orEmpty()
                            when (raw.lowercase()) {
                                "vless", "vmess", "trojan", "ss", "hysteria2", "hy2", "tuic", "anytls", "wireguard", "wg" -> raw.uppercase()
                                "http", "https" -> "SUBSCRIPTION"
                                else -> null
                            }
                        }

                        LaunchedEffect(copied) {
                            if (copied) {
                                delay(1500)
                                copied = false
                            }
                        }

                        Column(
                            Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            PageBar(title = tr("QR-код", "QR code"), onBack = { page = SheetPage.ACTIONS }) {}

                            if (qrText != null) {
                                QrCode(
                                    text = qrText,
                                    side = 244.dp,
                                    badge = protocolBadge,
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    FilledTonalButton(
                                        onClick = {
                                            clipboard.setText(AnnotatedString(qrText))
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            copied = true
                                        },
                                        shapes = ButtonDefaults.shapes(),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        AnimatedContent(
                                            targetState = copied,
                                            label = "qr-copy",
                                        ) { isCopied ->
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                AppIcon(
                                                    if (isCopied) AppIcons.Check else AppIcons.Copy,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                                Text(
                                                    if (isCopied) tr("Скопировано", "Copied") else tr("Копировать", "Copy"),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }

                                    if (onShareQr != null) {
                                        Button(
                                            onClick = onShareQr,
                                            shapes = ButtonDefaults.shapes(),
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            AppIcon(AppIcons.Share, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.size(6.dp))
                                            Text(
                                                tr("Поделиться", "Share"),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = qrText,
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    )
                                }
                            }

                            Text(
                                qrCaption,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 12.dp),
                            )
                        }
                    }
                }
            }
        }
        }
    }
    }
}

@Composable
private fun SheetHeader(icon: ImageVector, title: String, subtitle: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        CookieBadge(diameter = 56.dp, color = MaterialTheme.colorScheme.primaryContainer) {
            AppIcon(icon, tint = MaterialTheme.colorScheme.onPrimaryContainer)
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PageBar(title: String, onBack: () -> Unit, actions: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(modifier = Modifier.tvFocusRing(CircleShape), onClick = onBack) {
            AppIcon(AppIcons.ArrowLeft, contentDescription = tr("Назад", "Back"))
        }
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        actions()
    }
}

@Composable
private fun ActionTile(
    action: SheetAction,
    index: Int,
    last: Int,
    seen: MutableSet<Any>,
    onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val scale = pressScale(source, 0.97f)
    val top = if (index == 0) 28.dp else 10.dp
    val bottom = if (index == last) 28.dp else 10.dp
    val container = if (action.destructive) {
        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
    } else if (action.selected == true) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val content = if (action.destructive) {
        MaterialTheme.colorScheme.onErrorContainer
    } else if (action.selected == true) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Surface(
        onClick = onClick,
        enabled = action.enabled,
        interactionSource = source,
        shape = RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom),
        color = container,
        contentColor = content,
        modifier = Modifier
            .fillMaxWidth()
            .then(action.selected?.let { isSelected ->
                Modifier.semantics {
                    selected = isSelected
                    role = Role.RadioButton
                }
            } ?: Modifier)
            .tvFocusRing(RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom))
            .graphicsLayer { scaleX = scale; scaleY = scale },
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            AppIcon(action.icon)
            Column(Modifier.weight(1f)) {
                Text(action.title, style = MaterialTheme.typography.titleMedium)
                if (action.subtitle != null) {
                    Text(
                        action.subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = content.copy(alpha = 0.7f),
                    )
                }
            }
            if (action.selected == true) {
                AppIcon(AppIcons.Check)
            }
        }
    }
}

internal fun languageTitle(language: AppLanguage): String =
    if (language == AppLanguage.SYSTEM) tr("Системный", "System") else language.nativeLabel

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun LanguageActionsSheet(
    selectedLanguage: AppLanguage,
    onSelect: (AppLanguage) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val entries = remember { AppLanguage.entries }
    var closing by remember { mutableStateOf(false) }

    fun dismissSmooth(after: () -> Unit = {}) {
        if (closing) return
        closing = true
        scope.launch {
            try {
                sheetState.hide()
            } finally {
                onDismiss()
                after()
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = { if (!closing) onDismiss() },
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AccentIcon(AppIcons.Global, Accent.PRIMARY, size = 44.dp)
                Column(Modifier.weight(1f)) {
                    Text(
                        tr("Язык", "Language"),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        tr("Язык интерфейса", "Interface language"),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { dismissSmooth() }, shapes = IconButtonDefaults.shapes()) {
                    AppIcon(AppIcons.Close, contentDescription = tr("Закрыть", "Close"), modifier = Modifier.size(20.dp))
                }
            }

            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                entries.forEachIndexed { index, language ->
                    val isSelected = language == selectedLanguage
                    val top = if (index == 0) 26.dp else 6.dp
                    val bottom = if (index == entries.lastIndex) 26.dp else 6.dp
                    val shape = RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
                    Surface(
                        onClick = { dismissSmooth { onSelect(language) } },
                        shape = shape,
                        color = if (isSelected) scheme.primaryContainer else scheme.surfaceContainerHigh,
                        contentColor = if (isSelected) scheme.onPrimaryContainer else scheme.onSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics {
                                selected = isSelected
                                role = Role.RadioButton
                            },
                    ) {
                        Row(
                            Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            AppIcon(
                                if (language == AppLanguage.SYSTEM) AppIcons.Devices else AppIcons.Global,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                languageTitle(language),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.weight(1f),
                            )
                            if (isSelected) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CachedMaterialShapes.Cookie9Sided)
                                        .background(scheme.primary),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    AppIcon(AppIcons.Check, tint = scheme.onPrimary, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ServerActionsSheet(
    state: VeilState,
    status: VpnStatus,
    server: ProxyConfig,
    onDismiss: () -> Unit,
    onStartSelect: (() -> Unit)? = null,
) {
    val clipboard = LocalClipboardManager.current
    val link = remember(server) { state.linkFor(server) }
    var editingConfig by remember { mutableStateOf(false) }

    var sheetGone by remember { mutableStateOf(false) }
    LaunchedEffect(sheetGone, editingConfig) {
        if (sheetGone && !editingConfig) onDismiss()
    }
    val ping = state.ping.pings[server.id]
    val endpoint = if (server.balanced > 1) {
        tr("авто из ${server.balanced} транспортов", "auto from ${server.balanced} transports")
    } else {
        server.endpoint
    }

    if (!sheetGone) ActionsSheet(
        icon = AppIcons.Server,
        title = state.displayName(server),
        subtitle = if (server.isPlaceholder) {
            tr("Информационная запись", "Info entry")
        } else buildString {
            append(server.proto.wire.uppercase()).append(" · ").append(endpoint)
            if (ping != null) append(" · ").append(ping).append(tr(" мс", " ms"))
        },
        qrText = if (server.isPlaceholder) null else link,
        qrCaption = tr("Ссылка содержит ключи доступа — показывайте её только своим устройствам.", "The link contains access keys — only show it to your own devices."),
        onShareQr = if (server.isPlaceholder) null else link?.let { { state.share(it) } },
        details = { reveal -> ServerDetails(server, reveal, state.tools.detectedCountries[server.id]) },
        buildActions = { sheet ->
            val isFavorite = state.annotationFor(server.id).pinned
            buildList {
                if (!server.isPlaceholder) {
                    add(
                        SheetAction(
                            icon = if (isFavorite) AppIcons.Favorite else AppIcons.NotFavorite,
                            title = if (isFavorite) tr("Убрать из избранного", "Remove from favorites") else tr("В избранное", "Add to favorites"),
                            selected = if (isFavorite) true else null,
                            group = 0,
                        ) {
                            sheet.close { state.toggleFavorite(server.id) }
                        },
                    )
                }
                add(SheetAction(AppIcons.Eye, tr("Посмотреть", "View"), tr("Параметры узла", "Server details"), group = 0) {
                    sheet.navigate(SheetPage.DETAILS)
                })
                if (server.source == null && onStartSelect != null) {
                    add(
                        SheetAction(
                            icon = AppIcons.Check,
                            title = tr("Выбрать несколько", "Select multiple"),
                            subtitle = tr("Отметить серверы для удаления", "Pick servers to delete"),
                            group = 0,
                        ) {
                            sheet.close { onStartSelect() }
                        },
                    )
                }
                if (!server.isPlaceholder) {
                    val serverPinging = server.id in state.ping.pingingIds
                    add(
                        SheetAction(
                            icon = if (serverPinging) AppIcons.Close else AppIcons.Stopwatch,
                            title = if (serverPinging) tr("Остановить пинг", "Stop ping") else tr("Проверить пинг", "Test ping"),
                            enabled = serverPinging || !state.ping.pinging,
                            group = 1,
                        ) {
                            sheet.close {
                                if (serverPinging) state.ping.cancelPing() else state.ping.pingOne(server)
                            }
                        },
                    )
                    if (state.coreAvailable) {
                        add(SheetAction(AppIcons.Bolt, tr("Тест скорости", "Speedtest"), group = 1) {
                            sheet.close { state.tools.startSpeedtest(server) }
                        })
                        add(SheetAction(AppIcons.Global, tr("Проверить сервисы", "Check services"), "ChatGPT · Claude · Gemini", group = 1) {
                            sheet.close { state.tools.checkServices(server) }
                        })
                    }
                    val isChainEntry = state.settings.chainServerId == server.id
                    add(
                        SheetAction(
                            icon = AppIcons.Routing,
                            title = if (isChainEntry) tr("Убрать из входа цепочки", "Remove as chain entry") else tr("Вход для цепочки", "Use as chain entry"),
                            subtitle = if (isChainEntry) tr("Первый хоп", "First hop") else null,
                            selected = if (isChainEntry) true else null,
                            group = 1,
                        ) {
                            sheet.close {
                                state.saveSettings(state.settings.copy(chainServerId = if (isChainEntry) null else server.id))
                            }
                        },
                    )

                    add(
                        SheetAction(
                            icon = AppIcons.Document,
                            title = tr("Конфигурация", "Configuration"),
                            subtitle = if (server.source == null) {
                                tr("JSON или ссылка", "JSON or link")
                            } else {
                                tr("Только просмотр", "Read-only")
                            },
                            group = 2,
                        ) { sheet.close { editingConfig = true } },
                    )
                    if (server.source != null) {
                        add(
                            SheetAction(
                                icon = AppIcons.Edit,
                                title = tr("Дублировать во «Вручную»", "Duplicate into Manual"),
                                group = 2,
                            ) { sheet.close { state.duplicateToManual(server) } },
                        )
                    }
                    if (link != null) {
                        add(SheetAction(AppIcons.Qr, tr("QR-код", "QR code"), group = 2) {
                            sheet.navigate(SheetPage.QR)
                        })
                        add(SheetAction(AppIcons.Copy, tr("Копировать ссылку", "Copy link"), group = 2) {
                            sheet.close {
                                clipboard.setText(AnnotatedString(link))
                                state.showBulletin(tr("Ссылка скопирована", "Link copied"), BulletinKind.SUCCESS)
                            }
                        })
                    }
                }
                if (server.source == null) {
                    add(
                        SheetAction(
                            icon = AppIcons.Trash,
                            title = tr("Удалить", "Delete"),
                            destructive = true,
                            confirmText = tr("Удалить «${server.name}»? Это нельзя отменить.", "Delete “${server.name}”? This cannot be undone."),
                            group = 3,
                        ) { sheet.close { state.removeServer(server.id) } },
                    )
                }
            }
        },
        onDismiss = { sheetGone = true },
        onRename = { name ->
            state.saveAnnotation(server.id, state.annotationFor(server.id).copy(nameOverride = name))
        },
    )

    if (editingConfig) {
        NodeEditorDialog(
            state = state,
            server = server,
            editable = server.source == null,
            onDismiss = { editingConfig = false },
        )
    }
}

@Composable
private fun ServerDetails(server: ProxyConfig, reveal: Boolean, detectedCountry: String? = null) {
    val rows = buildList {
        add(Triple(tr("Протокол", "Protocol"), server.proto.wire.uppercase(), false))
        add(Triple(tr("Адрес", "Address"), server.endpoint, false))
        detectedCountry?.takeIf { it.isNotBlank() }?.let { add(Triple(tr("Страна выхода", "Exit country"), it, false)) }
        if (server.balanced > 1) add(Triple(tr("Транспортов", "Transports"), tr("${server.balanced} (балансировщик)", "${server.balanced} (balancer)"), false))
        add(Triple(tr("Транспорт", "Transport"), server.network.wire, false))
        add(Triple(tr("Защита", "Security"), server.security.wire, false))
        server.socksVersion?.let { add(Triple("SOCKS", "v$it", false)) }
        server.sni?.let { add(Triple("SNI", it, false)) }
        server.fingerprint?.let { add(Triple("Fingerprint", it, false)) }
        server.alpn?.takeIf { it.isNotEmpty() }?.let { add(Triple("ALPN", it.joinToString(", "), false)) }
        server.pinnedCertSha256?.let { add(Triple("Pinned SHA-256", it, false)) }
        server.verifyPeerCertByName?.let { add(Triple("Cert name", it, false)) }
        server.flow?.let { add(Triple("Flow", it, false)) }
        server.path?.let { add(Triple("Path", it, false)) }
        server.host?.let { add(Triple("Host", it, false)) }
        server.headerType?.let { add(Triple("Header type", it, false)) }
        server.wsEarlyData?.let { add(Triple("WS Early Data", it.toString(), false)) }
        server.serviceName?.let { add(Triple("Service name", it, false)) }
        server.xhttpMode?.let { add(Triple("XHTTP mode", it, false)) }
        server.portHopping?.let { add(Triple("Port hopping", it, false)) }
        server.hopInterval?.let { add(Triple("Hop interval", it, false)) }
        server.plugin?.let { add(Triple("Plugin", it, false)) }
        server.finalmask?.let { add(Triple("Finalmask", it, false)) }
        server.publicKey?.let { add(Triple("Public key", it, false)) }
        server.mldsa65Verify?.let { add(Triple("ML-DSA-65", it, false)) }
        server.shortId?.let { add(Triple("Short ID", it, false)) }
        server.username?.let { add(Triple(tr("Логин", "Username"), it, false)) }
        server.uuid?.let { add(Triple("UUID", it, true)) }
        server.password?.let { add(Triple(tr("Пароль", "Password"), it, true)) }
        server.privateKey?.let { add(Triple(tr("Приватный ключ", "Private key"), it, true)) }
        server.presharedKey?.let { add(Triple("Preshared key", it, true)) }
        server.source?.let { add(Triple(tr("Подписка", "Subscription"), it.substringAfter("://").substringBefore('/'), false)) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        rows.forEachIndexed { index, (label, value, secret) ->
            val top = if (index == 0) 28.dp else 10.dp
            val bottom = if (index == rows.lastIndex) 28.dp else 10.dp
            Surface(
                shape = RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(0.4f),
                    )
                    Text(
                        text = if (secret && !reveal) "••••••••" else value,
                        style = MaterialTheme.typography.bodyMedium,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.weight(0.6f),
                    )
                }
            }
        }

        server.rawConfigJson?.let { raw ->
            Spacer(Modifier.size(8.dp))
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(tr("Конфиг из подписки", "Config from subscription"), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = if (reveal) prettyJson(raw) else tr("Скрыт: в нём ключи. Нажмите «Показать ключи».", "Hidden: it contains keys. Tap “Show keys”."),
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = if (reveal) FontFamily.Monospace else FontFamily.Default,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private fun prettyJson(raw: String): String = runCatching {
    val pretty = Json { prettyPrint = true }
    pretty.encodeToString(JsonElement.serializer(), Json.parseToJsonElement(raw))
}.getOrDefault(raw)

@Composable
fun SubscriptionActionsSheet(
    state: VeilState,
    title: String,
    source: String?,
    servers: List<ProxyConfig>,
    collapsed: Boolean,
    onToggleCollapse: () -> Unit,
    onDismiss: () -> Unit,
    onOpenSettings: (() -> Unit)? = null,
    onStartSelect: (() -> Unit)? = null,
) {
    val clipboard = LocalClipboardManager.current
    val pingableServers = remember(servers) { servers.filterNot { it.isPlaceholder } }
    val groupPinging = pingableServers.any { it.id in state.ping.pingingIds }

    ActionsSheet(
        icon = AppIcons.Cloud,
        title = title,
        subtitle = if (source == null) tr("${servers.size} серверов, добавлены вручную", "${servers.size} servers, added manually") else tr("${servers.size} серверов", "${servers.size} servers"),
        qrText = source,
        qrCaption = tr("Ссылка подписки даёт доступ ко всем серверам — показывайте её только своим устройствам. ", "The subscription link grants access to all servers — only show it to your own devices. ") +
            tr("На приставке откройте «Принять с другого устройства» и отсканируйте код в Veil на телефоне.", "On the TV box open “Receive from another device” and scan the code in Veil on your phone."),
        onShareQr = source?.let { { state.share(it) } },
        details = null,
        buildActions = { sheet ->
            buildList {
                if (pingableServers.isNotEmpty()) {
                    add(
                        SheetAction(
                            icon = if (groupPinging) AppIcons.Close else AppIcons.Stopwatch,
                            title = if (groupPinging) tr("Остановить пинг", "Stop ping") else tr("Проверить пинг", "Test ping"),
                            enabled = groupPinging || !state.ping.pinging,
                            group = 0,
                        ) {
                            sheet.close {
                                if (groupPinging) state.ping.cancelPing() else state.ping.pingSource(source)
                            }
                        },
                    )
                }
                if (source != null) {
                    add(SheetAction(AppIcons.Refresh, tr("Обновить подписку", "Refresh subscription"), group = 0) {
                        sheet.close {
                            state.subscriptions.firstOrNull { it.url == source }?.let(state::refreshSubscription)
                        }
                    })
                }
                if (onOpenSettings != null) {
                    add(
                        SheetAction(
                            icon = AppIcons.Tuning,
                            title = tr("Параметры источника", "Source settings"),
                            subtitle = if (source != null) {
                                tr("Автообновление, HWID, User-Agent, автогруппа", "Auto-update, HWID, User-Agent, auto-group")
                            } else null,
                            group = 0,
                        ) {
                            sheet.closeThen { onOpenSettings() }
                        },
                    )
                }

                if (source == null && servers.isNotEmpty()) {
                    if (onStartSelect != null) {
                        add(
                            SheetAction(
                                icon = AppIcons.Check,
                                title = tr("Выбрать несколько", "Select multiple"),
                                subtitle = tr("Отметить нужные серверы для удаления", "Pick servers to delete"),
                                group = 1,
                            ) {
                                sheet.close { onStartSelect() }
                            },
                        )
                    }
                    add(
                        SheetAction(
                            icon = AppIcons.Trash,
                            title = tr("Удалить все вручную", "Delete all manual"),
                            subtitle = tr("Очистить все серверы, добавленные вручную", "Clear all manually added servers"),
                            destructive = true,
                            confirmText = tr("Удалить все серверы во «Вручную» (${servers.size})?", "Delete all ${servers.size} manual servers?"),
                            group = 2,
                        ) {
                            sheet.close {
                                state.removeServers(servers.map { it.id }.toSet())
                            }
                        },
                    )
                }

                if (source != null) {
                    add(SheetAction(AppIcons.Qr, tr("QR-код подписки", "Subscription QR code"), tr("Перенести на приставку или телефон", "Transfer to TV box or phone"), group = 1) {
                        sheet.navigate(SheetPage.QR)
                    })
                    add(SheetAction(AppIcons.Copy, tr("Копировать ссылку", "Copy link"), group = 1) {
                        sheet.close {
                            clipboard.setText(AnnotatedString(source))
                            state.showBulletin(tr("Ссылка скопирована", "Link copied"), BulletinKind.SUCCESS)
                        }
                    })
                    add(
                        SheetAction(
                            icon = AppIcons.Trash,
                            title = tr("Удалить подписку", "Delete subscription"),
                            subtitle = tr("Вместе со всеми её серверами", "Along with all its servers"),
                            destructive = true,
                            confirmText = tr("Удалить подписку «$title» и ${servers.size} серверов?", "Delete subscription “$title” and ${servers.size} servers?"),
                            group = 2,
                        ) {
                            sheet.close {
                                state.subscriptions.firstOrNull { it.url == source }?.let(state::removeSubscription)
                            }
                        },
                    )
                }
            }
        },
        onDismiss = onDismiss,
        onRename = if (source == null) null else { name ->
            state.updateSubscription(source) { it.copy(name = name) }
        },
    )
}
