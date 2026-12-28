package app.riynkk.rymbuds.core.jieli

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlin.test.Test
import kotlin.test.assertEquals

class JieliBudsTest {
    @Test
    fun keepsBluetoothNameAsModelBeforeProtocolDetailsArrive() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val buds = JieliBuds("VIVAN Infinity GT2s", scope, { error("Connection must not be opened") })
            assertEquals("VIVAN Infinity GT2s", buds.state.value.name)
            assertEquals("VIVAN Infinity GT2s", buds.state.value.model)
            buds.close()
        } finally {
            scope.cancel()
        }
    }
}
