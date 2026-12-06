package io.github.daepilot.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import io.github.daepilot.ui.theme.LocalDaeGlassPalette

@Composable
fun RootSetupCard(
    requesting: Boolean,
    message: String?,
    onRequest: () -> Unit,
) {
    SetupNotice(
        title = "需要 Root",
        body = "在 Magisk / KernelSU 中授权后继续",
        error = message?.takeIf { !it.startsWith("已获得") },
        actionLabel = if (requesting) "等待中" else "授权",
        loading = requesting,
        onAction = onRequest,
    )
}

@Composable
fun ModuleDriftCard(
    installed: String?,
    expected: String,
    repairing: Boolean,
    onRepair: () -> Unit,
) {
    SetupNotice(
        title = "模块需要更新",
        body = "已安装 ${installed ?: "未知"} · App 内置 v$expected",
        error = null,
        actionLabel = if (repairing) "修复中" else "修复",
        loading = repairing,
        onAction = onRepair,
    )
}

@Composable
fun ModuleSetupCard(
    installing: Boolean,
    onInstall: () -> Unit,
) {
    SetupNotice(
        title = "安装模块",
        body = "写入 dae 与规则数据",
        error = null,
        actionLabel = if (installing) "安装中" else "安装",
        loading = installing,
        onAction = onInstall,
    )
}

@Composable
private fun SetupNotice(
    title: String,
    body: String,
    error: String?,
    actionLabel: String,
    loading: Boolean,
    onAction: () -> Unit,
) {
    GlassSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        contentPadding = PaddingValues(0.dp),
        spacing = 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(LocalDaeGlassPalette.current.warning),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(
                    error ?: body,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (error != null) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.padding(top = 1.dp),
                )
            }
            TextButton(onClick = onAction, enabled = !loading) {
                if (loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 1.5.dp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                } else {
                    Text(actionLabel, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
