/*
 * Copyright (C) 2026 toidicakhia
 *
 * This file is part of morphe-app-patches.
 *
 * morphe-app-patches is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * morphe-app-patches is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with morphe-app-patches.  If not, see <https://www.gnu.org/licenses/>.
 */
package me.toidicakhia.patches.locket.fixes

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.fieldAccess
import app.morphe.patcher.patch.*
import app.morphe.patcher.string
import app.morphe.patcher.util.matchSingle
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ThreeRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import me.toidicakhia.patches.locket.LocketCameraLayoutFingerprint
import me.toidicakhia.patches.locket.LocketCaptureFooterFingerprint
import me.toidicakhia.patches.locket.LocketCategories
import me.toidicakhia.patches.locket.LocketHistoryGridHostFingerprint
import me.toidicakhia.patches.locket.LocketHistoryViewerLayoutFingerprint
import me.toidicakhia.patches.locket.LocketMainActivityOnCreateFingerprint
import me.toidicakhia.patches.locket.LocketShutterRowFingerprint
import me.toidicakhia.patches.locket.extractArgRegister
import me.toidicakhia.patches.locket.findDeadLowLocalRegister
import me.toidicakhia.patches.locket.isLocalRegisterDeadAfter
import me.toidicakhia.patches.locket.isRegisterClobbered
import me.toidicakhia.patches.shared.Constants.LOCKET_COMPATIBILITY
import me.toidicakhia.patches.util.localRegisterCountOrNull
import org.w3c.dom.Document
import org.w3c.dom.Element

private const val LANDSCAPE = "Lme/toidicakhia/extension/locket/ui/LocketLandscapeMode;"
private const val SCREEN = "Lme/toidicakhia/extension/locket/ui/LocketLandscapeScreen;"
private const val CLOSED_REPLY_BAR = "history-reply-closed-bar"
private const val HISTORY_GRID = "history-grid"
private const val RECIPIENT_STRIP = "recipient-strip"
private const val MAIN_ACTIVITY = "com.locket.app.MainActivity"
private const val FLOAT_BITS_20_DP = 0x41a00000
private const val FLOAT_BITS_24_5_DP = 0x41c40000
private const val FLOAT_BITS_46_DP = 0x42380000
private const val FLOAT_BITS_49_DP = 0x42440000
private const val FLOAT_BITS_0_35 = 0x3eb33333

private object HomeNavigationFingerprint : Fingerprint(
    definingClass = "Lcg;",
    name = "invoke",
    parameters = listOf("Ljava/lang/Object;", "Ljava/lang/Object;"),
    returnType = "Ljava/lang/Object;",
)

/** `Modifier.testTag(tag)`. */
private object TestTagFingerprint : Fingerprint(
    definingClass = "Ledh;",
    name = "g0",
    parameters = listOf("La5a;", "Ljava/lang/String;"),
    returnType = "La5a;",
)

/** `AnimatedContent(targetState, modifier, transitionSpec, label, ...)`. */
private object AnimatedContentFingerprint : Fingerprint(
    definingClass = "Lko9;",
    name = "d",
    parameters = listOf("Ljava/lang/Object;", "La5a;", "Lvj5;", "Ljava/lang/String;", "Ldc3;", "Lso6;", "I", "I"),
    returnType = "V",
)

/** Content of the Memories, camera and Chats pages. */
private object HomePageFingerprint : Fingerprint(
    definingClass = "Lhu7;",
    name = "f",
    parameters = listOf("Ljava/lang/Object;", "Ljava/lang/Object;", "Ljava/lang/Object;", "Ljava/lang/Object;"),
    returnType = "Ljava/lang/Object;",
)

/** Every sheet Locket slides up, including the profile menu and its settings. */
private object SheetFingerprint : Fingerprint(
    definingClass = "Lx19;",
    name = "a",
    parameters = listOf("Ljava/lang/Object;", "Ljava/lang/Object;", "Ljava/lang/Object;"),
    returnType = "Ljava/lang/Object;",
)

/** Header over all home pages. */
private object HomeHeaderFingerprint : Fingerprint(
    definingClass = "Ljh9;",
    filters = listOf(string("home-friends-filter")),
)

/** One photo in the History viewer. */
private object HistoryCardFingerprint : Fingerprint(
    definingClass = "Lgl7;",
    filters = listOf(string("history-card-photo")),
)

/** What the History viewer shows over its photos. */
private object HistoryReplyFingerprint : Fingerprint(
    definingClass = "Lno7;",
    filters = listOf(string(CLOSED_REPLY_BAR)),
)

/** Camera screen, which turns its icons by the device rotation kept in the camera state. */
private object CameraIconRotationFingerprint : Fingerprint(
    definingClass = "Lqk2;",
    filters = listOf(fieldAccess(definingClass = "Lt72;", name = "n", type = "I")),
)

/** Memories Day Viewer (`BoxWithConstraints` lambda in `xm8.java`). */
private object MemoriesDayViewerFingerprint : Fingerprint(
    definingClass = "Lrm8;",
    name = "a",
    parameters = listOf("Ljava/lang/Object;", "Ljava/lang/Object;", "Ljava/lang/Object;"),
    returnType = "Ljava/lang/Object;",
    filters = listOf(string("journal-zoomed-photo")),
)

/** Sheet stack scale graphicsLayer lambda (`Lkp;` case 5). */
private object SheetStackScaleFingerprint : Fingerprint(
    definingClass = "Lkp;",
    name = "invoke",
    parameters = listOf("Ljava/lang/Object;"),
    returnType = "Ljava/lang/Object;",
    filters = listOf(fieldAccess(definingClass = "Lqhe;", name = "e", type = "Lb5b;")),
)

/** Sheet stack dim scrim draw lambda (`La29;`). */
private object SheetStackDimFingerprint : Fingerprint(
    definingClass = "La29;",
    name = "invoke",
    parameters = listOf("Ljava/lang/Object;"),
    returnType = "Ljava/lang/Object;",
    filters = listOf(fieldAccess(definingClass = "Lqhe;", name = "e", type = "Lb5b;")),
)

/** Review screen recipient strip `LazyRow` (`Lv2e;` lambda inside `c3e.java`). */
private object RecipientStripFingerprint : Fingerprint(
    definingClass = "Lv2e;",
    name = "invoke",
    parameters = listOf("Ljava/lang/Object;", "Ljava/lang/Object;"),
    returnType = "Ljava/lang/Object;",
    filters = listOf(string(RECIPIENT_STRIP)),
)

/** Review screen recipient strip scroll-centering helper (`Lc3e;->c`). */
private object RecipientStripScrollFingerprint : Fingerprint(
    definingClass = "Lc3e;",
    name = "c",
    parameters = listOf("Lza4;", "Lgz8;", "Lep3;", "F", "I"),
    returnType = "V",
)

/** Review screen top bar with the "Send to..." header and Save/Download button (`Ltl2;->d`). */
private object SendHeaderFingerprint : Fingerprint(
    definingClass = "Ltl2;",
    name = "d",
    parameters = listOf(
        "Z",
        "F",
        "Lkotlin/jvm/functions/Function0;",
        "Lkotlin/jvm/functions/Function0;",
        "Lkotlin/jvm/functions/Function0;",
        "Z",
        "Ldc3;",
        "Ldc3;",
        "Z",
        "Z",
        "Z",
        "Lkotlin/jvm/functions/Function0;",
        "Lkotlin/jvm/functions/Function0;",
        "Lso6;",
        "I",
        "I",
    ),
    returnType = "V",
)

@Suppress("unused")
val locketLandscapeModePatch = patch(
    name = "Landscape Mode Unlock",
    description = "Follows system Auto-Rotate and lays Locket out for a phone held sideways: camera, send screen, " +
        "History, Memories and Chats get controls on both sides, and the profile menu and Locket Extra open in two " +
        "panes. Applied at APK build time.",
    default = false,
) {
    compatibleWith(LOCKET_COMPATIBILITY)
    category(LocketCategories.SYSTEM)
    extendWith("extensions/extension.mpe")

    execute {
        document("AndroidManifest.xml").use(::keepMainActivityOnRotation)
        LocketMainActivityOnCreateFingerprint.matchSingle().method.addInstruction(
            1, "invoke-static/range {p0 .. p0}, $LANDSCAPE->install(Landroid/app/Activity;)V",
        )
        hookTestTag(TestTagFingerprint.matchSingle().method)
        hookAnimatedContent(AnimatedContentFingerprint.matchSingle().method)
        hookHomePages(HomePageFingerprint.matchSingle().method)
        hookCameraLayout(LocketCameraLayoutFingerprint.matchSingle().method)
        hookCameraFooter(LocketCaptureFooterFingerprint.matchSingle().method)
        hookShutter(LocketShutterRowFingerprint.matchSingle().method)
        hookIconRotation(CameraIconRotationFingerprint.matchSingle().method)
        hookHistoryRoute(HomeNavigationFingerprint.matchSingle().method)
        hookSheets(SheetFingerprint.matchSingle().method)
        hookSheetStackScale(SheetStackScaleFingerprint.matchSingle().method)
        hookSheetStackDim(SheetStackDimFingerprint.matchSingle().method)
        hookPageTitles(HomeHeaderFingerprint.matchSingle().method)
        hookHistoryCard(HistoryCardFingerprint.matchSingle().method)
        val historyReply = HistoryReplyFingerprint.matchSingle().method
        hookHistoryReply(historyReply)
        hookHistoryReplyOuterPadding(historyReply)
        hookHistoryCardSize(LocketHistoryViewerLayoutFingerprint.matchSingle().method)
        hookHistoryGridColumns(LocketHistoryGridHostFingerprint.matchSingle().method)
        hookMemoriesDayViewer(MemoriesDayViewerFingerprint.matchSingle().method)
        hookRecipientStripPadding(RecipientStripFingerprint.matchSingle().method)
        hookRecipientStripScrollPadding(RecipientStripScrollFingerprint.matchSingle().method)
        hookSendHeaderAndSave(SendHeaderFingerprint.matchSingle().method)
    }
}

internal fun keepMainActivityOnRotation(manifest: Document) {
    val activities = manifest.getElementsByTagName("activity")
    val main = (0 until activities.length).map { activities.item(it) as Element }
        .singleOrNull { it.getAttribute("android:name") == MAIN_ACTIVITY }
        ?: throw PatchException("Could not find $MAIN_ACTIVITY in AndroidManifest.xml.")
    val flags = main.getAttribute("android:configChanges").split('|').map(String::trim)
        .filter(String::isNotEmpty).toMutableSet()
    flags.addAll(listOf("orientation", "screenSize", "screenLayout", "smallestScreenSize"))
    main.setAttribute("android:configChanges", flags.joinToString("|"))
}

internal fun hookTestTag(method: MutableMethod) {
    val locals = method.localRegisterCountOrNull()
        ?: throw PatchException("Could not determine register layout for ${method.definingClass}->${method.name}.")
    val p0Reg = locals
    val p1Reg = locals + 1
    if (p0Reg >= 16 || p1Reg >= 16) {
        throw PatchException("TestTag parameter registers out of 4-bit range: p0=v$p0Reg, p1=v$p1Reg.")
    }
    method.addInstructions(0, """
        invoke-static {p0, p1}, $SCREEN->tagged(Ljava/lang/Object;Ljava/lang/String;)Ljava/lang/Object;
        move-result-object p0
        check-cast p0, La5a;
    """.trimIndent())
}

internal fun hookAnimatedContent(method: MutableMethod) {
    val params = method.parameterTypes.map(CharSequence::toString)
    if (!AccessFlags.STATIC.isSet(method.accessFlags) || params.size < 4 ||
        params.take(4).any { it == "J" || it == "D" }
    ) {
        throw PatchException("AnimatedContent parameters p0..p3 are not four contiguous single-width arguments.")
    }
    val locals = method.localRegisterCountOrNull()
        ?: throw PatchException("Could not determine register layout for ${method.definingClass}->${method.name}.")
    if (locals + 1 >= 256) {
        throw PatchException("AnimatedContent p1 register (v${locals + 1}) exceeds 8-bit encoding.")
    }
    method.addInstructions(0, """
        invoke-static/range {p0 .. p3}, $SCREEN->labeled(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/String;)Ljava/lang/Object;
        move-result-object p1
        check-cast p1, La5a;
    """.trimIndent())
}

internal fun hookHistoryRoute(method: MutableMethod) {
    // Read the top route, before stock falls back to a pager route for destinations shown over it.
    val instructions = method.instructions.toList()
    val routeCall = instructions.indices.singleOrNull { index ->
        val instruction = instructions[index]
        instruction.opcode == Opcode.INVOKE_VIRTUAL &&
            (instruction as? ReferenceInstruction)?.reference?.toString() == "Lnk;->c()Le7;" &&
            (instructions.getOrNull(index + 2) as? ReferenceInstruction)?.reference?.toString() ==
                "Lnk;->a:Ljava/util/ArrayList;"
    } ?: throw PatchException("Could not find the current Home navigation route.")
    val result = instructions.getOrNull(routeCall + 1)
    if (result?.opcode != Opcode.MOVE_RESULT_OBJECT) {
        throw PatchException("Expected the Home navigation route result.")
    }
    val route = (result as OneRegisterInstruction).registerA
    method.addInstruction(
        routeCall + 2, "invoke-static/range {v$route .. v$route}, $LANDSCAPE->onHomeRoute(Ljava/lang/Object;)V",
    )
}

internal fun hookHomePages(method: MutableMethod) {
    // The page's semantics lambda takes the page number, right before the page modifier is built.
    val instructions = method.instructions.toList()
    val lambda = method.indexOfReference("Liu7;-><init>(Ljava/lang/Object;ILjava/lang/Object;B)V", 0)
    val page = extractArgRegister(instructions[lambda], 2, "Liu7;-><init>")
    val result = method.indexOfReference("Ljf8;->L(La5a;Lkotlin/jvm/functions/Function1;)La5a;", lambda) + 1
    val resultInsn = instructions.getOrNull(result)
    if (resultInsn?.opcode != Opcode.MOVE_RESULT_OBJECT) {
        throw PatchException("Expected a modifier result for homePage.")
    }
    val modifier = (resultInsn as OneRegisterInstruction).registerA
    if (modifier >= 16 || page >= 16) {
        throw PatchException("Home page registers out of 4-bit range: modifier=v$modifier, page=v$page.")
    }
    method.addInstructions(result + 1, """
        invoke-static {v$modifier, v$page}, $SCREEN->homePage(Ljava/lang/Object;I)Ljava/lang/Object;
        move-result-object v$modifier
        check-cast v$modifier, La5a;
    """.trimIndent())
}

internal fun hookHistoryCard(method: MutableMethod) {
    method.wrapModifier(method.indexOfReference("Lpme;->m(La5a;F)La5a;", 0) + 1, "historyCard")
}

internal fun hookHistoryReply(method: MutableMethod) {
    // The closest clipToBounds() before the bar belongs to the box around it.
    val instructions = method.instructions.toList()
    val bar = method.indexOfReference(CLOSED_REPLY_BAR, 0)
    val clip = (bar downTo 0).firstOrNull {
        (instructions[it] as? ReferenceInstruction)?.reference?.toString() == "Lkod;->o(La5a;)La5a;"
    } ?: throw PatchException("Could not find the box around the History reply bar.")
    method.wrapModifier(clip + 1, "historyReply")
}

internal fun hookHistoryReplyOuterPadding(method: MutableMethod) {
    val instructions = method.instructions.toList()
    val bar = method.indexOfReference(CLOSED_REPLY_BAR, 0)
    val padCall = (bar downTo 0).firstOrNull { index ->
        instructions[index].opcode == Opcode.INVOKE_STATIC_RANGE &&
            (instructions[index] as? ReferenceInstruction)?.reference?.toString() ==
                "Lo0h;->M(La5a;FFFFI)La5a;"
    } ?: throw PatchException("Could not find outer horizontal padding before $CLOSED_REPLY_BAR.")
    val range = instructions[padCall] as RegisterRangeInstruction
    if (range.registerCount != 6) {
        throw PatchException("Unexpected register count ${range.registerCount} for Lo0h;->M.")
    }
    val startReg = range.startRegister + 1
    val endReg = range.startRegister + 3
    if (startReg >= 256 || endReg >= 256) {
        throw PatchException("History reply padding registers exceed 8-bit encoding: v$startReg, v$endReg.")
    }
    val windowStart = maxOf(0, padCall - 10)
    val constIdx = (padCall - 1 downTo windowStart).firstOrNull { idx ->
        val insn = instructions[idx]
        insn.opcode == Opcode.CONST_HIGH16 &&
            (insn as? OneRegisterInstruction)?.registerA == startReg &&
            (insn as? NarrowLiteralInstruction)?.narrowLiteral == FLOAT_BITS_20_DP
    } ?: throw PatchException("Could not find 20dp horizontal padding constant before $CLOSED_REPLY_BAR.")
    if (isRegisterClobbered(instructions, constIdx + 1, padCall, startReg)) {
        throw PatchException("History reply start padding register v$startReg was clobbered before Lo0h;->M.")
    }
    val endMatchesStart = (padCall - 1 downTo constIdx + 1).any { idx ->
        val insn = instructions[idx]
        val movedFromStart = insn.opcode in setOf(Opcode.MOVE, Opcode.MOVE_FROM16, Opcode.MOVE_16) &&
            (insn as? TwoRegisterInstruction)?.let { it.registerA == endReg && it.registerB == startReg } == true
        val loadedConst = insn.opcode == Opcode.CONST_HIGH16 &&
            (insn as? OneRegisterInstruction)?.registerA == endReg &&
            (insn as? NarrowLiteralInstruction)?.narrowLiteral == FLOAT_BITS_20_DP
        movedFromStart || loadedConst
    }
    if (!endMatchesStart) {
        throw PatchException("Expected symmetric 20dp end padding in v$endReg before $CLOSED_REPLY_BAR.")
    }
    method.addInstructions(padCall, """
        invoke-static/range {v$startReg .. v$startReg}, $SCREEN->historyReplyOuterHorizontalPadding(F)F
        move-result v$startReg
        move/from16 v$endReg, v$startReg
    """.trimIndent())
}

internal fun hookSheets(method: MutableMethod) {
    // The panel is the only bottom-aligned child.
    val instructions = method.instructions.toList()
    val aligned = method.indexOfReference("Ldu;->w:Lpi1;", 0)
    val resultIdx = method.indexOfReference("Lpme;->e(La5a;F)La5a;", aligned) + 1
    val resultInsn = instructions.getOrNull(resultIdx)
    if (resultInsn?.opcode != Opcode.MOVE_RESULT_OBJECT) {
        throw PatchException("Expected a modifier result for sheetPanel.")
    }
    val modifier = (resultInsn as OneRegisterInstruction).registerA
    if (modifier >= 256) {
        throw PatchException("Sheet panel modifier register v$modifier exceeds 8-bit encoding.")
    }
    val deadLow = if (modifier < 16) {
        findDeadLowLocalRegister(method, instructions, resultIdx + 1, preferred = 9, excluded = setOf(modifier))
    } else {
        null
    }
    if (deadLow != null) {
        method.addInstructions(resultIdx + 1, """
            move-object/from16 v$deadLow, p0
            invoke-static {v$modifier, v$deadLow}, $SCREEN->sheetPanel(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;
            move-result-object v$modifier
            check-cast v$modifier, La5a;
        """.trimIndent())
        return
    }
    val pairBase = findDeadContiguousLocalRegisters(
        method, instructions, resultIdx + 1, count = 2, excluded = setOf(modifier),
    ) ?: throw PatchException("Could not find dead scratch register(s) for sheetPanel in ${method.definingClass}->${method.name}.")
    method.addInstructions(resultIdx + 1, """
        move-object/from16 v$pairBase, v$modifier
        move-object/from16 v${pairBase + 1}, p0
        invoke-static/range {v$pairBase .. v${pairBase + 1}}, $SCREEN->sheetPanel(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;
        move-result-object v$modifier
        check-cast v$modifier, La5a;
    """.trimIndent())
}

internal fun hookSheetStackScale(method: MutableMethod) {
    val instructions = method.instructions.toList()
    val scaleCall = instructions.indices.singleOrNull { idx ->
        val rInsn = instructions[idx]
        val sInsn = instructions.getOrNull(idx + 1) ?: return@singleOrNull false
        val subInsn = instructions.getOrNull(idx - 1) ?: return@singleOrNull false
        if ((rInsn as? ReferenceInstruction)?.reference?.toString() != "Lk4d;->r(F)V" ||
            (sInsn as? ReferenceInstruction)?.reference?.toString() != "Lk4d;->s(F)V" ||
            subInsn.opcode !in setOf(Opcode.SUB_FLOAT, Opcode.SUB_FLOAT_2ADDR)
        ) {
            return@singleOrNull false
        }
        val scaleReg = extractArgRegister(rInsn, 1, "Lk4d;->r(F)V")
        val yReg = extractArgRegister(sInsn, 1, "Lk4d;->s(F)V")
        val subDst = (subInsn as? OneRegisterInstruction)?.registerA
        scaleReg == yReg && scaleReg == subDst
    } ?: throw PatchException("Could not find sheet stack scale calculation in ${method.definingClass}->${method.name}.")
    val scaleReg = extractArgRegister(instructions[scaleCall], 1, "Lk4d;->r(F)V")
    if (scaleReg >= 256) {
        throw PatchException("Sheet stack scale register v$scaleReg exceeds 8-bit encoding.")
    }
    method.addInstructions(scaleCall, """
        invoke-static/range {v$scaleReg .. v$scaleReg}, $SCREEN->sheetStackScale(F)F
        move-result v$scaleReg
    """.trimIndent())
}

internal fun hookSheetStackDim(method: MutableMethod) {
    val instructions = method.instructions.toList()
    val colorCall = instructions.indices.singleOrNull { idx ->
        (instructions[idx] as? ReferenceInstruction)?.reference?.toString() == "Ly33;->b(FJ)J"
    } ?: throw PatchException("Could not find sheet stack dim color call in ${method.definingClass}->${method.name}.")
    val alphaReg = extractArgRegister(instructions[colorCall], 0, "Ly33;->b(FJ)J")
    val mulInsn = instructions.getOrNull(colorCall - 1)
    val constInsn = instructions.getOrNull(colorCall - 2)
    if (mulInsn?.opcode !in setOf(Opcode.MUL_FLOAT, Opcode.MUL_FLOAT_2ADDR) ||
        (mulInsn as? OneRegisterInstruction)?.registerA != alphaReg ||
        (constInsn as? NarrowLiteralInstruction)?.narrowLiteral != FLOAT_BITS_0_35
    ) {
        throw PatchException("Unexpected dim alpha calculation before Ly33;->b(FJ)J.")
    }
    if (alphaReg >= 256) {
        throw PatchException("Sheet stack dim alpha register v$alphaReg exceeds 8-bit encoding.")
    }
    method.addInstructions(colorCall, """
        invoke-static/range {v$alphaReg .. v$alphaReg}, $SCREEN->sheetStackDimAlpha(F)F
        move-result v$alphaReg
    """.trimIndent())
}

internal fun hookPageTitles(method: MutableMethod) {
    val title = "Lye7;->c(ILso6;La5a;Ljava/lang/String;Lkotlin/jvm/functions/Function0;)V"
    val calls = method.instructions.toList().withIndex()
        .filter { (it.value as? ReferenceInstruction)?.reference?.toString() == title }
    if (calls.size != 2) throw PatchException("Expected the Memories and Chat titles, found ${calls.size}.")
    calls.reversed().forEach { (index, call) ->
        method.wrapModifier(index, "pageTitle", extractArgRegister(call, 2, title))
    }
}

internal fun hookCameraLayout(method: MutableMethod) {
    // The only centered child of the page column is the square viewfinder.
    val centered = method.indexOfReference("Liv7;-><init>(Lni1;)V", 0)
    method.wrapModifier(method.indexOfReference("Lpme;->m(La5a;F)La5a;", centered) + 1, "cameraPreview")
}

internal fun hookCameraFooter(method: MutableMethod) {
    val call = method.indexOfReference("Lpf7;->a(ZLkzf;La5a;Ldc3;Lso6;I)V", 0)
    val range = method.instructions.toList()[call] as? RegisterRangeInstruction
        ?: throw PatchException("Unexpected left camera control call.")
    method.wrapModifier(call, "cameraLeftControl", range.startRegister + 2)
}

internal fun hookShutter(method: MutableMethod) {
    val label = method.instructions.toList().indexOfFirst {
        (it as? ReferenceInstruction)?.reference?.toString() == "recording square"
    }
    if (label < 0) throw PatchException("Could not find the shutter animation.")
    method.wrapModifier(method.indexOfReference("Lpme;->m(La5a;F)La5a;", label) + 1, "cameraShutter")
    method.addInstructions(0, """
        invoke-static/range {p0 .. p0}, $SCREEN->shutterSize(F)F
        move-result p0
    """.trimIndent())
}

internal fun hookIconRotation(method: MutableMethod) {
    val read = method.indexOfReference("Lt72;->n:I", 0)
    val degrees = (method.instructions.toList()[read] as? TwoRegisterInstruction)?.registerA
        ?: throw PatchException("Unexpected camera rotation read instruction.")
    method.addInstructions(read + 1, """
        invoke-static/range {v$degrees .. v$degrees}, $SCREEN->iconDegrees(I)I
        move-result v$degrees
    """.trimIndent())
}

internal fun hookHistoryGridColumns(method: MutableMethod) {
    val instructions = method.instructions.toList()
    val gridTag = method.indexOfReference(HISTORY_GRID, 0)
    val initIdx = (gridTag - 1 downTo 0).firstOrNull { idx ->
        instructions[idx].opcode in setOf(Opcode.INVOKE_DIRECT, Opcode.INVOKE_DIRECT_RANGE) &&
            (instructions[idx] as? ReferenceInstruction)?.reference?.toString() == "Lfx6;-><init>(I)V"
    } ?: throw PatchException("Could not find Lfx6;-><init>(I)V before $HISTORY_GRID.")
    val gridObjReg = extractArgRegister(instructions[initIdx], 0, "Lfx6;-><init>(I)V")
    val columnsReg = extractArgRegister(instructions[initIdx], 1, "Lfx6;-><init>(I)V")
    if (columnsReg >= 256) {
        throw PatchException("History grid column register v$columnsReg exceeds 8-bit encoding.")
    }
    val windowStart = maxOf(0, initIdx - 5)
    val hasNewInstance = (initIdx - 1 downTo windowStart).any { idx ->
        instructions[idx].opcode == Opcode.NEW_INSTANCE &&
            (instructions[idx] as? OneRegisterInstruction)?.registerA == gridObjReg &&
            (instructions[idx] as? ReferenceInstruction)?.reference?.toString() == "Lfx6;"
    }
    val constIdx = (initIdx - 1 downTo windowStart).firstOrNull { idx ->
        val insn = instructions[idx]
        (insn as? OneRegisterInstruction)?.registerA == columnsReg &&
            (insn as? NarrowLiteralInstruction)?.narrowLiteral == 3
    }
    if (!hasNewInstance || constIdx == null || isRegisterClobbered(instructions, constIdx + 1, initIdx, columnsReg)) {
        throw PatchException("Expected new-instance Lfx6; with constant 3 columns before $HISTORY_GRID.")
    }
    method.addInstructions(initIdx, """
        invoke-static/range {v$columnsReg .. v$columnsReg}, $SCREEN->historyGridColumns(I)I
        move-result v$columnsReg
    """.trimIndent())
}

internal fun hookMemoriesDayViewer(method: MutableMethod) {
    val instructions = method.instructions.toList()
    val locals = method.localRegisterCountOrNull()
        ?: throw PatchException("Could not determine register layout for ${method.definingClass}->${method.name}.")
    val localLimit = minOf(locals, 256)

    val gutterIdx = instructions.indices.singleOrNull { idx ->
        instructions[idx].opcode == Opcode.CONST_HIGH16 &&
            (instructions[idx] as? NarrowLiteralInstruction)?.narrowLiteral == FLOAT_BITS_49_DP
    } ?: throw PatchException("Could not find 49dp gutter constant in Memories day viewer.")
    val gutterReg = (instructions[gutterIdx] as OneRegisterInstruction).registerA

    val widthCallIdx = (gutterIdx - 1 downTo maxOf(0, gutterIdx - 5)).firstOrNull { idx ->
        (instructions[idx] as? ReferenceInstruction)?.reference?.toString() == "Leq1;->d()F"
    } ?: throw PatchException("Could not find Leq1;->d()F before 49dp gutter.")
    val widthResult = instructions.getOrNull(widthCallIdx + 1)
    if (widthResult?.opcode != Opcode.MOVE_RESULT) {
        throw PatchException("Expected move-result after Leq1;->d()F.")
    }
    val maxWidthReg = (widthResult as OneRegisterInstruction).registerA

    val heightCallIdx = (gutterIdx + 1..minOf(instructions.lastIndex, gutterIdx + 12)).firstOrNull { idx ->
        (instructions[idx] as? ReferenceInstruction)?.reference?.toString() == "Leq1;->c()F"
    } ?: throw PatchException("Could not find Leq1;->c()F after 49dp gutter.")
    val heightResult = instructions.getOrNull(heightCallIdx + 1)
    if (heightResult?.opcode != Opcode.MOVE_RESULT) {
        throw PatchException("Expected move-result after Leq1;->c()F.")
    }
    val maxHeightReg = (heightResult as OneRegisterInstruction).registerA

    val subIdx = (gutterIdx + 1 until heightCallIdx).firstOrNull { idx ->
        val insn = instructions[idx]
        when (insn.opcode) {
            Opcode.SUB_FLOAT -> (insn as? ThreeRegisterInstruction)?.let {
                it.registerB == maxWidthReg && it.registerC == gutterReg
            } == true
            Opcode.SUB_FLOAT_2ADDR -> (insn as? TwoRegisterInstruction)?.let {
                it.registerA == maxWidthReg && it.registerB == gutterReg
            } == true
            else -> false
        }
    } ?: throw PatchException("Could not find photo side subtraction after 49dp gutter.")
    var stockSideReg = (instructions[subIdx] as OneRegisterInstruction).registerA
    for (idx in subIdx + 1 until heightCallIdx) {
        val insn = instructions[idx]
        val addsSide = when (insn.opcode) {
            Opcode.ADD_FLOAT -> (insn as? ThreeRegisterInstruction)?.let {
                it.registerB == stockSideReg || it.registerC == stockSideReg
            } == true
            Opcode.ADD_FLOAT_2ADDR -> (insn as? TwoRegisterInstruction)?.let {
                it.registerA == stockSideReg || it.registerB == stockSideReg
            } == true
            else -> false
        }
        if (addsSide) {
            stockSideReg = (insn as OneRegisterInstruction).registerA
        }
    }
    if (stockSideReg >= 256 || maxWidthReg >= 256) {
        throw PatchException("Memories day viewer registers exceed 8-bit encoding: side=v$stockSideReg, width=v$maxWidthReg.")
    }

    val photoSizeInsertIdx = heightCallIdx + 2
    val photoSizeSmali = when {
        maxWidthReg == stockSideReg + 1 && maxHeightReg == stockSideReg + 2 -> """
            invoke-static/range {v$stockSideReg .. v${stockSideReg + 2}}, $SCREEN->memoriesDayPhotoSize(FFF)F
            move-result v$stockSideReg
        """.trimIndent()
        maxWidthReg == stockSideReg + 1 &&
            stockSideReg + 2 < localLimit &&
            stockSideReg + 2 != maxHeightReg &&
            isLocalRegisterDeadAfter(method, instructions, photoSizeInsertIdx, stockSideReg + 2) -> """
            move/from16 v${stockSideReg + 2}, v$maxHeightReg
            invoke-static/range {v$stockSideReg .. v${stockSideReg + 2}}, $SCREEN->memoriesDayPhotoSize(FFF)F
            move-result v$stockSideReg
        """.trimIndent()
        else -> {
            val base = findDeadContiguousLocalRegisters(
                method,
                instructions,
                photoSizeInsertIdx,
                count = 3,
                excluded = setOf(stockSideReg, maxWidthReg, maxHeightReg),
            ) ?: throw PatchException("Could not find 3 dead scratch registers for memoriesDayPhotoSize.")
            """
                move/from16 v$base, v$stockSideReg
                move/from16 v${base + 1}, v$maxWidthReg
                move/from16 v${base + 2}, v$maxHeightReg
                invoke-static/range {v$base .. v${base + 2}}, $SCREEN->memoriesDayPhotoSize(FFF)F
                move-result v$stockSideReg
            """.trimIndent()
        }
    }

    val padIndices = instructions.indices.filter { idx ->
        idx > heightCallIdx + 1 &&
            instructions[idx].opcode == Opcode.CONST_HIGH16 &&
            (instructions[idx] as? NarrowLiteralInstruction)?.narrowLiteral == FLOAT_BITS_24_5_DP
    }
    if (padIndices.isEmpty()) {
        throw PatchException("Could not find 24.5dp horizontal contentPadding in Memories day viewer.")
    }
    val firstPadIdx = padIndices.first()
    val firstPadCall = (firstPadIdx + 1..minOf(instructions.lastIndex, firstPadIdx + 6)).firstOrNull { idx ->
        (instructions[idx] as? ReferenceInstruction)?.reference?.toString() == "Lo0h;->f(IF)Lf3b;"
    } ?: throw PatchException("Expected Lo0h;->f(IF)Lf3b; after first 24.5dp padding in Memories day viewer.")
    val pagerHeightCall = method.indexOfReference("Lpme;->e(La5a;F)La5a;", firstPadCall + 1)
    val heightArgReg = extractArgRegister(instructions[pagerHeightCall], 1, "Lpme;->e(La5a;F)La5a;")
    val prevInsn = instructions.getOrNull(pagerHeightCall - 1)
    val photoSizeReg = if (prevInsn?.opcode in setOf(Opcode.MOVE, Opcode.MOVE_FROM16, Opcode.MOVE_16) &&
        (prevInsn as? TwoRegisterInstruction)?.registerA == heightArgReg
    ) {
        prevInsn.registerB
    } else {
        heightArgReg
    }
    if (photoSizeReg != stockSideReg) {
        val copiedFromStock = (photoSizeInsertIdx until firstPadIdx).any { idx ->
            val insn = instructions[idx]
            insn.opcode in setOf(Opcode.MOVE, Opcode.MOVE_FROM16, Opcode.MOVE_16) &&
                (insn as? TwoRegisterInstruction)?.let {
                    it.registerA == photoSizeReg && it.registerB == stockSideReg
                } == true
        }
        if (!copiedFromStock) {
            throw PatchException("Could not trace photoSize register v$photoSizeReg back to v$stockSideReg.")
        }
    }
    if (photoSizeReg >= 256) {
        throw PatchException("Memories day viewer photoSize register v$photoSizeReg exceeds 8-bit encoding.")
    }

    val insertions = mutableListOf(photoSizeInsertIdx to photoSizeSmali)
    for (padIdx in padIndices) {
        val padReg = (instructions[padIdx] as OneRegisterInstruction).registerA
        if (padReg >= 256) {
            throw PatchException("Memories day viewer padding register v$padReg exceeds 8-bit encoding.")
        }
        val excluded = setOf(padReg, maxWidthReg, photoSizeReg)
        val afterPadIdx = padIdx + 1
        val padSmali = if (padReg + 2 < localLimit &&
            (padReg + 1) !in excluded &&
            (padReg + 2) !in excluded &&
            isLocalRegisterDeadAfter(method, instructions, afterPadIdx, padReg + 1) &&
            isLocalRegisterDeadAfter(method, instructions, afterPadIdx, padReg + 2)
        ) {
            """
                move/from16 v${padReg + 1}, v$maxWidthReg
                move/from16 v${padReg + 2}, v$photoSizeReg
                invoke-static/range {v$padReg .. v${padReg + 2}}, $SCREEN->memoriesDaySidePadding(FFF)F
                move-result v$padReg
            """.trimIndent()
        } else {
            val base = findDeadContiguousLocalRegisters(
                method, instructions, afterPadIdx, count = 3, excluded = excluded,
            ) ?: throw PatchException("Could not find 3 dead scratch registers for memoriesDaySidePadding at index $padIdx.")
            """
                move/from16 v$base, v$padReg
                move/from16 v${base + 1}, v$maxWidthReg
                move/from16 v${base + 2}, v$photoSizeReg
                invoke-static/range {v$base .. v${base + 2}}, $SCREEN->memoriesDaySidePadding(FFF)F
                move-result v$padReg
            """.trimIndent()
        }
        insertions.add(afterPadIdx to padSmali)
    }

    for ((index, smali) in insertions.sortedByDescending { it.first }) {
        method.addInstructions(index, smali)
    }
}

internal fun hookRecipientStripPadding(method: MutableMethod) {
    val instructions = method.instructions.toList()
    val stripTag = method.indexOfReference(RECIPIENT_STRIP, 0)
    val padCall = method.indexOfReference("Lo0h;->f(IF)Lf3b;", stripTag + 1)
    val padReg = extractArgRegister(instructions[padCall], 1, "Lo0h;->f(IF)Lf3b;")
    if (padReg >= 256) {
        throw PatchException("Recipient strip padding register v$padReg exceeds 8-bit encoding.")
    }
    val constIdx = (padCall - 1 downTo stripTag + 1).firstOrNull { idx ->
        instructions[idx].opcode == Opcode.CONST_HIGH16 &&
            (instructions[idx] as? OneRegisterInstruction)?.registerA == padReg &&
            (instructions[idx] as? NarrowLiteralInstruction)?.narrowLiteral == FLOAT_BITS_46_DP
    } ?: throw PatchException("Could not find 46dp horizontal padding constant after $RECIPIENT_STRIP.")
    if (isRegisterClobbered(instructions, constIdx + 1, padCall, padReg)) {
        throw PatchException("Recipient strip padding register v$padReg was clobbered before Lo0h;->f.")
    }
    method.addInstructions(padCall, """
        invoke-static/range {v$padReg .. v$padReg}, $SCREEN->recipientStripHorizontalPadding(F)F
        move-result v$padReg
    """.trimIndent())
}

internal fun hookRecipientStripScrollPadding(method: MutableMethod) {
    val instructions = method.instructions.toList()
    val constIdx = instructions.indices.singleOrNull { idx ->
        instructions[idx].opcode == Opcode.CONST_HIGH16 &&
            (instructions[idx] as? NarrowLiteralInstruction)?.narrowLiteral == FLOAT_BITS_46_DP
    } ?: throw PatchException("Could not find 46dp recipient strip scroll padding constant in ${method.definingClass}->${method.name}.")
    val padReg = (instructions[constIdx] as OneRegisterInstruction).registerA
    val pxCall = (constIdx + 1..minOf(instructions.lastIndex, constIdx + 4)).firstOrNull { idx ->
        (instructions[idx] as? ReferenceInstruction)?.reference?.toString() == "Lza4;->I0(F)I" &&
            extractArgRegister(instructions[idx], 1, "Lza4;->I0(F)I") == padReg
    } ?: throw PatchException("Expected Lza4;->I0(F)I consuming 46dp in ${method.definingClass}->${method.name}.")
    if (padReg >= 256) {
        throw PatchException("Recipient strip scroll padding register v$padReg exceeds 8-bit encoding.")
    }
    method.addInstructions(pxCall, """
        invoke-static/range {v$padReg .. v$padReg}, $SCREEN->recipientStripHorizontalPadding(F)F
        move-result v$padReg
    """.trimIndent())
}

internal fun hookSendHeaderAndSave(method: MutableMethod) {
    val instructions = method.instructions.toList()
    val sendTextCall = method.indexOfReference("Ltl2;->e(Ljava/lang/String;ILa5a;FZFJLso6;II)V", 0)
    val saveCall = method.indexOfReference("Lggh;->b(ILso6;La5a;Lkotlin/jvm/functions/Function0;ZZ)V", sendTextCall + 1)
    val headerModifierCall = (sendTextCall - 1 downTo 0).firstOrNull { idx ->
        (instructions[idx] as? ReferenceInstruction)?.reference?.toString() ==
            "Ljf8;->L(La5a;Lkotlin/jvm/functions/Function1;)La5a;"
    } ?: throw PatchException("Could not find Send-to header modifier before Ltl2;->e.")
    val saveModifierCall = (saveCall - 1 downTo sendTextCall + 1).firstOrNull { idx ->
        (instructions[idx] as? ReferenceInstruction)?.reference?.toString() ==
            "Ljf8;->L(La5a;Lkotlin/jvm/functions/Function1;)La5a;"
    } ?: throw PatchException("Could not find Send save button modifier before Lggh;->b.")
    // Patch higher index first so headerModifierCall remains valid.
    method.wrapModifier(saveModifierCall + 1, "sendSave")
    method.wrapModifier(headerModifierCall + 1, "sendHeader")
}

private fun MutableMethod.indexOfReference(reference: String, from: Int): Int {
    val instructions = instructions.toList()
    return (from until instructions.size).firstOrNull {
        (instructions[it] as? ReferenceInstruction)?.reference?.toString() == reference
    } ?: throw PatchException("Could not find $reference in $definingClass->$name.")
}

/** Passes a modifier through [hook], right after the `move-result-object` at [index] unless a register is given. */
private fun MutableMethod.wrapModifier(index: Int, hook: String, register: Int? = null) {
    val list = instructions.toList()
    val instruction = list.getOrNull(index)
        ?: throw PatchException("Modifier hook index $index out of bounds for $hook.")
    if (register == null && instruction.opcode != Opcode.MOVE_RESULT_OBJECT) {
        throw PatchException("Expected a modifier result for $hook.")
    }
    val modifier = register ?: (instruction as OneRegisterInstruction).registerA
    if (modifier >= 256) {
        throw PatchException("Modifier register v$modifier for $hook exceeds 8-bit encoding.")
    }
    addInstructions(if (register == null) index + 1 else index, """
        invoke-static/range {v$modifier .. v$modifier}, $SCREEN->$hook(Ljava/lang/Object;)Ljava/lang/Object;
        move-result-object v$modifier
        check-cast v$modifier, La5a;
    """.trimIndent())
}

internal fun hookHistoryCardSize(method: MutableMethod) {
    val instructions = method.instructions.toList()
    val card = instructions.indices.singleOrNull { idx ->
        val instruction = instructions[idx]
        instruction.opcode == Opcode.INVOKE_DIRECT_RANGE &&
            (instruction as? ReferenceInstruction)?.reference?.toString()?.startsWith("Lro7;-><init>(") == true
    } ?: throw PatchException("Could not find the History viewer card constructor.")
    val cardInsn = instructions[card]
    val range = cardInsn as RegisterRangeInstruction
    val methodRef = (cardInsn as ReferenceInstruction).reference as? MethodReference
        ?: throw PatchException("Unexpected History viewer card constructor reference.")
    val params = methodRef.parameterTypes.map(CharSequence::toString)
    val floatRuns = mutableListOf<Pair<Int, Int>>()
    var regOffset = 1 // offset 0 is `this`
    for (i in params.indices) {
        if (i + 3 < params.size &&
            params[i] == "F" && params[i + 1] == "F" && params[i + 2] == "F" && params[i + 3] == "F"
        ) {
            floatRuns.add(i to regOffset)
        }
        regOffset += if (params[i] == "J" || params[i] == "D") 2 else 1
    }
    if (range.registerCount != regOffset) {
        throw PatchException("History card constructor register count ${range.registerCount} != signature width $regOffset.")
    }
    val (floatParamIndex, floatRegOffset) = floatRuns.singleOrNull()
        ?: throw PatchException("Expected a unique 4-float layout block in ${methodRef.definingClass}->${methodRef.name}.")
    if (floatParamIndex < 1) {
        throw PatchException("History card constructor has no parameter slot preceding the 4 float layout arguments.")
    }
    val prevParamType = params[floatParamIndex - 1]
    if (prevParamType == "J" || prevParamType == "D") {
        throw PatchException("History card parameter before float block is wide ($prevParamType).")
    }
    val moveOp = if (prevParamType.startsWith("L") || prevParamType.startsWith("[")) {
        "move-object/from16"
    } else {
        "move/from16"
    }

    val start = range.startRegister
    val cardSideReg = start + floatRegOffset
    val prevReg = cardSideReg - 1
    val rangeEnd = cardSideReg + 3
    if (prevReg >= 256 || cardSideReg >= 256) {
        throw PatchException("History card registers exceed 8-bit encoding: prev=v$prevReg, side=v$cardSideReg.")
    }

    val heightCall = (card - 1 downTo 0).firstOrNull { idx ->
        (instructions[idx] as? ReferenceInstruction)?.reference?.toString() == "Leq1;->c()F"
    } ?: throw PatchException("Could not find Leq1;->c()F before History viewer card constructor.")
    val boxScope = extractArgRegister(instructions[heightCall], 0, "Leq1;->c()F")
    if (isRegisterClobbered(instructions, heightCall + 1, card, boxScope)) {
        throw PatchException("History viewer BoxWithConstraints scope register v$boxScope was clobbered before Lro7;-><init>.")
    }
    if (boxScope in prevReg..rangeEnd) {
        throw PatchException("History viewer BoxWithConstraints scope v$boxScope overlaps fitHistoryCard range v$prevReg..v$rangeEnd.")
    }

    val excluded = (start until start + range.registerCount).toSet() + boxScope
    val locals = method.localRegisterCountOrNull()
        ?: throw PatchException("Could not determine register layout for ${method.definingClass}->${method.name}.")
    val backup = (listOf(5) + (0 until minOf(locals, 256))).distinct().firstOrNull { reg ->
        reg in 0 until minOf(locals, 256) &&
            reg !in excluded &&
            isLocalRegisterDeadAfter(method, instructions, card, reg)
    } ?: throw PatchException("Could not find a dead backup register for History card size hook.")

    method.addInstructions(card, """
        $moveOp v$backup, v$prevReg
        invoke-virtual/range {v$boxScope .. v$boxScope}, Leq1;->c()F
        move-result v$prevReg
        invoke-static/range {v$prevReg .. v$rangeEnd}, $LANDSCAPE->fitHistoryCard(FFFFF)F
        move-result v$cardSideReg
        $moveOp v$prevReg, v$backup
    """.trimIndent())
}

private fun findDeadContiguousLocalRegisters(
    method: MutableMethod,
    instructions: List<Instruction>,
    startIndex: Int,
    count: Int,
    excluded: Set<Int> = emptySet(),
): Int? {
    val locals = method.localRegisterCountOrNull() ?: return null
    val limit = minOf(locals, 256)
    return (0..limit - count).firstOrNull { base ->
        (base until base + count).all { reg ->
            reg !in excluded && isLocalRegisterDeadAfter(method, instructions, startIndex, reg)
        }
    }
}
