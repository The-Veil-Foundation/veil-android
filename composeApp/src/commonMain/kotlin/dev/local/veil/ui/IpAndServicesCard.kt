package dev.local.veil.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.local.veil.core.IpInfoResult
import dev.local.veil.core.NodeFacets
import dev.local.veil.core.ServiceAccess
import dev.local.veil.core.ServiceProbeItem
import dev.local.veil.platform.VpnStatus

@Composable
internal fun IpAndServicesCard(
    state: VeilState,
    status: VpnStatus,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(30.dp),
        color = scheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth(),
    ) {
        IpAndServicesContent(
            state = state,
            status = status,
            showTitleHeader = true,
            modifier = Modifier.padding(18.dp),
        )
    }
}

@Composable
internal fun IpAndServicesSheet(
    state: VeilState,
    status: VpnStatus,
    onDismiss: () -> Unit,
) {
    val tools = state.tools
    LaunchedEffect(Unit) {
        if (tools.ipInfo == null && !tools.ipInfoLoading && !tools.serviceChecksLoading) {
            tools.refreshIpAndServices(state.selected)
        }
    }
    VeilBottomSheet(onDismiss = onDismiss) { dismissSmooth ->
        SheetHeader(
            title = tr("IP и сервисы", "IP & services"),
            subtitle = state.selected?.let { state.displayName(it) },
            icon = AppIcons.Global,
            onClose = { dismissSmooth {} },
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        ) {
            IpAndServicesContent(
                state = state,
                status = status,
                showTitleHeader = false,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun IpAndServicesContent(
    state: VeilState,
    status: VpnStatus,
    showTitleHeader: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val clipboard = LocalClipboardManager.current
    val tools = state.tools
    val ip = tools.ipInfo
    val checks = tools.serviceChecks
    val loading = tools.ipInfoLoading || tools.serviceChecksLoading

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (showTitleHeader) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AccentIcon(AppIcons.Global, Accent.PRIMARY, size = 44.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        tr("IP и сервисы", "IP & services"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    val caption = when {
                        ip != null -> if (ip.viaVpn) tr("Через VPN", "Via VPN") else tr("Напрямую", "Direct")
                        status.isConnected -> tr("Проверка через VPN", "Checks via active VPN")
                        else -> tr("Выходной IP и доступность сайтов", "Exit IP and service availability")
                    }
                    Text(
                        caption,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (ip?.viaVpn == true) scheme.primary else scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (ip?.latencyMs != null) {
                    Text(
                        tr("${ip.latencyMs} мс", "${ip.latencyMs} ms"),
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (ip != null) {
            IpInfoBlock(
                info = ip,
                onCopyIp = {
                    clipboard.setText(AnnotatedString(ip.ip))
                    state.showBulletin(tr("IP скопирован", "IP copied"), BulletinKind.SUCCESS)
                },
            )
        } else if (tools.ipInfoError != null && !tools.ipInfoLoading) {
            Text(
                tools.ipInfoError!!,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.error,
            )
        }

        AnimatedVisibility(visible = checks.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (ip != null) {
                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.45f))
                }
                Text(
                    tr("Доступность сервисов", "Service availability"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurfaceVariant,
                )
                checks.chunked(2).forEach { pair ->
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        pair.forEach { item ->
                            ServiceProbeTile(item = item, modifier = Modifier.weight(1f))
                        }
                        if (pair.size == 1) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        FilledTonalButton(
            onClick = { tools.refreshIpAndServices(state.selected) },
            shapes = ButtonDefaults.shapes(),
            enabled = !loading,
            contentPadding = PaddingValues(vertical = 12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (loading) {
                ExpressiveLoader(diameter = 18.dp)
                Spacer(Modifier.width(8.dp))
                Text(tr("Проверка…", "Checking…"))
            } else {
                AppIcon(if (ip == null && checks.isEmpty()) AppIcons.Global else AppIcons.Refresh, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    if (ip == null && checks.isEmpty()) tr("Проверить IP и сервисы", "Check IP & services")
                    else tr("Обновить проверку", "Refresh check"),
                )
            }
        }
    }
}

@Composable
private fun IpInfoBlock(
    info: IpInfoResult,
    onCopyIp: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val flag = info.countryCode.takeIf { it.length == 2 }?.let(NodeFacets::flag).orEmpty()
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = scheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onCopyIp)
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (flag.isNotEmpty()) {
                    Text(flag, style = MaterialTheme.typography.titleLarge)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        info.ip,
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (info.locationLine.isNotEmpty()) {
                        Text(
                            info.locationLine,
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                AppIcon(
                    AppIcons.Copy,
                    contentDescription = tr("Копировать", "Copy"),
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }

            if (info.providerLine.isNotEmpty()) {
                IpMetaRow(tr("Провайдер", "Provider"), info.providerLine)
            }
            if (info.timezone.isNotEmpty()) {
                IpMetaRow(tr("Часовой пояс", "Timezone"), info.timezone)
            }
        }
    }
}

@Composable
private fun IpMetaRow(label: String, value: String) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = scheme.onSurfaceVariant,
        )
        Spacer(Modifier.weight(1f))
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ServiceProbeTile(
    item: ServiceProbeItem,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val (dotColor, statusText) = when (item.access) {
        ServiceAccess.OPEN -> scheme.secondary to (item.latencyMs?.let { tr("$it мс", "$it ms") } ?: tr("Доступен", "Open"))
        ServiceAccess.BLOCKED -> scheme.error to tr("Блок", "Blocked")
        ServiceAccess.UNKNOWN -> scheme.onSurfaceVariant to tr("Недоступен", "Down")
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = scheme.surfaceContainerHigh,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Text(
                item.name,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                statusText,
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = if (item.access == ServiceAccess.BLOCKED) scheme.error else scheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}
