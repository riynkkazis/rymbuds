package app.riynkk.rymbuds.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import app.riynkk.rymbuds.ui.blocks.Graphite
import app.riynkk.rymbuds.ui.blocks.Pearl
import app.riynkk.rymbuds.ui.blocks.drawHeadphones
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test

/** The drawn devices at each step of opening, in both looks, for checking them by eye. Only with SHOTS_DIR set. */
class ArtShots {
    @Test
    fun drawPresets() {
        val dir = System.getenv("SHOTS_DIR")?.let(::File) ?: return
        dir.mkdirs()
        val presets = app.riynkk.rymbuds.core.soundcore.A3947.PRESETS
        for (theme in listOf(app.riynkk.rymbuds.ui.theme.ThemeChoice.Dark, app.riynkk.rymbuds.ui.theme.ThemeChoice.Light)) {
            ImageComposeScene(412 * 2, 1180 * 2, Density(2f)) {
                app.riynkk.rymbuds.ui.theme.BudsTheme(theme) {
                    Column(
                        Modifier.background(app.riynkk.rymbuds.ui.theme.LocalPalette.current.background).padding(16.dp),
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp),
                    ) {
                        presets.chunked(2).forEachIndexed { row, pair ->
                            Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
                                pair.forEachIndexed { i, (name, tenths) ->
                                    app.riynkk.rymbuds.ui.blocks.PresetTile(row * 2 + i, name, tenths.take(8).map { it / 10.0 }, chosen = name == "Acoustic", modifier = Modifier.weight(1f), showCurve = false) {}
                                }
                            }
                        }
                    }
                }
            }.use { scene ->
                var t = 0L
                repeat(10) { scene.render(t); t += 100_000_000L }
                File(dir, "presets-${theme.name.lowercase()}.png").writeBytes(scene.render(t).encodeToData(EncodedImageFormat.PNG)!!.bytes)
            }
        }
    }

    @Test
    fun drawEarPrint() {
        val dir = System.getenv("SHOTS_DIR")?.let(::File) ?: return
        dir.mkdirs()
        ImageComposeScene(1400 * 2, 640 * 2, Density(2f)) {
            Column {
                for (theme in listOf(app.riynkk.rymbuds.ui.theme.ThemeChoice.Dark, app.riynkk.rymbuds.ui.theme.ThemeChoice.Light)) {
                    app.riynkk.rymbuds.ui.theme.BudsTheme(theme) {
                        Row(Modifier.background(app.riynkk.rymbuds.ui.theme.LocalPalette.current.background)) {
                            app.riynkk.rymbuds.ui.blocks.FingerprintEar(0f, size = 280.dp)
                            app.riynkk.rymbuds.ui.blocks.FingerprintEar(0.4f, size = 280.dp, listening = true)
                            app.riynkk.rymbuds.ui.blocks.FingerprintEar(0.75f, size = 280.dp, mirrored = true)
                            app.riynkk.rymbuds.ui.blocks.FingerprintEar(1f, size = 280.dp, done = true)
                            app.riynkk.rymbuds.ui.blocks.FingerprintEar(1f, size = 280.dp, done = true, mirrored = true)
                        }
                    }
                }
            }
        }.use { scene ->
            var t = 0L
            repeat(40) { scene.render(t); t += 100_000_000L }
            File(dir, "earprint.png").writeBytes(scene.render(t).encodeToData(EncodedImageFormat.PNG)!!.bytes)
        }
    }

    @Test
    fun compareCase() {
        val dir = System.getenv("SHOTS_DIR")?.let(::File) ?: return
        dir.mkdirs()
        ImageComposeScene(1200 * 2, 640 * 2, Density(2f)) {
            Column {
                for (theme in listOf(app.riynkk.rymbuds.ui.theme.ThemeChoice.Light, app.riynkk.rymbuds.ui.theme.ThemeChoice.Dark)) {
                    app.riynkk.rymbuds.ui.theme.BudsTheme(theme) {
                        Row(Modifier.background(app.riynkk.rymbuds.ui.theme.LocalPalette.current.background)) {
                            for (soft in listOf(false, true)) for (connected in listOf(false, true)) {
                                app.riynkk.rymbuds.ui.blocks.CaseHero(
                                    connected, app.riynkk.rymbuds.core.model.ListeningMode.NoiseCancelling, leftOut = true, rightOut = true,
                                    modifier = Modifier.size(300.dp, 320.dp), height = 320.dp, still = true, soft = soft,
                                )
                            }
                        }
                    }
                }
            }
        }.use { scene ->
            var t = 0L
            repeat(30) { scene.render(t); t += 100_000_000L }
            File(dir, "compare.png").writeBytes(scene.render(t).encodeToData(EncodedImageFormat.PNG)!!.bytes)
        }
    }

    @Test
    fun drawDevices() {
        val dir = System.getenv("SHOTS_DIR")?.let(::File) ?: return
        dir.mkdirs()
        val teal = Color(0xFF3DD5C3)
        ImageComposeScene(1500 * 2, 640 * 2, Density(2f)) {
            Column {
                for ((finish, bg, dark) in listOf(Triple(Pearl, Color(0xFFF5F7F8), false), Triple(Graphite, Color(0xFF0C0F12), true))) {
                    Row(Modifier.background(bg)) {
                        for (open in listOf(0f, 1f)) {
                            Canvas(Modifier.size(300.dp, 320.dp)) { drawHeadphones(finish, open, 0f, if (open > 0.9f) teal else Color.Transparent, dark) }
                        }
                    }
                }
            }
        }.use { scene ->
            File(dir, "art.png").writeBytes(scene.render().encodeToData(EncodedImageFormat.PNG)!!.bytes)
        }
    }
}
