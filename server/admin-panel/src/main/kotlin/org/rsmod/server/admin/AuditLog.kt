package org.rsmod.server.admin

import com.fasterxml.jackson.databind.ObjectMapper
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption.APPEND
import java.nio.file.StandardOpenOption.CREATE

data class AuditEntry(
    val atMillis: Long,
    val action: String,
    val detail: String,
    val ok: Boolean,
    val result: String,
)

/** Every panel action, one JSON object per line in `.data/admin/audit.log`. */
class AuditLog(private val file: Path) {
    @Synchronized
    fun record(action: String, detail: String, ok: Boolean, result: String) {
        val node = mapper.createObjectNode()
        node.put("atMillis", System.currentTimeMillis())
        node.put("action", action)
        node.put("detail", detail)
        node.put("ok", ok)
        node.put("result", result)
        Files.createDirectories(file.parent)
        Files.writeString(file, mapper.writeValueAsString(node) + "\n", CREATE, APPEND)
    }

    /** The newest [limit] entries, newest first. */
    @Synchronized
    fun recent(limit: Int = 300): List<AuditEntry> {
        if (!Files.exists(file)) {
            return emptyList()
        }
        return Files.readAllLines(file)
            .takeLast(limit)
            .mapNotNull { line ->
                try {
                    val node = mapper.readTree(line)
                    AuditEntry(
                        atMillis = node.get("atMillis").asLong(),
                        action = node.get("action").asText(),
                        detail = node.get("detail")?.asText().orEmpty(),
                        ok = node.get("ok")?.asBoolean() ?: true,
                        result = node.get("result")?.asText().orEmpty(),
                    )
                } catch (_: Exception) {
                    null
                }
            }
            .reversed()
    }

    private companion object {
        val mapper = ObjectMapper()
    }
}
