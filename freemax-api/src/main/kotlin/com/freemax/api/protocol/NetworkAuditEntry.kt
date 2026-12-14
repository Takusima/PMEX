package com.freemax.api.protocol

/**
 * Metadata for an outgoing request created by PMEX.
 *
 * Payload values are deliberately never included. Only protocol field names and byte counts
 * are retained so the local audit cannot become a second copy of messages or credentials.
 */
data class NetworkAuditEntry(
    val id: Long,
    val timestampMs: Long,
    val host: String,
    val path: String,
    val method: String,
    val transport: String,
    val operation: String,
    val opcode: Int?,
    val fieldNames: List<String>,
    val byteCount: Long,
    val outcome: String,
    val responseCode: Int? = null
)

/** Extracts field names only; scalar values are inspected for type but never converted or stored. */
object NetworkAuditFields {
    fun collect(groups: List<Pair<String, Map<String, Any?>?>>): List<String> {
        val fields = linkedSetOf<String>()

        fun visit(prefix: String, value: Any?, depth: Int) {
            val map = value as? Map<*, *> ?: return
            map.entries.take(32).forEach { (rawKey, child) ->
                val key = rawKey as? String ?: return@forEach
                if (!key.matches(Regex("[A-Za-z0-9_.-]{1,48}"))) return@forEach
                val path = if (prefix.isBlank()) key else "$prefix.$key"
                fields += path
                if (depth >= 2) return@forEach
                when (child) {
                    is Map<*, *> -> visit(path, child, depth + 1)
                    is List<*> -> child.take(3).forEach { item ->
                        visit("$path[]", item, depth + 1)
                    }
                }
            }
        }

        groups.forEach { (prefix, value) -> visit(prefix, value, 0) }
        return fields.take(48)
    }
}
