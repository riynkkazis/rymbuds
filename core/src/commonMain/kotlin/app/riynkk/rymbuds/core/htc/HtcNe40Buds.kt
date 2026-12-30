package app.riynkk.rymbuds.core.htc

import app.riynkk.rymbuds.core.BasicBuds
import app.riynkk.rymbuds.core.TryingBuds
import app.riynkk.rymbuds.core.jieli.JieliBuds
import app.riynkk.rymbuds.core.jieli.NotJieli
import app.riynkk.rymbuds.core.link.Connection
import app.riynkk.rymbuds.core.model.Buds
import kotlinx.coroutines.CoroutineScope

/**
 * HTC NE40 driver with a guarded JieLi RCSP capability probe.
 *
 * The HTC companion APK bundles JieLi accessory/charging-case components. That is a useful
 * protocol lead, but not proof that every NE40 firmware speaks RCSP. Try the documented
 * RCSP login first; only expose its EQ/touch/game controls after the earbuds accept login.
 * If login is rejected, fall back to Android's safe connection/battery observations.
 */
class HtcNe40Buds(
    name: String,
    scope: CoroutineScope,
    open: suspend () -> Connection,
    look: suspend () -> Pair<Boolean, Int?>,
    log: (String) -> Unit = {},
) : Buds {
    private val driver = TryingBuds(
        scope = scope,
        tryFirst = { verdict ->
            JieliBuds(
                name, scope,
                open = {
                    try { open() } catch (e: Exception) {
                        throw NotJieli("NE40 control channel unavailable: ${e.message}")
                    }
                },
                log = log,
                verdict = verdict,
            ).also { it.start() }
        },
        fallback = {
            BasicBuds(name, scope, look).also { it.start() }
        },
        remember = { accepted ->
            log(if (accepted) "HTC NE40 accepted JieLi RCSP login; vendor controls enabled" else "HTC NE40 rejected JieLi RCSP login; using safe system controls")
        },
    )

    override val state get() = driver.state
    override suspend fun refresh() = driver.refresh()
    override suspend fun apply(change: app.riynkk.rymbuds.core.model.Change) = driver.apply(change)
    override fun watch(on: Boolean) = driver.watch(on)
    override suspend fun fitTest() = driver.fitTest()
    override suspend fun ring(left: Boolean, right: Boolean) = driver.ring(left, right)
    override fun close() = driver.close()
}
