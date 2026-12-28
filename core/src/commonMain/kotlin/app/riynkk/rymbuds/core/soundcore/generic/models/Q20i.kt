package app.riynkk.rymbuds.core.soundcore.generic.models

import app.riynkk.rymbuds.core.soundcore.generic.ClassicSound
import app.riynkk.rymbuds.core.soundcore.generic.EqSetup
import app.riynkk.rymbuds.core.soundcore.generic.EqWrite
import app.riynkk.rymbuds.core.soundcore.generic.Piece
import app.riynkk.rymbuds.core.soundcore.generic.Scale
import app.riynkk.rymbuds.core.soundcore.generic.SoundcoreModel

/** Q20i headphones (A3004). */
val A3004 = SoundcoreModel(
    code = "A3004",
    name = "Q20i",
    layout = listOf(
        Piece.SingleBattery,
        Piece.Firmware,
        Piece.Serial,
        Piece.Eq(1, 10),
        Piece.Sound(4),
    ),
    battery = Scale(5),
    // Cancelling comes in one kind only on these.
    sound = ClassicSound(ClassicSound.ALL_MODES),
    equalizer = EqSetup(EqSetup.PRESETS, EqWrite.Drc),
)
