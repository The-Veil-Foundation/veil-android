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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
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
import androidx.compose.ui.unit.dp
import dev.local.veil.core.AppLanguage
import dev.local.veil.core.ProxyConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

internal enum class SheetPage { ACTIONS, DETAILS, QR, RENAME }

internal class SheetAction(
    val icon: ImageVector,
    val title: String,
    val subtitle: String? = null,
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
    var newName by remember(title) { mutableStateOf(title) }
    val controller = remember { SheetController(scope, sheetState, onDismiss) { page = it } }

    LaunchedEffect(page) {
        if (page != SheetPage.ACTIONS && sheetState.isVisible && sheetState.currentValue != SheetValue.Expanded) {
            delay(220)
            runCatching { sheetState.expand() }
        }
    }

    val blockUpwardPull = rememberNoUpwardPullNestedScroll()

    CompositionLocalProvider(LocalOverscrollFactory provides null) {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = sheetState,
            shape = RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .nestedScroll(blockUpwardPull)
                    .imePadding()
                    .verticalScroll(rememberScrollState(), overscrollEffect = null)
                    .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                ActionsSheetHeader(icon = icon, title = title, subtitle = subtitle)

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
                                if (onRename != null) {
                                    add(
                                        SheetAction(AppIcons.Edit, tr("Переименовать", "Rename")) {
                                            newName = title
                                            page = SheetPage.RENAME
                                        },
                                    )
                                }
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

                        SheetPage.RENAME -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            PageBar(title = tr("Переименовать", "Rename"), onBack = { page = SheetPage.ACTIONS }) {}
                            OutlinedTextField(
                                value = newName,
                                onValueChange = { newName = it },
                                label = { Text(tr("Название", "Name")) },
                                singleLine = true,
                                colors = veilFieldColors(),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Button(
                                onClick = {
                                    onRename?.invoke(newName.trim())
                                    controller.close()
                                },
                                enabled = newName.isNotBlank(),
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                            ) {
                                Text(tr("Сохранить", "Save"), fontWeight = FontWeight.SemiBold)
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
                            val subBadgeLabel = tr("Подписка", "Subscription")
                            val protocolBadge = remember(qrText, subBadgeLabel) {
                                when (qrText?.substringBefore("://")?.trim()?.lowercase().orEmpty()) {
                                    "vless" -> "VLESS"
                                    "vmess" -> "VMess"
                                    "trojan" -> "Trojan"
                                    "ss" -> "Shadowsocks"
                                    "hysteria2", "hy2" -> "Hysteria2"
                                    "tuic" -> "TUIC"
                                    "anytls" -> "AnyTLS"
                                    "wireguard", "wg" -> "WireGuard"
                                    "http", "https" -> subBadgeLabel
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

@Composable
private fun ActionsSheetHeader(icon: ImageVector, title: String, subtitle: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        CookieBadge(diameter = 52.dp, color = MaterialTheme.colorScheme.primaryContainer) {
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
            if (subtitle.isNotBlank()) {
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
    onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val scale = pressScale(source, 0.97f)
    val top = if (index == 0) 28.dp else 10.dp
    val bottom = if (index == last) 28.dp else 10.dp
    val container = if (action.selected == true) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val content = if (action.selected == true) {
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
            .then(
                action.selected?.let { isSelected ->
                    Modifier.semantics {
                        selected = isSelected
                        role = Role.RadioButton
                    }
                } ?: Modifier,
            )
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

@Composable
internal fun LanguageActionsSheet(
    selectedLanguage: AppLanguage,
    onSelect: (AppLanguage) -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val entries = remember { AppLanguage.entries }

    VeilBottomSheet(onDismiss = onDismiss) { dismissSmooth ->
        SheetHeader(
            title = tr("Язык", "Language"),
            icon = AppIcons.Global,
            onClose = { dismissSmooth {} },
        )

        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .heightIn(max = 460.dp)
                .verticalScroll(rememberScrollState(), overscrollEffect = null)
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
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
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
    val displayName = state.displayName(server)
    val ping = state.ping.pings[server.id]
    val endpoint = if (server.balanced > 1) {
        tr("авто из ${server.balanced} транспортов", "auto from ${server.balanced} transports")
    } else {
        server.endpoint
    }

    if (!sheetGone) ActionsSheet(
        icon = AppIcons.Server,
        title = displayName,
        subtitle = if (server.isPlaceholder) {
            tr("Информационная запись", "Info entry")
        } else buildString {
            append(server.proto.displayName).append(" — ").append(endpoint)
            if (ping != null) append(", ").append(tr("$ping мс", "$ping ms"))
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
                add(
                    SheetAction(AppIcons.Eye, tr("Параметры сервера", "Server details"), group = 0) {
                        sheet.navigate(SheetPage.DETAILS)
                    },
                )
                if (server.source == null && onStartSelect != null) {
                    add(
                        SheetAction(
                            icon = AppIcons.Check,
                            title = tr("Выбрать несколько", "Select multiple"),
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
                        add(
                            SheetAction(AppIcons.Bolt, tr("Тест скорости", "Speedtest"), group = 1) {
                                sheet.close { state.tools.startSpeedtest(server) }
                            },
                        )
                        add(
                            SheetAction(AppIcons.Global, tr("Проверить сервисы", "Check services"), "ChatGPT, Claude, Gemini", group = 1) {
                                sheet.close { state.tools.checkServices(server) }
                            },
                        )
                    }
                    val isChainEntry = state.settings.chainServerId == server.id
                    add(
                        SheetAction(
                            icon = AppIcons.Routing,
                            title = if (isChainEntry) tr("Убрать из входа цепочки", "Remove as chain entry") else tr("Вход для цепочки", "Use as chain entry"),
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
                        ) { sheet.closeThen { editingConfig = true } },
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
                        add(
                            SheetAction(AppIcons.Qr, tr("QR-код", "QR code"), group = 2) {
                                sheet.navigate(SheetPage.QR)
                            },
                        )
                        add(
                            SheetAction(AppIcons.Copy, tr("Копировать ссылку", "Copy link"), group = 2) {
                                sheet.close {
                                    clipboard.setText(AnnotatedString(link))
                                    state.showBulletin(tr("Ссылка скопирована", "Link copied"), BulletinKind.SUCCESS)
                                }
                            },
                        )
                    }
                }
                if (server.source == null) {
                    add(
                        SheetAction(
                            icon = AppIcons.Trash,
                            title = tr("Удалить", "Delete"),
                            confirmText = tr("Удалить «$displayName»? Это нельзя отменить.", "Delete “$displayName”? This cannot be undone."),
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

private data class DetailRow(
    val label: String,
    val value: String,
    val secret: Boolean = false,
    val mono: Boolean = true,
)

@Composable
private fun ServerDetails(server: ProxyConfig, reveal: Boolean, detectedCountry: String? = null) {
    val rows = buildList {
        add(DetailRow(tr("Протокол", "Protocol"), server.proto.displayName, mono = false))
        add(DetailRow(tr("Адрес", "Address"), server.endpoint))
        detectedCountry?.takeIf { it.isNotBlank() }?.let {
            add(DetailRow(tr("Страна выхода", "Exit country"), it, mono = false))
        }
        if (server.balanced > 1) {
            add(DetailRow(tr("Транспортов", "Transports"), tr("${server.balanced} (балансировщик)", "${server.balanced} (balancer)"), mono = false))
        }
        add(DetailRow(tr("Транспорт", "Transport"), server.network.wire))
        add(DetailRow(tr("Защита", "Security"), server.security.wire))
        server.socksVersion?.let { add(DetailRow("SOCKS", "v$it")) }
        server.sni?.let { add(DetailRow("SNI", it)) }
        server.fingerprint?.let { add(DetailRow("Fingerprint", it)) }
        server.alpn?.takeIf { it.isNotEmpty() }?.let { add(DetailRow("ALPN", it.joinToString(", "))) }
        server.pinnedCertSha256?.let { add(DetailRow(tr("SHA-256 сертификата", "Pinned SHA-256"), it)) }
        server.verifyPeerCertByName?.let { add(DetailRow(tr("Имя сертификата", "Cert name"), it)) }
        server.flow?.let { add(DetailRow("Flow", it)) }
        server.path?.let { add(DetailRow(tr("Путь", "Path"), it)) }
        server.host?.let { add(DetailRow(tr("Хост", "Host"), it)) }
        server.headerType?.let { add(DetailRow(tr("Тип заголовка", "Header type"), it)) }
        server.wsEarlyData?.let { add(DetailRow("WS Early Data", it.toString())) }
        server.serviceName?.let { add(DetailRow(tr("Имя сервиса", "Service name"), it)) }
        server.xhttpMode?.let { add(DetailRow("XHTTP", it)) }
        server.portHopping?.let { add(DetailRow(tr("Прыжки портов", "Port hopping"), it)) }
        server.hopInterval?.let { add(DetailRow(tr("Интервал прыжков", "Hop interval"), it)) }
        server.plugin?.let { add(DetailRow(tr("Плагин", "Plugin"), it)) }
        server.finalmask?.let { add(DetailRow("Finalmask", it)) }
        server.publicKey?.let { add(DetailRow(tr("Публичный ключ", "Public key"), it)) }
        server.mldsa65Verify?.let { add(DetailRow("ML-DSA-65", it)) }
        server.shortId?.let { add(DetailRow("Short ID", it)) }
        server.username?.let { add(DetailRow(tr("Логин", "Username"), it)) }
        server.uuid?.let { add(DetailRow("UUID", it, secret = true)) }
        server.password?.let { add(DetailRow(tr("Пароль", "Password"), it, secret = true)) }
        server.privateKey?.let { add(DetailRow(tr("Приватный ключ", "Private key"), it, secret = true)) }
        server.presharedKey?.let { add(DetailRow(tr("Общий ключ", "Preshared key"), it, secret = true)) }
        server.source?.let { add(DetailRow(tr("Подписка", "Subscription"), it.substringAfter("://").substringBefore('/'))) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        rows.forEachIndexed { index, row ->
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
                        row.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(0.4f),
                    )
                    Text(
                        text = if (row.secret && !reveal) "••••••••" else row.value,
                        style = MaterialTheme.typography.bodyMedium,
                        fontFamily = if (row.mono) FontFamily.Monospace else FontFamily.Default,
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
        subtitle = formatServerCount(servers.size),
        qrText = source,
        qrCaption = tr(
            "Ссылка подписки даёт доступ ко всем серверам — показывайте её только своим устройствам.",
            "The subscription link grants access to all servers — only show it to your own devices.",
        ),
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
                    add(
                        SheetAction(AppIcons.Refresh, tr("Обновить подписку", "Refresh subscription"), group = 0) {
                            sheet.close {
                                state.subscriptions.firstOrNull { it.url == source }?.let(state::refreshSubscription)
                            }
                        },
                    )
                }
                if (onOpenSettings != null) {
                    add(
                        SheetAction(
                            icon = AppIcons.Tuning,
                            title = tr("Параметры источника", "Source settings"),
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
                            confirmText = tr(
                                "Удалить все серверы во «Вручную» (${servers.size})?",
                                "Delete all ${servers.size} manual servers?",
                            ),
                            group = 2,
                        ) {
                            sheet.close {
                                state.removeServers(servers.map { it.id }.toSet())
                            }
                        },
                    )
                }

                if (source != null) {
                    add(
                        SheetAction(AppIcons.Qr, tr("QR-код подписки", "Subscription QR code"), group = 1) {
                            sheet.navigate(SheetPage.QR)
                        },
                    )
                    add(
                        SheetAction(AppIcons.Copy, tr("Копировать ссылку", "Copy link"), group = 1) {
                            sheet.close {
                                clipboard.setText(AnnotatedString(source))
                                state.showBulletin(tr("Ссылка скопирована", "Link copied"), BulletinKind.SUCCESS)
                            }
                        },
                    )
                    add(
                        SheetAction(
                            icon = AppIcons.Trash,
                            title = tr("Удалить подписку", "Delete subscription"),
                            confirmText = tr(
                                "Удалить подписку «$title» и ${formatServerCount(servers.size)}?",
                                "Delete subscription “$title” and ${formatServerCount(servers.size)}?",
                            ),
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
