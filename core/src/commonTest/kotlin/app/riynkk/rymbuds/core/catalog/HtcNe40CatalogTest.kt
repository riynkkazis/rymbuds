package app.riynkk.rymbuds.core.catalog

import app.riynkk.rymbuds.core.link.Device
import kotlin.test.Test
import kotlin.test.assertEquals

class HtcNe40CatalogTest {
    @Test
    fun recognizesExactHtcNe40NameIgnoringCaseAndOuterWhitespace() {
        for (name in listOf("HTC NE40", "htc ne40", " HTC-NE40 ", "HTC_NE40")) {
            val model = Catalog.model(Device(name, "00:11:22:33:44:55", connected = true))
            assertEquals(Family.HtcNe40, model.family, "Unexpected family for '$name'")
            assertEquals(Support.Battery, model.support, "Verified BLE battery protocol should report Battery support")
        }
    }

    @Test
    fun doesNotMatchSimilarButDifferentDeviceNames() {
        for (name in listOf("HTC NE400", "HTC NE4", "NE40", "HTC earbuds")) {
            val model = Catalog.model(Device(name, "00:11:22:33:44:55", connected = true))
            assertEquals(Family.None, model.family, "Unexpected HTC match for '$name'")
        }
    }
}
