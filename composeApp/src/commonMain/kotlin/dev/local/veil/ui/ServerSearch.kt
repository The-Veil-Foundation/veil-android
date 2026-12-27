package dev.local.veil.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.local.veil.core.AddInput
import dev.local.veil.core.Pairing
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun EmptyServers(
    state: VeilState,
    onAdd: () -> Unit,
    onOpenReceive: () -> Unit,
    onOpenSpoofer: () -> Unit = {},
    onScanQr: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    tv: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val primaryFocus = remember { FocusRequester() }
    if (tv) {
        LaunchedEffect(Unit) { runCatching { primaryFocus.requestFocus() } }
    }

    var input by remember { mutableStateOf("") }
    var sendHwid by remember(state.settings.sendHwid) { mutableStateOf(state.settings.sendHwid) }
    var separateHwid by remember { mutableStateOf(true) }
    var working by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val pairing = remember(input) { Pairing.parse(input) != null }
    val kind = remember(input) { if (pairing) AddInput.Kind.Empty else AddInput.classify(input) }
    val canSubmit = !working && (pairing || kind is AddInput.Kind.Subscription || kind is AddInput.Kind.Servers)

    fun submitText(
        raw: String,
        suggestedName: String = "",
        sendHwidChoice: Boolean? = null,
        useSeparateHwid: Boolean = false,
    ) {
        val clean = raw.trim()
        if (clean.isEmpty() || working) return
        working = true
        error = null
        scope.launch {
            val result = state.submitAdd(
                input = clean,
                name = suggestedName,
                sendHwid = sendHwidChoice,
                separateHwid = useSeparateHwid,
            )
            working = false
            if (result != null) {
                error = result
            } else {
                input = ""
                sendHwid = state.settings.sendHwid
                separateHwid = true
            }
        }
    }

    val pickConfigFile = rememberConfigFilePicker { result ->
        when (result) {
            is ConfigFileResult.Loaded -> {
                val baseName = result.name.substringBeforeLast('.').trim()
                submitText(result.text, baseName)
            }
            ConfigFileResult.Cancelled -> Unit
            ConfigFileResult.TooLarge -> error = tr("Файл слишком большой (до 4 МБ)", "File is too large (up to 4 MB)")
            ConfigFileResult.Unreadable -> error = tr("Не удалось прочитать файл конфига", "Could not read the config file")
        }
    }

    val pickQrImage = rememberQrImagePicker { result ->
        when (result) {
            is QrImageResult.Decoded -> submitText(result.text)
            QrImageResult.Cancelled -> Unit
            QrImageResult.NotFound -> error = tr("QR-код не найден на изображении", "No QR code found in the image")
            QrImageResult.TooLarge -> error = tr("Изображение слишком большое (до 16 МБ)", "Image is too large (up to 16 MB)")
            QrImageResult.Unreadable -> error = tr("Не удалось открыть изображение", "Could not open image")
        }
    }

    val reduced = LocalReduceMotion.current || tv
    val heroOrbit = if (!reduced) {
        val spin = rememberInfiniteTransition(label = "welcome-orbit")
        val deg by spin.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(26000, easing = LinearEasing)),
            label = "welcome-orbit-deg",
        )
        deg
    } else 0f

    Box(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .padding(horizontal = 20.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Expressive MD3E Welcome Hero
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier.size(if (tv) 92.dp else 112.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { rotationZ = heroOrbit }
                            .clip(CachedMaterialShapes.Cookie9Sided)
                            .background(scheme.primaryContainer),
                    )
                    VeilMark(
                        size = if (tv) 60.dp else 72.dp,
                        background = scheme.primary,
                        foreground = scheme.onPrimary,
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = scheme.secondaryContainer,
                    contentColor = scheme.onSecondaryContainer,
                ) {
                    Text(
                        tr("Привет!", "Hi there!"),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }

                Text(
                    tr("Добро пожаловать в Veil", "Welcome to Veil"),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                Text(
                    if (tv) {
                        tr(
                            "Отсканируйте QR с телефона или вставьте ссылку на подписку",
                            "Scan the QR from your phone or paste a subscription URL",
                        )
                    } else {
                        tr(
                            "Вставьте ссылку на подписку или импортируйте конфиг — всё готово к старту",
                            "Paste a subscription URL or import a config to get started",
                        )
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }

            if (tv) {
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = onOpenReceive,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .tvFocusRing(CircleShape)
                        .focusRequester(primaryFocus),
                ) {
                    AppIcon(AppIcons.Qr, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(tr("Принять с телефона", "Receive from phone"), fontWeight = FontWeight.Bold)
                }
                TextButton(
                    onClick = onAdd,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .tvFocusRing(CircleShape),
                ) {
                    AppIcon(AppIcons.Add, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(tr("Ввести ссылку", "Enter a link"))
                }
            } else {
                // Compact URL field + Clipboard button on the right
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = scheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            tr("Добавить по URL", "Add by URL"),
                            style = MaterialTheme.typography.labelLarge,
                            color = scheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(start = 4.dp),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = input,
                                onValueChange = {
                                    input = it
                                    error = null
                                },
                                enabled = !working,
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(20.dp),
                                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                                placeholder = {
                                    Text(
                                        "https://… / vless://…",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = {
                                    if (canSubmit) submitText(input, sendHwidChoice = sendHwid, useSeparateHwid = separateHwid)
                                }),
                                colors = veilFieldColors(),
                                trailingIcon = if (input.isNotEmpty()) {
                                    {
                                        IconButton(onClick = {
                                            input = ""
                                            sendHwid = state.settings.sendHwid
                                            separateHwid = true
                                            error = null
                                        }) {
                                            AppIcon(AppIcons.Close, contentDescription = tr("Очистить", "Clear"), modifier = Modifier.size(18.dp))
                                        }
                                    }
                                } else null,
                            )

                            FilledTonalIconButton(
                                onClick = {
                                    val pasted = clipboard.getText()?.text?.trim().orEmpty()
                                    if (pasted.isEmpty()) {
                                        state.showBulletin(tr("Буфер обмена пуст", "Clipboard is empty"), BulletinKind.INFO)
                                    } else {
                                        input = pasted
                                        error = null
                                    }
                                },
                                enabled = !working,
                                shapes = IconButtonDefaults.shapes(
                                    shape = RoundedCornerShape(18.dp),
                                    pressedShape = RoundedCornerShape(12.dp),
                                ),
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = scheme.primaryContainer,
                                    contentColor = scheme.onPrimaryContainer,
                                ),
                                modifier = Modifier.size(54.dp),
                            ) {
                                AppIcon(AppIcons.Paste, contentDescription = tr("Вставить из буфера", "Paste from clipboard"))
                            }
                        }

                        AnimatedVisibility(
                            visible = input.isNotBlank() || working,
                            enter = fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()) + expandVertically(MaterialTheme.motionScheme.fastSpatialSpec()),
                            exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) + shrinkVertically(MaterialTheme.motionScheme.fastSpatialSpec()),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                val hint = when {
                                    pairing -> tr("QR-ссылка устройства", "Device pairing link")
                                    kind is AddInput.Kind.Subscription -> tr("Подписка · ${kind.host}", "Subscription · ${kind.host}")
                                    kind is AddInput.Kind.Servers -> tr(
                                        "Найдено серверов: ${kind.body.nodes.size}",
                                        "Servers found: ${kind.body.nodes.size}",
                                    )
                                    kind is AddInput.Kind.Invalid -> tr("Не похоже на ссылку подписки или сервера", "Doesn't look like a subscription or server link")
                                    else -> ""
                                }
                                if (hint.isNotEmpty()) {
                                    Text(
                                        hint,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (kind is AddInput.Kind.Invalid) scheme.error else scheme.primary,
                                        modifier = Modifier.padding(horizontal = 4.dp),
                                    )
                                }
                                if (kind is AddInput.Kind.Subscription) {
                                    val existing = remember(kind.url, state.subscriptions) {
                                        state.subscriptions.firstOrNull { it.url == kind.url }
                                    }
                                    SubscriptionHwidControls(
                                        existing = existing,
                                        globalSendHwid = state.settings.sendHwid,
                                        sendHwid = sendHwid,
                                        onSendHwidChange = { sendHwid = it },
                                        separateHwid = separateHwid,
                                        onSeparateHwidChange = { separateHwid = it },
                                        enabled = !working,
                                        containerColor = scheme.surfaceContainerHigh,
                                    )
                                }
                                Button(
                                    onClick = { submitText(input, sendHwidChoice = sendHwid, useSeparateHwid = separateHwid) },
                                    shapes = ButtonDefaults.shapes(),
                                    enabled = canSubmit,
                                    contentPadding = PaddingValues(vertical = 14.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    if (working) {
                                        ExpressiveLoader(diameter = 20.dp, color = scheme.onPrimary)
                                        Spacer(Modifier.size(8.dp))
                                        Text(tr("Загружаю…", "Loading…"), fontWeight = FontWeight.Bold)
                                    } else {
                                        AppIcon(AppIcons.Add, modifier = Modifier.size(20.dp))
                                        Spacer(Modifier.size(8.dp))
                                        Text(
                                            when {
                                                kind is AddInput.Kind.Subscription -> tr("Добавить подписку", "Add subscription")
                                                kind is AddInput.Kind.Servers -> tr("Добавить серверы", "Add servers")
                                                else -> tr("Добавить", "Add")
                                            },
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = error != null) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = scheme.errorContainer,
                        contentColor = scheme.onErrorContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AppIcon(AppIcons.Danger, modifier = Modifier.size(20.dp))
                            Text(error.orEmpty(), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                // Import Config section
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = scheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            tr("Импорт конфига", "Import config"),
                            style = MaterialTheme.typography.labelLarge,
                            color = scheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(start = 4.dp),
                        )
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (pickConfigFile != null) {
                                WelcomeImportTile(
                                    icon = AppIcons.Folder,
                                    accent = Accent.PRIMARY,
                                    label = tr("Файл", "File"),
                                    enabled = !working,
                                    onClick = pickConfigFile,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (onScanQr != null) {
                                WelcomeImportTile(
                                    icon = AppIcons.Scan,
                                    accent = Accent.SECONDARY,
                                    label = tr("Сканер QR", "Scan QR"),
                                    enabled = !working,
                                    onClick = onScanQr,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (pickQrImage != null) {
                                WelcomeImportTile(
                                    icon = AppIcons.Qr,
                                    accent = Accent.TERTIARY,
                                    label = tr("QR фото", "QR photo"),
                                    enabled = !working,
                                    onClick = pickQrImage,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }

                        Surface(
                            onClick = onOpenReceive,
                            enabled = !working,
                            shape = RoundedCornerShape(18.dp),
                            color = scheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                AccentIcon(AppIcons.Transfer, Accent.SECONDARY, size = 38.dp)
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        tr("Принять с другого устройства", "Receive from another device"),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        tr("Перенос подписок по QR-коду", "Transfer subscriptions via QR code"),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = scheme.onSurfaceVariant,
                                    )
                                }
                                AppIcon(AppIcons.ChevronRight, modifier = Modifier.size(18.dp), tint = scheme.onSurfaceVariant)
                            }
                        }
                    }
                }

                // Quick Spoofer / HWID shortcut before first subscription fetch
                Surface(
                    onClick = onOpenSpoofer,
                    enabled = !working,
                    shape = CircleShape,
                    color = scheme.surfaceContainerLow,
                    contentColor = scheme.onSurfaceVariant,
                ) {
                    Row(
                        Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AppIcon(AppIcons.Incognito, tint = scheme.primary, modifier = Modifier.size(18.dp))
                        Text(
                            tr("Настроить Spoofer и HWID", "Configure Spoofer & HWID"),
                            style = MaterialTheme.typography.labelLarge,
                            color = scheme.onSurface,
                        )
                        AppIcon(AppIcons.ChevronRight, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun WelcomeImportTile(
    icon: ImageVector,
    accent: Accent,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.heightIn(min = 96.dp),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        ) {
            AccentIcon(icon, accent, size = 42.dp)
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SearchPill(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    autoFocus: Boolean = false,
    resultCount: Int? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val focus = remember { FocusRequester() }
    val hasQuery = query.isNotEmpty()
    if (autoFocus) {
        LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    }
    val borderColor by animateColorAsState(
        targetValue = if (hasQuery) scheme.primary.copy(alpha = 0.45f) else scheme.outlineVariant.copy(alpha = 0f),
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "search-border",
    )
    val iconTint by animateColorAsState(
        targetValue = if (hasQuery) scheme.primary else scheme.onSurfaceVariant,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "search-icon-tint",
    )

    Surface(
        shape = CircleShape,
        color = scheme.surfaceContainer,
        border = if (hasQuery) BorderStroke(1.dp, borderColor) else null,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier
                .heightIn(min = 46.dp)
                .padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AppIcon(
                AppIcons.Search,
                tint = iconTint,
                modifier = Modifier.size(18.dp),
            )
            androidx.compose.foundation.text.BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = scheme.onSurface,
                    fontWeight = FontWeight.Medium,
                ),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(scheme.primary),
                modifier = Modifier.weight(1f).focusRequester(focus),
                decorationBox = { inner ->
                    if (query.isEmpty()) {
                        Text(
                            tr("Поиск серверов…", "Search servers…"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    inner()
                },
            )
            AnimatedVisibility(
                visible = hasQuery && resultCount != null,
                enter = fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()) + scaleIn(MaterialTheme.motionScheme.fastSpatialSpec(), initialScale = 0.8f),
                exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) + scaleOut(MaterialTheme.motionScheme.fastSpatialSpec(), targetScale = 0.8f),
            ) {
                Surface(
                    shape = CircleShape,
                    color = scheme.primaryContainer,
                    contentColor = scheme.onPrimaryContainer,
                ) {
                    Text(
                        (resultCount ?: 0).toString(),
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                    )
                }
            }
            AnimatedVisibility(
                visible = hasQuery,
                enter = fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()) + scaleIn(MaterialTheme.motionScheme.fastSpatialSpec(), initialScale = 0.7f),
                exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) + scaleOut(MaterialTheme.motionScheme.fastSpatialSpec(), targetScale = 0.7f),
            ) {
                Surface(
                    onClick = { onQueryChange("") },
                    shape = CircleShape,
                    color = scheme.surfaceContainerLow,
                    contentColor = scheme.onSurface,
                    modifier = Modifier.size(34.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        AppIcon(
                            AppIcons.Close,
                            contentDescription = tr("Очистить", "Clear"),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}
