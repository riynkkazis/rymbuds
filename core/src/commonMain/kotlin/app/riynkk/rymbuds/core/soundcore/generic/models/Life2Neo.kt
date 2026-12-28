package app.riynkk.rymbuds.core.soundcore.generic.models

import app.riynkk.rymbuds.core.model.Toggle
import app.riynkk.rymbuds.core.soundcore.generic.EqSetup
import app.riynkk.rymbuds.core.soundcore.generic.EqWrite
import app.riynkk.rymbuds.core.soundcore.generic.Piece
import app.riynkk.rymbuds.core.soundcore.generic.Scale
import app.riynkk.rymbuds.core.soundcore.generic.SoundcoreModel

/** Life 2 Neo headphones (A3033). */
val A3033 = SoundcoreModel(
    code = "A3033",
    name = "Life 2 Neo",
    layout = listOf(
        Piece.SingleBattery,
        Piece.Eq(1, 8),
        Piece.Firmware,
        Piece.Serial,
        Piece.Switch(Toggle.WearDetection),
    ),
    battery = Scale(5),
    equalizer = EqSetup(EqSetup.PRESETS, EqWrite.Plain),
    switches = mapOf(Toggle.WearDetection to SoundcoreModel.WEARING_DETECTION),
)
