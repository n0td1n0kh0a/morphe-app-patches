package me.toidicakhia.patches.locket.camera

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.matchSingle
import me.toidicakhia.patches.locket.LocketCameraModeSelectorFingerprint
import me.toidicakhia.patches.locket.LocketCategories
import me.toidicakhia.patches.locket.locketMarkerPatch

/** Lets the pill see Locket's photo/video switch, which sits in the same place. */
private val locketZoomPillModeSwitchPatch = patch {
    extendWith("extensions/extension.mpe")

    execute {
        LocketCameraModeSelectorFingerprint.matchSingle().method.addInstructions(0, """
            invoke-static/range {p0 .. p0}, Lme/toidicakhia/extension/locket/camera/LocketZoomPill;->modeSwitch(Ljava/lang/Object;)Ljava/lang/Object;
            move-result-object p0
            check-cast p0, La5a;
        """.trimIndent())
    }
}

@Suppress("unused")
val locketZoomPillPatch = locketMarkerPatch(
    name = "Three-stop zoom pill",
    description = "Adds a bottom-center camera zoom pill with exactly three ratios editable in Locket Extra.",
    category = LocketCategories.CAMERA,
    markMethod = "markZoomPillPatchApplied",
    default = false,
    extraDependencies = listOf(locketZoomPickerPatch, locketZoomPillModeSwitchPatch),
)

@Suppress("unused")
val locketHideCornerZoomPatch = locketMarkerPatch(
    name = "Hide corner zoom button",
    description = "Hides the native corner zoom button.",
    category = LocketCategories.CAMERA,
    markMethod = "markHideCornerZoomPatchApplied",
    default = false,
    extraDependencies = listOf(locketZoomPickerPatch),
)
