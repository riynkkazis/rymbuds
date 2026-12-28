package app.riynkk.rymbuds.core.catalog

import app.riynkk.rymbuds.core.link.Device
import kotlin.test.Test
import kotlin.test.assertEquals

class VivanInfinityGt2sTest {
    @Test
    fun usesBasicDriverUntilItsControlProtocolIsVerified() {
        val model = Catalog.model(Device("VIVAN Infinity GT2s", "00:11:22:33:44:55", true))
        assertEquals(Support.Basic, model.support)
        assertEquals(Family.Basic, model.family)
    }
}
