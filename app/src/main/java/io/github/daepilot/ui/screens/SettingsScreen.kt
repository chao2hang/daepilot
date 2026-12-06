package io.github.daepilot.ui.screens

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import io.github.daepilot.BuildConfig
import io.github.daepilot.core.model.AppSnapshot
import io.github.daepilot.core.model.CompatibilityReport
import io.github.daepilot.core.model.DaemonStatus
import io.github.daepilot.ui.AppViewModel
import io.github.daepilot.ui.components.BypassAppSheet
import io.github.daepilot.ui.components.ConfirmDialog
import io.github.daepilot.ui.components.DaeGlassRadius
import io.github.daepilot.ui.components.DiagnosticsDialog
import io.github.daepilot.ui.components.GroupLabel
import io.github.daepilot.ui.components.KeyValueRow
import io.github.daepilot.ui.components.ListGroup
import io.github.daepilot.ui.components.ListRow
import io.github.daepilot.ui.components.ModuleSetupCard
import io.github.daepilot.ui.components.RootSetupCard
import io.github.daepilot.ui.components.RowDivider
import io.github.daepilot.ui.components.ScreenBottom
import io.github.daepilot.ui.components.ScreenEdge
import io.github.daepilot.ui.components.ScreenHeader
import io.github.daepilot.ui.theme.AccentChoice
import io.github.daepilot.ui.theme.LocalDaeGlassPalette

private val logLevels = listOf("trace", "debug", "info", "warn", "error", "fatal")
private val themeModes = listOf(
    "system" to "跟随系统",
    "light" to "浅色",
    "dark" to "深色",
)

@Composable
fun SettingsScreen(
    viewModel: AppViewModel,
    snapshot: AppSnapshot,
    status: DaemonStatus,
    compatibility: CompatibilityReport?,
    onOpenLogs: () -> Unit,
) {
    var showDiagnostics by remember { mutableStateOf(false) }
    var showPortDialog by remember { mutableStateOf(false) }
    var showBypassSheet by remember { mutableStateOf(false) }
    var showLevelDialog by remember { mutableStateOf(false) }
    var showUploadConfirm by remember { mutableStateOf(false) }
    var showAccentSheet by remember { mutableStateOf(false) }
    var pendingImportJson by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val json = viewModel.exportBackupJson()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("无法打开目标文件")
                }
            }.onSuccess {
                viewModel.notifyMessage("已导出配置备份")
            }.onFailure { err ->
                viewModel.notifyMessage("导出失败：${err.message ?: "写入出错"}")
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                        it.readText()
                    } ?: error("无法读取所选文件")
                }
            }.onSuccess { raw ->
                pendingImportJson = raw
            }.onFailure { err ->
                viewModel.notifyMessage("读取文件失败：${err.message ?: "读取出错"}")
            }
        }
    }
    val rootState by viewModel.rootState.collectAsStateWithLifecycle()
    val moduleDrift by viewModel.moduleDrift.collectAsStateWithLifecycle()
    val repair by viewModel.repair.collectAsStateWithLifecycle()
    val upload by viewModel.logUpload.collectAsStateWithLifecycle()
    val alerts by viewModel.logAlerts.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(
            start = ScreenEdge,
            end = ScreenEdge,
            top = 4.dp,
            bottom = ScreenBottom,
        ),
    ) {
        item {
            ScreenHeader(
                title = "设置",
                subtitle = "${BuildConfig.VERSION_NAME.substringBefore("-debug")} · 模块 ${BuildConfig.MODULE_VERSION}",
            )
        }

        if (status.mode == "no-root") {
            item {
                Column(modifier = Modifier.padding(bottom = 12.dp)) {
                    RootSetupCard(
                        requesting = rootState.requesting,
                        message = rootState.message,
                        onRequest = viewModel::requestRoot,
                    )
                }
            }
        }
        if (status.mode == "module-missing") {
            item {
                Column(modifier = Modifier.padding(bottom = 12.dp)) {
                    ModuleSetupCard(
                        installing = rootState.installingModule,
                        onInstall = viewModel::installModule,
                    )
                }
            }
        }

        item { GroupLabel("运行") }
        item {
            ListGroup {
                SwitchRow(
                    title = "开机自启",
                    checked = snapshot.settings.bootStart,
                    onCheckedChange = viewModel::setBootStart,
                )
                RowDivider()
                SwitchRow(
                    title = "后台常驻通知",
                    checked = snapshot.settings.keepServiceRunning,
                    onCheckedChange = viewModel::setKeepService,
                )
                RowDivider()
                ListRow(
                    title = "TProxy 端口",
                    onClick = { showPortDialog = true },
                    trailing = {
                        Text(
                            snapshot.settings.tproxyPort.toString(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Icon(
                            Icons.Outlined.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                )
                RowDivider()
                ListRow(
                    title = "日志等级",
                    onClick = { showLevelDialog = true },
                    trailing = {
                        Text(
                            snapshot.settings.logLevel,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Icon(
                            Icons.Outlined.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                )
            }
        }

        item { GroupLabel("订阅") }
        item {
            ListGroup {
                SwitchRow(
                    title = "自动更新订阅",
                    checked = snapshot.settings.subscriptionAutoUpdate,
                    onCheckedChange = viewModel::setGlobalAutoUpdate,
                )
            }
        }

        item { GroupLabel("网络") }
        item {
            val pnameUnavailable = status.pnameRouting == false ||
                compatibility?.pnameRouting == false
            val bypassCount = snapshot.settings.bypassPackages.size
            val lan = status.lan?.takeIf { it.isNotBlank() }
            ListGroup {
                SwitchRow(
                    title = "热点共享",
                    description = when {
                        !snapshot.settings.tetherShare -> "热点 / USB 共享的设备也走代理"
                        status.lanHook == "failed" -> "热点接口绑定失败，仅本机代理"
                        lan == null -> "开启热点后自动生效（约 30 秒）"
                        else -> "已绑定 $lan" +
                            (status.lanClients?.let { " · $it 台设备" } ?: "")
                    },
                    checked = snapshot.settings.tetherShare,
                    onCheckedChange = viewModel::setTetherShare,
                )
                RowDivider()
                ListRow(
                    title = "分应用绕过",
                    description = when {
                        pnameUnavailable && bypassCount == 0 -> "UID 直连（pname 不可用）"
                        pnameUnavailable -> "$bypassCount 个应用 · UID 直连"
                        bypassCount == 0 -> "未设置"
                        else -> "$bypassCount 个包名"
                    },
                    onClick = { showBypassSheet = true },
                    trailing = {
                        Icon(
                            Icons.Outlined.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                )
            }
        }

        item { GroupLabel("外观") }
        item {
            ListGroup {
                ThemeModeControl(
                    selected = snapshot.settings.themeMode,
                    onSelect = { value ->
                        viewModel.updateSettings { it.copy(themeMode = value) }
                    },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
                RowDivider()
                AccentRow(
                    current = effectiveAccent(snapshot.settings.accentColor),
                    onClick = { showAccentSheet = true },
                )
                RowDivider()
                SwitchRow(
                    title = "液态玻璃模糊",
                    description = "实时背景模糊与边缘折射效果，关闭可省电",
                    checked = snapshot.settings.liquidBlur,
                    onCheckedChange = { enabled ->
                        viewModel.updateSettings { it.copy(liquidBlur = enabled) }
                    },
                )
            }
        }

        item { GroupLabel("维护") }
        item {
            ListGroup {
                ListRow(
                    title = "一键修复环境",
                    description = moduleDrift?.let {
                        "模块 ${it.installed} 与 App 内置 v${it.expected} 不一致"
                    } ?: "重装模块、重下发配置并重启数据面",
                    leadingIcon = Icons.Outlined.Build,
                    onClick = viewModel::repairEnvironment,
                    trailing = {
                        if (repair.running) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(
                                Icons.Outlined.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                )
                RowDivider()
                ListRow(
                    title = "运行诊断",
                    description = "网络 · DNS · 内核",
                    leadingIcon = Icons.Outlined.MonitorHeart,
                    onClick = {
                        showDiagnostics = true
                        viewModel.diagnose()
                    },
                    trailing = {
                        Icon(
                            Icons.Outlined.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                )
                RowDivider()
                ListRow(
                    title = "运行日志",
                    leadingIcon = Icons.AutoMirrored.Outlined.Article,
                    onClick = onOpenLogs,
                    trailing = {
                        Icon(
                            Icons.Outlined.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                )
                RowDivider()
                ListRow(
                    title = "上传运行日志",
                    description = when {
                        upload.uploading -> "正在上传…"
                        upload.lastId != null -> "已上传 · 编号 ${upload.lastId}"
                        upload.error != null -> upload.error
                        else -> "生成诊断信息"
                    },
                    leadingIcon = Icons.Outlined.CloudUpload,
                    onClick = if (upload.uploading) null else {
                        { showUploadConfirm = true }
                    },
                    trailing = {
                        if (upload.uploading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(
                                Icons.Outlined.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                )
                RowDivider()
                ListRow(
                    title = "导出配置",
                    description = "备份手动节点、订阅、分流规则、分组与设置",
                    leadingIcon = Icons.Outlined.FileUpload,
                    onClick = {
                        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
                        exportLauncher.launch("chaospilot-backup-$stamp.json")
                    },
                    trailing = {
                        Icon(
                            Icons.Outlined.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                )
                RowDivider()
                ListRow(
                    title = "导入配置",
                    description = "从 JSON 备份恢复节点、规则与设置",
                    leadingIcon = Icons.Outlined.FileDownload,
                    onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                    trailing = {
                        Icon(
                            Icons.Outlined.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                )
                if (status.mode == "module-missing") {
                    RowDivider()
                    ListRow(
                        title = "安装内置模块",
                        leadingIcon = Icons.Outlined.CloudDownload,
                        onClick = if (rootState.installingModule) null else {
                            { viewModel.installModule() }
                        },
                        trailing = {
                            if (rootState.installingModule) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Text(
                                    "安装",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        },
                    )
                }
                RowDivider()
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val palette = LocalDaeGlassPalette.current
                    val modeTone = when {
                        status.running -> palette.success
                        status.lastError?.isNotBlank() == true -> MaterialTheme.colorScheme.error
                        status.mode == "no-root" || status.mode == "module-missing" -> palette.warning
                        else -> MaterialTheme.colorScheme.onSurface
                    }
                    KeyValueRow("运行模式", modeLabel(status.mode), valueColor = modeTone)
                    status.lastError?.takeIf { it.isNotBlank() }?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }

        item { GroupLabel("关于") }
        item {
            ListGroup {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    KeyValueRow("Chaos Pilot", "${BuildConfig.VERSION_NAME.substringBefore("-debug")} (${BuildConfig.VERSION_CODE})")
                    KeyValueRow("dae", status.version ?: BuildConfig.DAE_VERSION)
                    KeyValueRow(
                        "模块",
                        moduleDrift?.let { "v${it.expected} · 已安装 ${it.installed}" }
                            ?: "v${BuildConfig.MODULE_VERSION}",
                    )
                    KeyValueRow("数据面路径", "/data/adb/daepilot")
                }
                RowDivider()
                Text(
                    "DAE · AGPL-3.0 · 仅本机",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
    }

    if (showDiagnostics) {
        DiagnosticsDialog(
            report = compatibility,
            status = status,
            loading = false,
            onRun = viewModel::diagnose,
            onDismiss = { showDiagnostics = false },
            alerts = alerts,
            onRepair = {
                showDiagnostics = false
                viewModel.repairEnvironment()
            },
        )
    }

    if (showPortDialog) {
        PortDialog(
            current = snapshot.settings.tproxyPort,
            onDismiss = { showPortDialog = false },
            onSave = {
                viewModel.setTproxyPort(it)
                showPortDialog = false
            },
        )
    }

    if (showLevelDialog) {
        LogLevelDialog(
            current = snapshot.settings.logLevel,
            onDismiss = { showLevelDialog = false },
            onSave = {
                viewModel.setLogLevel(it)
                showLevelDialog = false
            },
        )
    }

    if (showBypassSheet) {
        BypassAppSheet(
            current = snapshot.settings.bypassPackages,
            pnameUnavailable = status.pnameRouting == false ||
                compatibility?.pnameRouting == false,
            onDismiss = { showBypassSheet = false },
            onSave = {
                viewModel.setBypassPackages(it)
                showBypassSheet = false
            },
        )
    }

    if (showUploadConfirm) {
        ConfirmDialog(
            title = "上传运行日志",
            message = "将发送当前运行状态、设备信息、最近操作记录、脱敏后的配置与最近日志到项目服务器。" +
                "配置中的账号、密码、UUID、token 会在本机隐藏；日志仍可能包含节点地址与访问域名。",
            confirmLabel = "上传",
            onConfirm = { viewModel.uploadLogs() },
            onDismiss = { showUploadConfirm = false },
        )
    }

    if (showAccentSheet) {
        AccentColorSheet(
            current = effectiveAccent(snapshot.settings.accentColor),
            onDismiss = { showAccentSheet = false },
            onSelect = { choice ->
                viewModel.updateSettings { it.copy(accentColor = choice.id) }
            },
        )
    }

    pendingImportJson?.let { raw ->
        ConfirmDialog(
            title = "导入配置备份",
            message = "导入将覆盖当前的手动节点、订阅、分流规则、分组与设置。确定继续吗？",
            confirmLabel = "导入并覆盖",
            destructive = true,
            onConfirm = { viewModel.importBackupJson(raw) },
            onDismiss = { pendingImportJson = null },
        )
    }
}

private fun effectiveAccent(id: String): AccentChoice {
    val choice = AccentChoice.fromId(id)
    return if (choice.isSystem && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        AccentChoice.FOREST
    } else {
        choice
    }
}

/** Toggles from anywhere on the row; the switch's own handler stays null so one tap counts once. */
@Composable
private fun SwitchRow(
    title: String,
    description: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (description != null) {
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = null,
            modifier = Modifier.semantics { contentDescription = title },
        )
    }
}

@Composable
private fun PortDialog(
    current: Int,
    onDismiss: () -> Unit,
    onSave: (Int) -> Unit,
) {
    var value by remember { mutableStateOf(current.toString()) }
    val port = value.toIntOrNull()
    val valid = port != null && port in 1..65535

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("TProxy 端口") },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { input ->
                    if (input.length <= 5 && input.all(Char::isDigit)) value = input
                },
                label = { Text("1 - 65535") },
                singleLine = true,
                isError = value.isNotEmpty() && !valid,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.small,
            )
        },
        confirmButton = {
            TextButton(onClick = { port?.let(onSave) }, enabled = valid) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun LogLevelDialog(
    current: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var selected by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("日志等级") },
        text = {
            Column {
                logLevels.forEach { level ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selected = level }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = selected == level, onClick = { selected = level })
                        Text(level, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(selected) }) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun ThemeModeControl(
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalDaeGlassPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .selectableGroup()
            .clip(CircleShape)
            .background(palette.nestedFill)
            .border(
                0.75.dp,
                Brush.linearGradient(
                    listOf(
                        palette.borderTop.copy(alpha = palette.borderTop.alpha * 0.45f),
                        palette.borderMid.copy(alpha = 0.04f),
                        palette.borderBottom.copy(alpha = palette.borderBottom.alpha * 0.45f),
                    ),
                ),
                CircleShape,
            )
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        themeModes.forEach { (value, label) ->
            val active = value == selected
            val topAlpha by animateFloatAsState(
                targetValue = if (active) (if (palette.isDark) 0.16f else 0.85f) else 0f,
                animationSpec = tween(180),
                label = "themeModeTop",
            )
            val bottomAlpha by animateFloatAsState(
                targetValue = if (active) (if (palette.isDark) 0.07f else 0.55f) else 0f,
                animationSpec = tween(180),
                label = "themeModeBottom",
            )
            val foreground by animateColorAsState(
                targetValue = if (active) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                animationSpec = tween(180),
                label = "themeModeForeground",
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 38.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = topAlpha),
                                Color.White.copy(alpha = bottomAlpha),
                            ),
                        ),
                    )
                    .then(
                        if (active) {
                            Modifier.border(
                                0.75.dp,
                                Brush.linearGradient(
                                    listOf(palette.borderTop, palette.borderMid, palette.borderBottom),
                                ),
                                CircleShape,
                            )
                        } else {
                            Modifier
                        },
                    )
                    .selectable(
                        selected = active,
                        role = Role.RadioButton,
                        onClick = { onSelect(value) },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = MaterialTheme.typography.labelLarge, color = foreground)
            }
        }
    }
}

@Composable
private fun AccentRow(
    current: AccentChoice,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("主题色", style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.weight(1f))
        Text(
            current.label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(8.dp))
        AccentDot(choice = current, size = 18.dp)
        Spacer(Modifier.width(5.dp))
        Icon(
            Icons.Outlined.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun AccentDot(
    choice: AccentChoice,
    size: androidx.compose.ui.unit.Dp,
) {
    val brush = if (choice.isSystem) {
        systemColorBrush()
    } else {
        SolidColor(choice.swatch)
    }
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(brush)
            .border(0.75.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f), CircleShape),
    )
}

private fun systemColorBrush(): Brush = Brush.sweepGradient(
    listOf(
        Color(0xFF8C5A5A),
        Color(0xFF9C8354),
        Color(0xFF5F7F65),
        Color(0xFF566F8A),
        Color(0xFF726288),
        Color(0xFF8C5A5A),
    ),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AccentColorSheet(
    current: AccentChoice,
    onDismiss: () -> Unit,
    onSelect: (AccentChoice) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(topStart = DaeGlassRadius, topEnd = DaeGlassRadius),
        dragHandle = {
            BottomSheetDefaults.DragHandle(
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 24.dp, bottom = 32.dp),
        ) {
            Text("主题色", style = MaterialTheme.typography.headlineSmall)
            Text(
                "按钮、开关与选中项会使用这个颜色",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 24.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                AccentChoice.entries.filterNot { it.isSystem }.forEach { choice ->
                    AccentOption(
                        choice = choice,
                        selected = current == choice,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect(choice)
                        },
                    )
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                HorizontalDivider(
                    modifier = Modifier.padding(top = 24.dp),
                    thickness = 0.75.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f),
                )
                SystemColorRow(
                    selected = current.isSystem,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelect(AccentChoice.SYSTEM)
                    },
                )
            }
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.End)
                    .padding(top = 8.dp),
            ) {
                Text("完成", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun AccentOption(
    choice: AccentChoice,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(64.dp)
            .clip(MaterialTheme.shapes.small)
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier.size(52.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                            CircleShape,
                        ),
                )
            }
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(SolidColor(choice.swatch))
                    .border(
                        0.75.dp,
                        MaterialTheme.colorScheme.onSurface.copy(
                            alpha = if (choice.isMonochrome) 0.24f else 0.10f,
                        ),
                        CircleShape,
                    ),
            )
        }
        Text(
            choice.label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

@Composable
private fun SystemColorRow(
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(top = 14.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(systemColorBrush())
                .border(
                    0.75.dp,
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f),
                    CircleShape,
                ),
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text("跟随壁纸", style = MaterialTheme.typography.bodyLarge)
            Text(
                "从系统壁纸取色，只用于强调色",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 1.dp),
            )
        }
        if (selected) {
            Icon(
                Icons.Filled.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

private fun modeLabel(mode: String): String = when (mode) {
    "no-root" -> "未授权 Root"
    "module-missing" -> "模块未安装"
    "chroot" -> "chroot"
    "checking" -> "同步中"
    "unknown" -> "同步中"
    else -> mode
}
