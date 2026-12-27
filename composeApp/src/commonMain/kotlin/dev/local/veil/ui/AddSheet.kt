package dev.local.veil.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.local.veil.core.AddInput
import dev.local.veil.core.Pairing
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun AddSheet(
    state: VeilState,
    onDone: () -> Unit,
    onCancel: (() -> Unit)? = null,
    onScan: (() -> Unit)? = null,
    onReceive: (() -> Unit)? = null,
) {
    var text by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var sendHwid by remember(state.settings.sendHwid) { mutableStateOf(state.settings.sendHwid) }
    var separateHwid by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var working by remember { mutableStateOf(false) }
    var readingImage by remember { mutableStateOf(false) }
    val pickConfigFile = rememberConfigFilePicker { result ->
        when (result) {
            is ConfigFileResult.Loaded -> {
                text = result.text
                if (name.isBlank()) name = result.name.substringBeforeLast('.').trim()
                error = null
            }
            ConfigFileResult.Cancelled -> Unit
            ConfigFileResult.TooLarge -> error = tr("Файл слишком большой (до 4 МБ).", "File is too large (up to 4 MB).")
            ConfigFileResult.Unreadable -> error = tr("Не удалось прочитать файл конфига.", "Could not read the config file.")
        }
    }
    val pickQrImage = rememberQrImagePicker { result ->
        readingImage = false
        when (result) {
            is QrImageResult.Decoded -> {
                text = result.text.trim()
                name = ""
                error = null
                dev.local.veil.core.AppLog.event("QR image decoded")
            }
            QrImageResult.Cancelled -> Unit
            QrImageResult.NotFound -> error = tr("QR-код не найден. Обрежьте изображение вокруг кода и попробуйте снова.", "No QR code found. Crop the image around the code and try again.")
            QrImageResult.TooLarge -> error = tr("Изображение слишком большое. Выберите файл до 16 МБ.", "Image is too large. Choose a file up to 16 MB.")
            QrImageResult.Unreadable -> error = tr("Не удалось открыть изображение. Попробуйте PNG или JPEG.", "Could not open the image. Try PNG or JPEG.")
        }
    }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val tv = LocalTvMode.current
    val textFocus = remember { FocusRequester() }
    LaunchedEffect(tv) {
        if (tv) {
            delay(400)
            runCatching { textFocus.requestFocus() }
        }
    }

    val pairing = remember(text) { Pairing.parse(text) != null }
    val kind = remember(text) { if (pairing) AddInput.Kind.Empty else AddInput.classify(text) }
    val canAdd = !working && !readingImage && (pairing || kind is AddInput.Kind.Subscription || kind is AddInput.Kind.Servers)

    fun submit() {
        if (!canAdd) return
        error = null
        working = true
        scope.launch {
            val result = state.submitAdd(
                input = text,
                name = name,
                sendHwid = sendHwid,
                separateHwid = separateHwid,
            )
            working = false
            if (result == null) onDone() else error = result
        }
    }

    val blockUpwardPull = rememberNoUpwardPullNestedScroll()
    Column(
        Modifier
            .fillMaxWidth()
            .nestedScroll(blockUpwardPull)
            .verticalScroll(rememberScrollState(), overscrollEffect = null)
            .padding(start = 20.dp, end = 20.dp, bottom = 20.dp, top = 4.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                tr("Добавить", "Add"),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                tr("Вставьте ссылку на подписку, ссылки серверов или конфиг", "Paste a subscription link, server links or a config"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (onScan != null || onReceive != null || pickQrImage != null || pickConfigFile != null) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (pickConfigFile != null) {
                    SecondaryAction(AppIcons.Folder, Accent.PRIMARY, tr("Из файла", "From file"), pickConfigFile, Modifier.weight(1f), enabled = !working && !readingImage)
                }
                if (onScan != null) {
                    SecondaryAction(AppIcons.Scan, Accent.SECONDARY, tr("QR-код", "Scan QR"), onScan, Modifier.weight(1f), enabled = !working && !readingImage)
                }
                if (onReceive != null) {
                    SecondaryAction(AppIcons.Transfer, Accent.TERTIARY, tr("С устройства", "Device"), onReceive, Modifier.weight(1f), enabled = !working && !readingImage)
                }
                if (pickQrImage != null) {
                    SecondaryAction(
                        AppIcons.Qr, Accent.PRIMARY,
                        if (readingImage) tr("Читаю…", "Reading…") else tr("QR фото", "QR photo"),
                        onClick = { readingImage = true; error = null; pickQrImage() },
                        modifier = Modifier.weight(1f),
                        enabled = !working && !readingImage,
                    )
                }
            }
        }

        OutlinedTextField(
            value = text,
            enabled = !working && !readingImage,
            onValueChange = {
                text = it
                error = null
            },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 120.dp, max = 220.dp)
                .focusRequester(textFocus),
            shape = RoundedCornerShape(20.dp),
            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
            placeholder = {
                Text(
                    "https://…/sub\nvless://…",
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                )
            },
            colors = veilFieldColors(),
            trailingIcon = {
                if (text.isEmpty()) {
                    IconButton(
                        onClick = {
                            clipboard.getText()?.text?.takeIf { it.isNotBlank() }?.let { text = it.trim() }
                        },
                        shapes = IconButtonDefaults.shapes(),
                    ) {
                        AppIcon(AppIcons.Paste, contentDescription = tr("Вставить", "Paste"))
                    }
                } else {
                    IconButton(
                        onClick = {
                            text = ""
                            name = ""
                            sendHwid = state.settings.sendHwid
                            separateHwid = true
                            error = null
                        },
                        shapes = IconButtonDefaults.shapes(),
                    ) {
                        AppIcon(AppIcons.Close, contentDescription = tr("Очистить", "Clear"))
                    }
                }
            },
        )

        Detection(kind = kind, pairing = pairing)

        AnimatedVisibility(
            visible = kind is AddInput.Kind.Subscription,
            enter = fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()) + expandVertically(MaterialTheme.motionScheme.fastSpatialSpec()),
            exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) + shrinkVertically(MaterialTheme.motionScheme.fastSpatialSpec()),
        ) {
            val subKind = kind as? AddInput.Kind.Subscription
            val existing = remember(subKind?.url, state.subscriptions) {
                subKind?.url?.let { url -> state.subscriptions.firstOrNull { it.url == url } }
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    colors = veilFieldColors(),
                    value = name,
                    onValueChange = { name = it },
                    enabled = !working && !readingImage,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    label = { Text(tr("Название (необязательно)", "Name (optional)")) },
                    placeholder = { Text(subKind?.host.orEmpty()) },
                )
                SubscriptionHwidControls(
                    existing = existing,
                    globalSendHwid = state.settings.sendHwid,
                    sendHwid = sendHwid,
                    onSendHwidChange = { sendHwid = it },
                    separateHwid = separateHwid,
                    onSeparateHwidChange = { separateHwid = it },
                    enabled = !working && !readingImage,
                )
            }
        }

        AnimatedVisibility(
            visible = error != null,
            enter = fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()),
            exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()),
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppIcon(AppIcons.Danger, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onErrorContainer)
                    Text(
                        error.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }
        }

        Button(
            onClick = ::submit,
            shapes = ButtonDefaults.shapes(),
            enabled = canAdd,
            modifier = Modifier.fillMaxWidth().height(56.dp),
        ) {
            if (working) {
                ExpressiveLoader(diameter = 24.dp)
                Spacer(Modifier.size(10.dp))
                Text(tr("Загружаю подписку…", "Loading subscription…"), fontWeight = FontWeight.Bold)
            } else {
                Text(
                    when {
                        pairing -> tr("Отправить на приставку", "Send to the TV box")
                        kind is AddInput.Kind.Subscription -> tr("Добавить подписку", "Add subscription")
                        kind is AddInput.Kind.Servers && kind.body.nodes.size > 1 ->
                            tr("Добавить серверы: ${kind.body.nodes.size}", "Add ${kind.body.nodes.size} servers")
                        kind is AddInput.Kind.Servers -> tr("Добавить сервер", "Add server")
                        else -> tr("Добавить", "Add")
                    },
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        if (onCancel != null) {
            TextButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) { Text(tr("Отмена", "Cancel")) }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SubscriptionHwidControls(
    existing: dev.local.veil.core.Subscription?,
    globalSendHwid: Boolean,
    sendHwid: Boolean,
    onSendHwidChange: (Boolean) -> Unit,
    separateHwid: Boolean,
    onSeparateHwidChange: (Boolean) -> Unit,
    enabled: Boolean,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
) {
    val scheme = MaterialTheme.colorScheme
    if (existing != null) {
        val sendsId = existing.sendHwid ?: globalSendHwid
        Text(
            if (sendsId) {
                tr("Будет отправлен текущий ID устройства.", "The current device ID will be sent.")
            } else {
                tr("ID устройства не будет отправлен.", "No device ID will be sent.")
            },
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        return
    }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = containerColor,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.fillMaxWidth()) {
            HwidToggleRow(
                title = tr("Отправлять HWID и данные устройства", "Send HWID with subscription requests"),
                subtitle = tr(
                    "HWID, модель устройства и версия ОС для провайдера",
                    "Identifies this device to providers that require it.",
                ),
                checked = sendHwid,
                enabled = enabled,
                onCheckedChange = onSendHwidChange,
            )
            AnimatedVisibility(
                visible = sendHwid,
                enter = fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()) + expandVertically(MaterialTheme.motionScheme.fastSpatialSpec()),
                exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) + shrinkVertically(MaterialTheme.motionScheme.fastSpatialSpec()),
            ) {
                Column(Modifier.fillMaxWidth()) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        color = scheme.outlineVariant.copy(alpha = 0.45f),
                    )
                    HwidToggleRow(
                        title = tr("Отдельный ID для этой подписки", "Use a separate ID for this subscription"),
                        subtitle = null,
                        checked = separateHwid,
                        enabled = enabled,
                        onCheckedChange = onSeparateHwidChange,
                    )
                }
            }
        }
    }
}

@Composable
private fun HwidToggleRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
            )
            subtitle?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            thumbContent = {
                AppIcon(if (checked) AppIcons.Check else AppIcons.Close, modifier = Modifier.size(16.dp))
            },
        )
    }
}

@Composable
private fun SecondaryAction(icon: ImageVector, accent: Accent, label: String, onClick: () -> Unit, modifier: Modifier, enabled: Boolean = true) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.heightIn(min = 108.dp),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
        ) {
            AccentIcon(icon, accent)
            Text(label, style = MaterialTheme.typography.labelMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Detection(kind: AddInput.Kind, pairing: Boolean) {
    val scheme = MaterialTheme.colorScheme
    data class Line(val icon: ImageVector?, val text: String, val color: Color)
    val line = when {
        pairing -> Line(AppIcons.Qr, tr("QR приставки: отправим ей ваши подписки", "TV box QR: your subscriptions will be sent to it"), scheme.primary)
        kind is AddInput.Kind.Subscription -> Line(AppIcons.Cloud, tr("Подписка · ${kind.host}", "Subscription · ${kind.host}"), scheme.primary)
        kind is AddInput.Kind.Servers -> {
            val nodes = kind.body.nodes
            val label = if (nodes.size == 1) {
                tr("Сервер: ${nodes.first().name}", "Server: ${nodes.first().name}")
            } else {
                tr("Найдено серверов: ${nodes.size}", "Servers found: ${nodes.size}")
            }
            Line(AppIcons.Check, "$label · ${kind.body.format.label}", scheme.primary)
        }
        kind is AddInput.Kind.Invalid -> Line(AppIcons.Danger, tr("Не похоже на ссылку или адрес подписки", "Not a link or subscription URL"), scheme.error)
        else -> Line(null, "vless · vmess · trojan · ss · hy2 · tuic · anytls · wireguard · socks · http · https", scheme.onSurfaceVariant)
    }
    val effects = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    AnimatedContent(
        targetState = line,
        transitionSpec = { fadeIn(effects) togetherWith fadeOut(effects) },
        label = "detection",
    ) { current ->
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        ) {
            current.icon?.let { AppIcon(it, modifier = Modifier.size(18.dp), tint = current.color) }
            Text(
                current.text,
                style = MaterialTheme.typography.labelLarge,
                color = current.color,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
