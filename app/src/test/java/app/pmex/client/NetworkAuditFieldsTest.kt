package app.pmex.client

import com.freemax.api.protocol.NetworkAuditFields
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkAuditFieldsTest {
    @Test
    fun recordsNestedFieldNamesWithoutPayloadValues() {
        val fields = NetworkAuditFields.collect(
            listOf(
                "auth" to mapOf("token" to "VERY_SECRET_TOKEN", "viewerId" to 42L),
                "payload" to mapOf(
                    "message" to mapOf(
                        "text" to "private message body",
                        "elements" to listOf(mapOf("type" to "link", "url" to "https://private.example/path"))
                    )
                )
            )
        )

        assertTrue(fields.contains("auth.token"))
        assertTrue(fields.contains("payload.message.text"))
        assertTrue(fields.contains("payload.message.elements[].url"))
        assertFalse(fields.any { it.contains("VERY_SECRET_TOKEN") })
        assertFalse(fields.any { it.contains("private message body") })
        assertFalse(fields.any { it.contains("private.example") })
    }

    @Test
    fun ignoresUnsafeFieldNames() {
        val fields = NetworkAuditFields.collect(
            listOf("payload" to mapOf("safe_key" to "value", "token\nleak" to "secret"))
        )

        assertTrue(fields.contains("payload.safe_key"))
        assertFalse(fields.any { it.contains("token") })
    }
}
