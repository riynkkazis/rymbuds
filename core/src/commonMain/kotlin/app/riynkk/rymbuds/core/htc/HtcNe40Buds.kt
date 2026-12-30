package app.riynkk.rymbuds.core.htc

import app.riynkk.rymbuds.core.BasicBuds
import app.riynkk.rymbuds.core.model.Buds
import app.riynkk.rymbuds.core.model.Change
import app.riynkk.rymbuds.core.model.BudsState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow

/**
 * HTC NE40 integration boundary.
 *
 * This driver deliberately exposes only Android's standard connection and battery observations until the NE40's
 * vendor protocol has been captured and verified. It does not send guessed BLE/SPP commands or advertise controls
 * that have not been proven to work.
 */
class HtcNe40Buds(
    name: String,
    scope: CoroutineScope,
    look: suspend () -> Pair<Boolean, Int?>,
) : Buds {
    private val systemDriver = BasicBuds(name, scope, look)

    init {
        systemDriver.start()
    }

    override val state: StateFlow<BudsState> get() = systemDriver.state

    override suspend fun refresh() = systemDriver.refresh()

    override suspend fun apply(change: Change) = systemDriver.apply(change)

    override fun close() = systemDriver.close()
}
