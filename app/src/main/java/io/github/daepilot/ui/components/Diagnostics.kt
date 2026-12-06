package io.github.daepilot.ui.components

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.github.daepilot.BuildConfig
import io.github.daepilot.core.log.LogAlerts
import io.github.daepilot.core.model.CompatibilityReport
import io.github.daepilot.core.model.DaemonStatus
import io.github.daepilot.ui.Format
import io.github.daepilot.ui.RepairState
import io.github.daepilot.ui.RepairStep
import io.github.daepilot.ui.RepairStepStatus
import io.github.daepilot.ui.theme.LocalDaeGlassPalette

@Composable
fun DiagnosticsDialog(
    report: CompatibilityReport?,
    status: DaemonStatus?,
    loading: Boolean,
    onRun: () -> Unit,
    onDismiss: () -> Unit,
    alerts: LogAlerts? = null,
    onRepair: (() -> Unit)? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("诊断") },
        text = {
            val scroll = rememberScrollState()
            Box {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp)
                        .verticalScroll(scroll),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (status != null) {
                        NetworkSection(status, alerts)
                        HorizontalDivider()
                        Text("兼容性", style = MaterialTheme.typography.titleSmall)
                    }
                    if (loading) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Text("正在检查…", modifier = Modifier.padding(start = 12.dp))
                        }
                    } else if (report == null) {
                        Text("尚未运行兼容性检查。检查需要 root 权限。")
                    } else {
                        CheckRow("Root 权限", report.rootAvailable, if (report.rootAvailable) "已授权" else "未授权")
                        val moduleDrift = report.moduleInstalled &&
                            report.moduleVersion != null &&
                            report.moduleVersion.trim().removePrefix("v") !=
                            BuildConfig.MODULE_VERSION.trim().removePrefix("v")
                        CheckRow(
                            "Magisk 模块",
                            report.moduleInstalled && !moduleDrift,
                            when {
                                !report.moduleInstalled -> "未安装"
                                moduleDrift -> "已安装 ${report.moduleVersion}，App 内置 v${BuildConfig.MODULE_VERSION}"
                                else -> "已安装 ${report.moduleVersion ?: ""}".trim()
                            },
                        )
                        CheckRow(
                            "dae 二进制",
                            report.daeBinaryPresent,
                            report.daeVersion ?: if (report.daeBinaryPresent) "存在" else "缺失",
                        )
                        CheckRow(
                            "内核版本",
                            report.kernelOk,
                            "${report.kernelRelease.ifBlank { "未知" }}（建议 5.15+）",
                        )
                        CheckRow("BTF", report.btfPresent, "/sys/kernel/btf/vmlinux")
                        CheckRow("cgroup v2", report.cgroup2Mounted, "cgroup connect 钩子")
                        report.pnameRouting?.let { live ->
                            CheckRow(
                                "pname 进程分流",
                                live,
                                if (live) "cgroup 钩子已挂载" else "钩子挂载失败，分应用绕过不生效",
                            )
                        }
                        CheckRow("BPF JIT", report.bpfJitEnabled, "eBPF 执行")
                        CheckRow("可用内存", report.memoryOk, "${report.memAvailableMb} MB（最低 150 MB）")
                        CheckRow(
                            "SELinux",
                            true,
                            report.selinuxMode.ifBlank { "未知" },
                        )
                        if (report.conflicts.isNotEmpty()) {
                            HorizontalDivider()
                            Text("冲突", style = MaterialTheme.typography.titleSmall)
                            report.conflicts.forEach {
                                Text(
                                    "· $it",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                            Text(
                                "请先停止 box / Clash 等其它透明代理，二者不能同时接管流量。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        report.note
                            ?.takeIf { it.isNotBlank() && it != status?.lastError }
                            ?.let { note ->
                                HorizontalDivider()
                                Text(
                                    note,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                    }
                }
            if (scroll.canScrollForward) {
                // The panel clips hard at 460 dp; the fade says the list continues.
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(28.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Transparent,
                                    MaterialTheme.colorScheme.surfaceContainerHigh,
                                ),
                            ),
                        ),
                )
            }
            }
        },
        confirmButton = {
            Row {
                onRepair?.let { repair ->
                    TextButton(onClick = repair) { Text("一键修复") }
                }
                TextButton(onClick = onRun) { Text("重新检查") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        },
    )
}

@Composable
fun RepairDialog(
    state: RepairState,
    onDismiss: () -> Unit,
) {
    if (!state.running && state.steps.isEmpty()) return
    AlertDialog(
        onDismissRequest = { if (!state.running) onDismiss() },
        title = { Text(if (state.running) "正在修复环境" else "环境修复完成") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                if (state.running) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                        )
                        Text(
                            "正在检查模块、重下发配置并重启数据面…",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(start = 10.dp),
                        )
                    }
                }
                state.steps.forEach { step -> RepairRow(step) }
                if (state.needsReboot) {
                    Text(
                        "模块已更新，建议重启设备让开机服务也切换到新版本。",
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalDaeGlassPalette.current.warning,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, enabled = !state.running) {
                Text(if (state.running) "修复中" else "完成")
            }
        },
    )
}

@Composable
private fun RepairRow(step: RepairStep) {
    val palette = LocalDaeGlassPalette.current
    val color = when (step.status) {
        RepairStepStatus.OK -> palette.success
        RepairStepStatus.WARN -> palette.warning
        RepairStepStatus.FAILED -> MaterialTheme.colorScheme.error
        RepairStepStatus.SKIPPED -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val label = when (step.status) {
        RepairStepStatus.OK -> "完成"
        RepairStepStatus.WARN -> "需处理"
        RepairStepStatus.FAILED -> "失败"
        RepairStepStatus.SKIPPED -> "跳过"
    }
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier
                .padding(top = 5.dp)
                .size(6.dp)
                .clip(CircleShape)
                .background(color),
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(step.label, style = MaterialTheme.typography.bodyMedium)
            if (step.detail.isNotBlank()) {
                Text(
                    step.detail,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                )
            }
        }
        Text(label, style = MaterialTheme.typography.labelSmall, color = color)
    }
}

@Composable
private fun NetworkSection(status: DaemonStatus, alerts: LogAlerts?) {
    Text("网络", style = MaterialTheme.typography.titleSmall)
    val iface = listOfNotNull(
        status.wan?.takeIf { it.isNotBlank() },
        status.wanIp?.takeIf { it.isNotBlank() },
    ).joinToString(" · ").ifBlank { "—" }
    NetworkRow("接口", iface)
    val lan = status.lan?.takeIf { it.isNotBlank() }
    if (lan != null || status.lanHook == "failed") {
        val failed = status.lanHook == "failed"
        NetworkRow(
            "热点共享",
            if (failed) {
                "接口绑定失败，仅本机代理"
            } else {
                listOfNotNull(lan, status.lanClients?.let { "$it 台设备" }).joinToString(" · ")
            },
            error = failed,
        )
    }
    NetworkRow("DNS", status.dns?.takeIf { it.isNotBlank() } ?: "—")
    NetworkRow(
        "DNS 模式",
        if (status.dnsMode == "proxy") "国内解析经代理（蜂窝）" else "直连",
    )
    NetworkRow(
        "IPv6",
        if (status.ipv6Mode == "blocked") "已阻止（节点 IPv4）" else "允许",
    )
    NetworkRow("节点", status.node?.takeIf { it.isNotBlank() } ?: "—")
    alerts?.certificateFailures?.takeIf { it > 0 }?.let { count ->
        val expiredAt = Format.rfc3339(alerts.certificateExpiredAt)
        val detail = when {
            expiredAt != null -> "$count 次失败，证书已于 $expiredAt 过期"
            alerts.expiredCertificates > 0 -> "$count 次失败，证书不在有效期内"
            else -> "$count 次失败，自签名或名称不匹配"
        }
        NetworkRow("节点证书", detail, error = true)
    }
    status.restarts?.takeIf { it > 0 }?.let { count ->
        NetworkRow(
            "自动重启",
            listOfNotNull(
                "$count 次",
                status.lastRestart?.takeIf { it.isNotBlank() },
            ).joinToString(" · "),
        )
    }
    status.bypassUidCount?.let { count ->
        NetworkRow("应用绕过", "$count 个应用已标记")
    }
    status.lastError?.takeIf { it.isNotBlank() }?.let {
        NetworkRow("最近错误", it, error = true)
    }
}

@Composable
private fun NetworkRow(label: String, value: String, error: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(58.dp),
        )
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun CheckRow(label: String, ok: Boolean, detail: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            if (ok) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = if (ok) LocalDaeGlassPalette.current.success else MaterialTheme.colorScheme.error,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(
                detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
