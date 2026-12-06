package io.github.daepilot.core.config

import io.github.daepilot.core.model.AppSnapshot
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class ConfigBackup(
    val version: Int = CURRENT_VERSION,
    val exportedAt: Long = System.currentTimeMillis(),
    val snapshot: AppSnapshot,
) {
    companion object {
        const val CURRENT_VERSION = 1

        private val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            prettyPrint = true
        }

        fun encode(snapshot: AppSnapshot, exportedAt: Long = System.currentTimeMillis()): String =
            json.encodeToString(
                serializer(),
                ConfigBackup(
                    version = CURRENT_VERSION,
                    exportedAt = exportedAt,
                    snapshot = snapshot,
                ),
            )

        fun decode(raw: String): AppSnapshot {
            val trimmed = raw.trim()
            require(trimmed.isNotEmpty()) { "配置文件为空" }
            val parsedBackup = runCatching {
                json.decodeFromString(serializer(), trimmed)
            }.getOrNull()
            if (parsedBackup != null) {
                require(parsedBackup.version <= CURRENT_VERSION) {
                    "不支持的备份版本：v${parsedBackup.version}"
                }
                return parsedBackup.snapshot
            }
            return runCatching {
                json.decodeFromString(AppSnapshot.serializer(), trimmed)
            }.getOrElse { error ->
                throw IllegalArgumentException("无法解析备份文件：${error.message ?: "格式错误"}", error)
            }
        }
    }
}
