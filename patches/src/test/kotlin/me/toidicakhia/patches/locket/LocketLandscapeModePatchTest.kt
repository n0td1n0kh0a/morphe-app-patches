package me.toidicakhia.patches.locket

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod.Companion.toMutable
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import me.toidicakhia.patches.locket.fixes.applyMultiWindowToManifest
import me.toidicakhia.patches.locket.fixes.hookAnimatedContent
import me.toidicakhia.patches.locket.fixes.hookCameraFooter
import me.toidicakhia.patches.locket.fixes.hookCameraLayout
import me.toidicakhia.patches.locket.fixes.hookHistoryCard
import me.toidicakhia.patches.locket.fixes.hookHistoryCardSize
import me.toidicakhia.patches.locket.fixes.hookHistoryGridColumns
import me.toidicakhia.patches.locket.fixes.hookHistoryReply
import me.toidicakhia.patches.locket.fixes.hookHistoryReplyOuterPadding
import me.toidicakhia.patches.locket.fixes.hookHistoryRoute
import me.toidicakhia.patches.locket.fixes.hookHomePages
import me.toidicakhia.patches.locket.fixes.hookIconRotation
import me.toidicakhia.patches.locket.fixes.hookMemoriesDayViewer
import me.toidicakhia.patches.locket.fixes.hookPageTitles
import me.toidicakhia.patches.locket.fixes.hookRecipientStripPadding
import me.toidicakhia.patches.locket.fixes.hookRecipientStripScrollPadding
import me.toidicakhia.patches.locket.fixes.hookSendHeaderAndSave
import me.toidicakhia.patches.locket.fixes.hookSheetStackDim
import me.toidicakhia.patches.locket.fixes.hookSheetStackScale
import me.toidicakhia.patches.locket.fixes.hookSheets
import me.toidicakhia.patches.locket.fixes.hookShutter
import me.toidicakhia.patches.locket.fixes.hookTestTag
import me.toidicakhia.patches.locket.fixes.keepMainActivityOnRotation
import me.toidicakhia.patches.locket.fixes.locketLandscapeModePatch
import me.toidicakhia.patches.shared.Constants
import org.w3c.dom.Element

private const val SCREEN = "Lme/toidicakhia/extension/locket/ui/LocketLandscapeScreen;"
private const val LANDSCAPE = "Lme/toidicakhia/extension/locket/ui/LocketLandscapeMode;"

class LocketLandscapeModePatchTest {
    @Test
    fun `patch metadata describes full landscape mode as an opt-in system patch`() {
        assertEquals("Landscape Mode Unlock", locketLandscapeModePatch.name)
        assertFalse(locketLandscapeModePatch.default)
        assertEquals(LocketCategories.SYSTEM, locketLandscapeModePatch.category)
        assertTrue(locketLandscapeModePatch.options.isEmpty())
        assertTrue(
            locketLandscapeModePatch.compatibility?.contains(Constants.LOCKET_COMPATIBILITY) == true,
            "Patch must target LOCKET_COMPATIBILITY",
        )
        assertEquals(
            "Follows system Auto-Rotate and lays Locket out for a phone held sideways: camera, send screen, " +
                "History, Memories and Chats get controls on both sides, and the profile menu and Locket Extra open " +
                "in two panes. Applied at APK build time.",
            locketLandscapeModePatch.description,
        )
    }

    @Test
    fun `preserves manifest orientation and other activities while handling rotation in place`() {
        val manifest = manifest("""
            <activity android:name="com.locket.app.MainActivity" android:screenOrientation="portrait"
                android:configChanges="uiMode|screenSize"/>
            <activity android:name="com.example.MainActivity" android:screenOrientation="portrait"/>
        """)
        keepMainActivityOnRotation(manifest)
        keepMainActivityOnRotation(manifest)
        val activities = manifest.getElementsByTagName("activity")
        val main = activities.item(0) as Element
        val other = activities.item(1) as Element
        assertEquals("portrait", main.getAttribute("android:screenOrientation"))
        assertEquals("uiMode|screenSize|orientation|screenLayout|smallestScreenSize",
            main.getAttribute("android:configChanges"))
        assertEquals(2, other.attributes.length)
    }

    @Test
    fun `composes with the multi-window orientation in either order`() {
        for (multiWindowFirst in listOf(false, true)) {
            val manifest = manifest("""<activity android:name="com.locket.app.MainActivity"/>""")
            if (multiWindowFirst) applyMultiWindowToManifest(manifest, "sensorPortrait")
            keepMainActivityOnRotation(manifest)
            if (!multiWindowFirst) applyMultiWindowToManifest(manifest, "sensorPortrait")

            val main = manifest.getElementsByTagName("activity").item(0) as Element
            assertEquals("sensorPortrait", main.getAttribute("android:screenOrientation"))
            assertTrue(main.getAttribute("android:configChanges").split('|')
                .containsAll(listOf("orientation", "screenSize", "screenLayout", "smallestScreenSize", "density")))
        }
    }

    @Test
    fun `adds configChanges when absent and rejects duplicate MainActivity entries`() {
        val absent = manifest("""<activity android:name="com.locket.app.MainActivity"/>""")
        keepMainActivityOnRotation(absent)
        val main = absent.getElementsByTagName("activity").item(0) as Element
        assertEquals(
            "orientation|screenSize|screenLayout|smallestScreenSize",
            main.getAttribute("android:configChanges"),
        )

        val padded = manifest(
            """<activity android:name="com.locket.app.MainActivity"
                android:configChanges=" screenSize | orientation | smallestScreenSize | screenLayout "/>""",
        )
        keepMainActivityOnRotation(padded)
        val flags = (padded.getElementsByTagName("activity").item(0) as Element)
            .getAttribute("android:configChanges").split('|')
        assertEquals(4, flags.size)
        assertEquals(setOf("orientation", "screenSize", "screenLayout", "smallestScreenSize"), flags.toSet())

        val duplicate = manifest("""
            <activity android:name="com.locket.app.MainActivity"/>
            <activity android:name="com.locket.app.MainActivity"/>
        """)
        assertFailsWith<PatchException> { keepMainActivityOnRotation(duplicate) }
    }

    @Test
    fun `reports a missing activity or route hook`() {
        assertFailsWith<PatchException> { keepMainActivityOnRotation(manifest("")) }
        assertFailsWith<PatchException> { hookHistoryRoute(routeMethod("return-object v0")) }
    }

    @Test
    fun `rejects ambiguous or malformed route hook sites`() {
        val wrongFollowingField = routeMethod("""
            invoke-virtual {v0}, Lnk;->c()Le7;
            move-result-object v1
            return-object v1
        """)
        assertFailsWith<PatchException> { hookHistoryRoute(wrongFollowingField) }

        val duplicateSites = routeMethod("""
            invoke-virtual {v0}, Lnk;->c()Le7;
            move-result-object v1
            iget-object v2, v0, Lnk;->a:Ljava/util/ArrayList;
            invoke-virtual {v0}, Lnk;->c()Le7;
            move-result-object v3
            iget-object v4, v0, Lnk;->a:Ljava/util/ArrayList;
            return-object v3
        """)
        assertFailsWith<PatchException> { hookHistoryRoute(duplicateSites) }

        val missingMoveResult = routeMethod("""
            invoke-virtual {v0}, Lnk;->c()Le7;
            nop
            iget-object v2, v0, Lnk;->a:Ljava/util/ArrayList;
            return-object v2
        """)
        assertFailsWith<PatchException> { hookHistoryRoute(missingMoveResult) }
    }

    @Test
    fun `passes the resolved route register to the extension`() {
        for (register in listOf(3, 24)) {
            val method = routeMethod("""
                invoke-virtual {v0}, Lnk;->c()Le7;
                move-result-object v1
                invoke-virtual {v0}, Lnk;->c()Le7;
                move-result-object v$register
                iget-object v2, v0, Lnk;->a:Ljava/util/ArrayList;
                return-object v$register
            """)
            hookHistoryRoute(method)
            val instructions = method.instructions.toList()
            assertEquals(listOf(Opcode.INVOKE_VIRTUAL, Opcode.MOVE_RESULT_OBJECT, Opcode.INVOKE_VIRTUAL,
                Opcode.MOVE_RESULT_OBJECT, Opcode.INVOKE_STATIC_RANGE, Opcode.IGET_OBJECT, Opcode.RETURN_OBJECT),
                instructions.map { it.opcode })
            val hook = instructions[4] as RegisterRangeInstruction
            assertEquals(register, hook.startRegister)
            assertEquals(1, hook.registerCount)
            assertEquals(
                "Lme/toidicakhia/extension/locket/ui/LocketLandscapeMode;->onHomeRoute(Ljava/lang/Object;)V",
                (hook as ReferenceInstruction).reference.toString(),
            )
        }
    }

    @Test
    fun `hookAnimatedContent passes p0 through p3 to labeled and rejects non-contiguous signatures`() {
        val method = syntheticMethod(
            definingClass = "Lko9;",
            name = "d",
            parameters = listOf("Ljava/lang/Object;", "La5a;", "Lvj5;", "Ljava/lang/String;", "Ldc3;", "Lso6;", "I", "I"),
            returnType = "V",
            accessFlags = AccessFlags.PUBLIC.value or AccessFlags.STATIC.value or AccessFlags.FINAL.value,
            registerCount = 17, // 9 locals + 8 params -> p0=v9..p3=v12
            smali = "return-void",
        )
        hookAnimatedContent(method)
        val insns = method.instructions.toList()
        assertEquals(
            listOf(Opcode.INVOKE_STATIC_RANGE, Opcode.MOVE_RESULT_OBJECT, Opcode.CHECK_CAST, Opcode.RETURN_VOID),
            insns.map { it.opcode },
        )
        val call = insns[0] as RegisterRangeInstruction
        assertEquals(9, call.startRegister)
        assertEquals(4, call.registerCount)
        assertEquals(
            "$SCREEN->labeled(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/String;)Ljava/lang/Object;",
            (call as ReferenceInstruction).reference.toString(),
        )
        assertEquals(10, (insns[1] as OneRegisterInstruction).registerA)
        assertEquals(10, (insns[2] as OneRegisterInstruction).registerA)

        val wideParam = syntheticMethod(
            definingClass = "Lko9;",
            name = "d",
            parameters = listOf("J", "La5a;", "Lvj5;", "Ljava/lang/String;"),
            returnType = "V",
            accessFlags = AccessFlags.PUBLIC.value or AccessFlags.STATIC.value,
            registerCount = 10,
            smali = "return-void",
        )
        assertFailsWith<PatchException> { hookAnimatedContent(wideParam) }

        val nonStatic = syntheticMethod(
            definingClass = "Lko9;",
            name = "d",
            parameters = listOf("Ljava/lang/Object;", "La5a;", "Lvj5;", "Ljava/lang/String;"),
            returnType = "V",
            accessFlags = AccessFlags.PUBLIC.value,
            registerCount = 10,
            smali = "return-void",
        )
        assertFailsWith<PatchException> { hookAnimatedContent(nonStatic) }
    }

    @Test
    fun `hookSheets passes modifier and high p0 to sheetPanel without sheetOpening`() {
        // Mirrors Lx19;->a (.locals 42 -> p0 = v42, modifier = v4, dead low v9).
        val lowMod = syntheticMethod(
            definingClass = "Lx19;",
            name = "a",
            parameters = listOf("Ljava/lang/Object;", "Ljava/lang/Object;", "Ljava/lang/Object;"),
            returnType = "Ljava/lang/Object;",
            accessFlags = AccessFlags.PUBLIC.value or AccessFlags.FINAL.value,
            registerCount = 46, // 42 locals + this(p0=v42) + 3 params
            smali = """
                sget-object v9, Ldu;->w:Lpi1;
                invoke-static {v4, v6}, Lpme;->e(La5a;F)La5a;
                move-result-object v4
                const/4 v9, 0x0
                return-object v4
            """,
        )
        hookSheets(lowMod)
        val lowInsns = lowMod.instructions.toList()
        assertFalse(
            lowInsns.any { (it as? ReferenceInstruction)?.reference?.toString()?.contains("sheetOpening") == true },
            "sheetOpening must not be emitted",
        )
        val moveInsn = lowInsns[3] as TwoRegisterInstruction
        assertEquals(Opcode.MOVE_OBJECT_FROM16, moveInsn.opcode)
        assertEquals(9, moveInsn.registerA)
        assertEquals(42, moveInsn.registerB)
        val invokeInsn = lowInsns[4] as FiveRegisterInstruction
        assertEquals(Opcode.INVOKE_STATIC, invokeInsn.opcode)
        assertEquals(4, invokeInsn.registerC)
        assertEquals(9, invokeInsn.registerD)
        assertEquals(
            "$SCREEN->sheetPanel(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;",
            (invokeInsn as ReferenceInstruction).reference.toString(),
        )
        assertEquals(Opcode.MOVE_RESULT_OBJECT, lowInsns[5].opcode)
        assertEquals(4, (lowInsns[5] as OneRegisterInstruction).registerA)
        assertEquals(Opcode.CHECK_CAST, lowInsns[6].opcode)

        // High modifier (v18 >= 16) falls back to contiguous dead local pair + invoke-static/range.
        val highMod = syntheticMethod(
            definingClass = "Lx19;",
            name = "a",
            parameters = listOf("Ljava/lang/Object;", "Ljava/lang/Object;", "Ljava/lang/Object;"),
            returnType = "Ljava/lang/Object;",
            accessFlags = AccessFlags.PUBLIC.value or AccessFlags.FINAL.value,
            registerCount = 26, // 22 locals + 4 params (p0=v22)
            smali = """
                sget-object v9, Ldu;->w:Lpi1;
                invoke-static/range {v18 .. v19}, Lpme;->e(La5a;F)La5a;
                move-result-object v18
                return-object v18
            """,
        )
        hookSheets(highMod)
        val highInsns = highMod.instructions.toList()
        assertEquals(Opcode.MOVE_OBJECT_FROM16, highInsns[3].opcode)
        assertEquals(18, (highInsns[3] as TwoRegisterInstruction).registerB)
        assertEquals(Opcode.MOVE_OBJECT_FROM16, highInsns[4].opcode)
        assertEquals(22, (highInsns[4] as TwoRegisterInstruction).registerB)
        val rangeCall = highInsns[5] as RegisterRangeInstruction
        assertEquals(Opcode.INVOKE_STATIC_RANGE, rangeCall.opcode)
        assertEquals(2, rangeCall.registerCount)
        assertEquals(
            "$SCREEN->sheetPanel(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;",
            (rangeCall as ReferenceInstruction).reference.toString(),
        )
        assertEquals(18, (highInsns[6] as OneRegisterInstruction).registerA)

        // Rejects missing Ldu;->w:Lpi1; or missing move-result-object.
        val missingAlign = syntheticMethod(
            definingClass = "Lx19;",
            name = "a",
            parameters = listOf("Ljava/lang/Object;", "Ljava/lang/Object;", "Ljava/lang/Object;"),
            returnType = "Ljava/lang/Object;",
            accessFlags = AccessFlags.PUBLIC.value,
            registerCount = 10,
            smali = "return-object p0",
        )
        assertFailsWith<PatchException> { hookSheets(missingAlign) }

        val missingResult = syntheticMethod(
            definingClass = "Lx19;",
            name = "a",
            parameters = listOf("Ljava/lang/Object;", "Ljava/lang/Object;", "Ljava/lang/Object;"),
            returnType = "Ljava/lang/Object;",
            accessFlags = AccessFlags.PUBLIC.value,
            registerCount = 10,
            smali = """
                sget-object v1, Ldu;->w:Lpi1;
                invoke-static {v0, v2}, Lpme;->e(La5a;F)La5a;
                return-object v0
            """,
        )
        assertFailsWith<PatchException> { hookSheets(missingResult) }
    }

    @Test
    fun `hookHomePages validates 4-bit modifier and page registers`() {
        val ok = syntheticMethod(
            definingClass = "Lhu7;",
            name = "f",
            parameters = listOf("Ljava/lang/Object;", "Ljava/lang/Object;", "Ljava/lang/Object;", "Ljava/lang/Object;"),
            returnType = "Ljava/lang/Object;",
            accessFlags = AccessFlags.PUBLIC.value,
            registerCount = 22,
            smali = """
                invoke-direct {v3, v1, v5, v2, v13}, Liu7;-><init>(Ljava/lang/Object;ILjava/lang/Object;B)V
                invoke-static {v15, v3}, Ljf8;->L(La5a;Lkotlin/jvm/functions/Function1;)La5a;
                move-result-object v1
                return-object v1
            """,
        )
        hookHomePages(ok)
        val okInsns = ok.instructions.toList()
        val call = okInsns[3] as FiveRegisterInstruction
        assertEquals(Opcode.INVOKE_STATIC, call.opcode)
        assertEquals(1, call.registerC)
        assertEquals(5, call.registerD)
        assertEquals("$SCREEN->homePage(Ljava/lang/Object;I)Ljava/lang/Object;", (call as ReferenceInstruction).reference.toString())

        val highModifier = syntheticMethod(
            definingClass = "Lhu7;",
            name = "f",
            parameters = listOf("Ljava/lang/Object;", "Ljava/lang/Object;", "Ljava/lang/Object;", "Ljava/lang/Object;"),
            returnType = "Ljava/lang/Object;",
            accessFlags = AccessFlags.PUBLIC.value,
            registerCount = 24,
            smali = """
                invoke-direct {v3, v1, v5, v2, v13}, Liu7;-><init>(Ljava/lang/Object;ILjava/lang/Object;B)V
                invoke-static {v15, v3}, Ljf8;->L(La5a;Lkotlin/jvm/functions/Function1;)La5a;
                move-result-object v16
                return-object v16
            """,
        )
        assertFailsWith<PatchException> { hookHomePages(highModifier) }

        val highPage = syntheticMethod(
            definingClass = "Lhu7;",
            name = "f",
            parameters = listOf("Ljava/lang/Object;", "Ljava/lang/Object;", "Ljava/lang/Object;", "Ljava/lang/Object;"),
            returnType = "Ljava/lang/Object;",
            accessFlags = AccessFlags.PUBLIC.value,
            registerCount = 26,
            smali = """
                invoke-direct/range {v15 .. v19}, Liu7;-><init>(Ljava/lang/Object;ILjava/lang/Object;B)V
                invoke-static {v1, v2}, Ljf8;->L(La5a;Lkotlin/jvm/functions/Function1;)La5a;
                move-result-object v1
                return-object v1
            """,
        )
        assertFailsWith<PatchException> { hookHomePages(highPage) }
    }

    @Test
    fun `hookHistoryCardSize resolves registers dynamically from Lro7 init and fails on invalid layouts`() {
        // Mirrors Lno7;->a: v6=Leq1;, v18..v29 with Z at v25 and FFFF at v26..v29, dead v5.
        val stock = syntheticMethod(
            definingClass = "Lno7;",
            name = "a",
            parameters = listOf("Ljava/lang/Object;", "Ljava/lang/Object;", "Ljava/lang/Object;"),
            returnType = "Ljava/lang/Object;",
            accessFlags = AccessFlags.PUBLIC.value,
            registerCount = 40,
            smali = """
                invoke-virtual {v6}, Leq1;->c()F
                move-result v17
                invoke-direct/range {v18 .. v29}, Lro7;-><init>(Ldc3;ZLcn6;Lqq7;ZLeb2;ZFFFF)V
                move-object/from16 v5, v18
                return-object v5
            """,
        )
        hookHistoryCardSize(stock)
        val stockInsns = stock.instructions.toList()
        assertEquals(Opcode.MOVE_FROM16, stockInsns[2].opcode)
        assertEquals(5, (stockInsns[2] as TwoRegisterInstruction).registerA)
        assertEquals(25, (stockInsns[2] as TwoRegisterInstruction).registerB)
        assertEquals(Opcode.INVOKE_VIRTUAL_RANGE, stockInsns[3].opcode)
        assertEquals(6, (stockInsns[3] as RegisterRangeInstruction).startRegister)
        assertEquals(25, (stockInsns[4] as OneRegisterInstruction).registerA)
        val fitCall = stockInsns[5] as RegisterRangeInstruction
        assertEquals(Opcode.INVOKE_STATIC_RANGE, fitCall.opcode)
        assertEquals(25, fitCall.startRegister)
        assertEquals(5, fitCall.registerCount)
        assertEquals("$LANDSCAPE->fitHistoryCard(FFFFF)F", (fitCall as ReferenceInstruction).reference.toString())
        assertEquals(26, (stockInsns[6] as OneRegisterInstruction).registerA)
        assertEquals(Opcode.MOVE_FROM16, stockInsns[7].opcode)
        assertEquals(25, (stockInsns[7] as TwoRegisterInstruction).registerA)
        assertEquals(5, (stockInsns[7] as TwoRegisterInstruction).registerB)

        // Shifted layout with reference param before FFFF uses move-object/from16 and dynamic registers.
        val shifted = syntheticMethod(
            definingClass = "Lno7;",
            name = "a",
            parameters = listOf("Ljava/lang/Object;", "Ljava/lang/Object;", "Ljava/lang/Object;"),
            returnType = "Ljava/lang/Object;",
            accessFlags = AccessFlags.PUBLIC.value,
            registerCount = 26,
            smali = """
                invoke-virtual {v2}, Leq1;->c()F
                move-result v3
                invoke-direct/range {v10 .. v15}, Lro7;-><init>(Ldc3;FFFF)V
                return-object v10
            """,
        )
        hookHistoryCardSize(shifted)
        val shiftedInsns = shifted.instructions.toList()
        assertEquals(Opcode.MOVE_OBJECT_FROM16, shiftedInsns[2].opcode)
        assertEquals(11, (shiftedInsns[2] as TwoRegisterInstruction).registerB)
        assertEquals(2, (shiftedInsns[3] as RegisterRangeInstruction).startRegister)
        val shiftedFit = shiftedInsns[5] as RegisterRangeInstruction
        assertEquals(11, shiftedFit.startRegister)
        assertEquals(5, shiftedFit.registerCount)
        assertEquals(12, (shiftedInsns[6] as OneRegisterInstruction).registerA)
        assertEquals(Opcode.MOVE_OBJECT_FROM16, shiftedInsns[7].opcode)

        // Rejects clobbered boxScope register.
        val clobberedScope = syntheticMethod(
            definingClass = "Lno7;",
            name = "a",
            parameters = listOf("Ljava/lang/Object;", "Ljava/lang/Object;", "Ljava/lang/Object;"),
            returnType = "Ljava/lang/Object;",
            accessFlags = AccessFlags.PUBLIC.value,
            registerCount = 26,
            smali = """
                invoke-virtual {v6}, Leq1;->c()F
                move-result v6
                invoke-direct/range {v10 .. v15}, Lro7;-><init>(ZFFFF)V
                return-object v10
            """,
        )
        assertFailsWith<PatchException> { hookHistoryCardSize(clobberedScope) }

        // Rejects wide parameter immediately before FFFF.
        val widePrev = syntheticMethod(
            definingClass = "Lno7;",
            name = "a",
            parameters = listOf("Ljava/lang/Object;", "Ljava/lang/Object;", "Ljava/lang/Object;"),
            returnType = "Ljava/lang/Object;",
            accessFlags = AccessFlags.PUBLIC.value,
            registerCount = 26,
            smali = """
                invoke-virtual {v6}, Leq1;->c()F
                move-result v3
                invoke-direct/range {v10 .. v16}, Lro7;-><init>(JFFFF)V
                return-object v10
            """,
        )
        assertFailsWith<PatchException> { hookHistoryCardSize(widePrev) }
    }

    @Test
    fun `hookHistoryGridColumns hooks the 3-column Lfx6 init before history-grid`() {
        val method = syntheticMethod(
            definingClass = "Lgo6;",
            name = "a",
            parameters = listOf("Ljava/lang/Object;", "Ljava/lang/Object;", "Ljava/lang/Object;"),
            returnType = "Ljava/lang/Object;",
            accessFlags = AccessFlags.PUBLIC.value,
            registerCount = 20,
            smali = """
                new-instance v5, Lfx6;
                const/4 v10, 0x3
                invoke-direct {v5, v10}, Lfx6;-><init>(I)V
                const-string v13, "history-grid"
                return-object v5
            """,
        )
        hookHistoryGridColumns(method)
        val insns = method.instructions.toList()
        val call = insns[2] as RegisterRangeInstruction
        assertEquals(Opcode.INVOKE_STATIC_RANGE, call.opcode)
        assertEquals(10, call.startRegister)
        assertEquals(1, call.registerCount)
        assertEquals("$SCREEN->historyGridColumns(I)I", (call as ReferenceInstruction).reference.toString())
        assertEquals(Opcode.MOVE_RESULT, insns[3].opcode)
        assertEquals(10, (insns[3] as OneRegisterInstruction).registerA)
        assertEquals(Opcode.INVOKE_DIRECT, insns[4].opcode)

        val wrongColumns = syntheticMethod(
            definingClass = "Lgo6;",
            name = "a",
            parameters = listOf("Ljava/lang/Object;", "Ljava/lang/Object;", "Ljava/lang/Object;"),
            returnType = "Ljava/lang/Object;",
            accessFlags = AccessFlags.PUBLIC.value,
            registerCount = 20,
            smali = """
                new-instance v5, Lfx6;
                const/4 v10, 0x2
                invoke-direct {v5, v10}, Lfx6;-><init>(I)V
                const-string v13, "history-grid"
                return-object v5
            """,
        )
        assertFailsWith<PatchException> { hookHistoryGridColumns(wrongColumns) }
    }

    @Test
    fun `hookMemoriesDayViewer hooks photo size and all 24_5dp side padding sites with liveness safety`() {
        // Mirrors Lrm8;->a with fast-path v30..v32 for photoSize, fast-path v6..v8 for pager padding,
        // and fallback 3-dead-register range for the zoomed-photo padding where v3/v4 are live.
        val method = syntheticMethod(
            definingClass = "Lrm8;",
            name = "a",
            parameters = listOf("Ljava/lang/Object;", "Ljava/lang/Object;", "Ljava/lang/Object;"),
            returnType = "Ljava/lang/Object;",
            accessFlags = AccessFlags.PUBLIC.value,
            registerCount = 54, // 50 locals + 4 params
            smali = """
                invoke-virtual {v5}, Leq1;->d()F
                move-result v31
                const/high16 v6, 0x42440000
                sub-float v6, v31, v6
                const/4 v8, 0x0
                add-float v30, v6, v8
                invoke-virtual {v5}, Leq1;->c()F
                move-result v6
                move/from16 v46, v30
                const/high16 v6, 0x41c40000
                const/4 v13, 0x2
                invoke-static {v13, v6}, Lo0h;->f(IF)Lf3b;
                move-result-object v8
                move/from16 v13, v46
                invoke-static {v12, v13}, Lpme;->e(La5a;F)La5a;
                move-result-object v12
                move/from16 v3, v30
                move/from16 v4, v46
                const/high16 v2, 0x41c40000
                invoke-interface {v1, v2}, Lza4;->I0(F)I
                invoke-interface {v1, v3}, Lza4;->I0(F)I
                invoke-static {v12, v4}, Lpme;->m(La5a;F)La5a;
                return-object v12
            """,
        )
        hookMemoriesDayViewer(method)
        val insns = method.instructions.toList()
        val photoCalls = insns.withIndex().filter {
            (it.value as? ReferenceInstruction)?.reference?.toString() == "$SCREEN->memoriesDayPhotoSize(FFF)F"
        }
        assertEquals(1, photoCalls.size)
        val (photoIdx, photoInsn) = photoCalls.single()
        assertEquals(30, (photoInsn as RegisterRangeInstruction).startRegister)
        assertEquals(3, photoInsn.registerCount)
        assertEquals(30, (insns[photoIdx + 1] as OneRegisterInstruction).registerA)

        val padCalls = insns.withIndex().filter {
            (it.value as? ReferenceInstruction)?.reference?.toString() == "$SCREEN->memoriesDaySidePadding(FFF)F"
        }
        assertEquals(2, padCalls.size)
        // First site (v6, dead v7/v8) uses fast-path v6..v8 -> move-result v6.
        assertEquals(6, (padCalls[0].value as RegisterRangeInstruction).startRegister)
        assertEquals(6, (insns[padCalls[0].index + 1] as OneRegisterInstruction).registerA)
        // Second site (v2 with live v3/v4) must NOT clobber v3/v4 and writes result back into v2.
        val secondRange = padCalls[1].value as RegisterRangeInstruction
        assertFalse(3 in secondRange.startRegister until secondRange.startRegister + 3)
        assertFalse(4 in secondRange.startRegister until secondRange.startRegister + 3)
        assertEquals(2, (insns[padCalls[1].index + 1] as OneRegisterInstruction).registerA)

        val missingGutter = syntheticMethod(
            definingClass = "Lrm8;",
            name = "a",
            parameters = listOf("Ljava/lang/Object;", "Ljava/lang/Object;", "Ljava/lang/Object;"),
            returnType = "Ljava/lang/Object;",
            accessFlags = AccessFlags.PUBLIC.value,
            registerCount = 20,
            smali = "return-object p0",
        )
        assertFailsWith<PatchException> { hookMemoriesDayViewer(missingGutter) }
    }

    @Test
    fun `hookSheetStackScale hooks only the sub-float r-s pair in Lkp`() {
        val method = syntheticMethod(
            definingClass = "Lkp;",
            name = "invoke",
            parameters = listOf("Ljava/lang/Object;"),
            returnType = "Ljava/lang/Object;",
            accessFlags = AccessFlags.PUBLIC.value,
            registerCount = 12,
            smali = """
                const v2, 0x3da3d708
                mul-float/2addr v1, v2
                sub-float/2addr v4, v1
                invoke-virtual {v0, v4}, Lk4d;->r(F)V
                invoke-virtual {v0, v4}, Lk4d;->s(F)V
                invoke-virtual {v0, v1}, Lk4d;->r(F)V
                return-object v0
            """,
        )
        hookSheetStackScale(method)
        val insns = method.instructions.toList()
        val call = insns[3] as RegisterRangeInstruction
        assertEquals(Opcode.INVOKE_STATIC_RANGE, call.opcode)
        assertEquals(4, call.startRegister)
        assertEquals(1, call.registerCount)
        assertEquals("$SCREEN->sheetStackScale(F)F", (call as ReferenceInstruction).reference.toString())
        assertEquals(4, (insns[4] as OneRegisterInstruction).registerA)
        assertEquals("Lk4d;->r(F)V", (insns[5] as ReferenceInstruction).reference.toString())

        val missingSub = syntheticMethod(
            definingClass = "Lkp;",
            name = "invoke",
            parameters = listOf("Ljava/lang/Object;"),
            returnType = "Ljava/lang/Object;",
            accessFlags = AccessFlags.PUBLIC.value,
            registerCount = 10,
            smali = """
                invoke-virtual {v0, v4}, Lk4d;->r(F)V
                invoke-virtual {v0, v4}, Lk4d;->s(F)V
                return-object v0
            """,
        )
        assertFailsWith<PatchException> { hookSheetStackScale(missingSub) }
    }

    @Test
    fun `hookSheetStackDim hooks the 0_35f dim alpha before Ly33 b`() {
        val method = syntheticMethod(
            definingClass = "La29;",
            name = "invoke",
            parameters = listOf("Ljava/lang/Object;"),
            returnType = "Ljava/lang/Object;",
            accessFlags = AccessFlags.PUBLIC.value,
            registerCount = 12,
            smali = """
                const v4, 0x3eb33333
                mul-float/2addr v0, v4
                invoke-static {v0, v2, v3}, Ly33;->b(FJ)J
                move-result-wide v2
                return-object v1
            """,
        )
        hookSheetStackDim(method)
        val insns = method.instructions.toList()
        val call = insns[2] as RegisterRangeInstruction
        assertEquals(Opcode.INVOKE_STATIC_RANGE, call.opcode)
        assertEquals(0, call.startRegister)
        assertEquals(1, call.registerCount)
        assertEquals("$SCREEN->sheetStackDimAlpha(F)F", (call as ReferenceInstruction).reference.toString())
        assertEquals(0, (insns[3] as OneRegisterInstruction).registerA)
        assertEquals("Ly33;->b(FJ)J", (insns[4] as ReferenceInstruction).reference.toString())

        val wrongConst = syntheticMethod(
            definingClass = "La29;",
            name = "invoke",
            parameters = listOf("Ljava/lang/Object;"),
            returnType = "Ljava/lang/Object;",
            accessFlags = AccessFlags.PUBLIC.value,
            registerCount = 12,
            smali = """
                const v4, 0x3f000000
                mul-float/2addr v0, v4
                invoke-static {v0, v2, v3}, Ly33;->b(FJ)J
                return-object v1
            """,
        )
        assertFailsWith<PatchException> { hookSheetStackDim(wrongConst) }
    }

    @Test
    fun `hookHistoryReplyOuterPadding hooks symmetric 20dp Lo0h M before closed bar`() {
        val method = syntheticMethod(
            definingClass = "Lno7;",
            name = "a",
            parameters = listOf("Ljava/lang/Object;", "Ljava/lang/Object;", "Ljava/lang/Object;"),
            returnType = "Ljava/lang/Object;",
            accessFlags = AccessFlags.PUBLIC.value,
            registerCount = 28,
            smali = """
                const/16 v20, 0x0
                const/16 v21, 0xa
                const/high16 v17, 0x41a00000
                const/16 v18, 0x0
                move/from16 v19, v17
                invoke-static/range {v16 .. v21}, Lo0h;->M(La5a;FFFFI)La5a;
                move-result-object v1
                const-string v6, "history-reply-closed-bar"
                return-object v1
            """,
        )
        hookHistoryReplyOuterPadding(method)
        val insns = method.instructions.toList()
        val call = insns[5] as RegisterRangeInstruction
        assertEquals(Opcode.INVOKE_STATIC_RANGE, call.opcode)
        assertEquals(17, call.startRegister)
        assertEquals(1, call.registerCount)
        assertEquals(
            "$SCREEN->historyReplyOuterHorizontalPadding(F)F",
            (call as ReferenceInstruction).reference.toString(),
        )
        assertEquals(17, (insns[6] as OneRegisterInstruction).registerA)
        val mirror = insns[7] as TwoRegisterInstruction
        assertEquals(Opcode.MOVE_FROM16, mirror.opcode)
        assertEquals(19, mirror.registerA)
        assertEquals(17, mirror.registerB)
        assertEquals("Lo0h;->M(La5a;FFFFI)La5a;", (insns[8] as ReferenceInstruction).reference.toString())

        val asymmetric = syntheticMethod(
            definingClass = "Lno7;",
            name = "a",
            parameters = listOf("Ljava/lang/Object;", "Ljava/lang/Object;", "Ljava/lang/Object;"),
            returnType = "Ljava/lang/Object;",
            accessFlags = AccessFlags.PUBLIC.value,
            registerCount = 28,
            smali = """
                const/high16 v17, 0x41a00000
                const/16 v18, 0x0
                const/16 v19, 0x0
                invoke-static/range {v16 .. v21}, Lo0h;->M(La5a;FFFFI)La5a;
                const-string v6, "history-reply-closed-bar"
                return-object v16
            """,
        )
        assertFailsWith<PatchException> { hookHistoryReplyOuterPadding(asymmetric) }
    }

    @Test
    fun `hookRecipientStripPadding and hookRecipientStripScrollPadding hook 46dp padding`() {
        val strip = syntheticMethod(
            definingClass = "Lv2e;",
            name = "invoke",
            parameters = listOf("Ljava/lang/Object;", "Ljava/lang/Object;"),
            returnType = "Ljava/lang/Object;",
            accessFlags = AccessFlags.PUBLIC.value,
            registerCount = 20,
            smali = """
                const-string v12, "recipient-strip"
                invoke-static {v3, v12}, Ledh;->g0(La5a;Ljava/lang/String;)La5a;
                move-result-object v3
                const/high16 v12, 0x42380000
                invoke-static {v4, v12}, Lo0h;->f(IF)Lf3b;
                move-result-object v4
                return-object v4
            """,
        )
        hookRecipientStripPadding(strip)
        val stripInsns = strip.instructions.toList()
        val stripCall = stripInsns[4] as RegisterRangeInstruction
        assertEquals(12, stripCall.startRegister)
        assertEquals(
            "$SCREEN->recipientStripHorizontalPadding(F)F",
            (stripCall as ReferenceInstruction).reference.toString(),
        )
        assertEquals(12, (stripInsns[5] as OneRegisterInstruction).registerA)
        assertEquals("Lo0h;->f(IF)Lf3b;", (stripInsns[6] as ReferenceInstruction).reference.toString())

        val scroll = syntheticMethod(
            definingClass = "Lc3e;",
            name = "c",
            parameters = listOf("Lza4;", "Lgz8;", "Lep3;", "F", "I"),
            returnType = "V",
            accessFlags = AccessFlags.PUBLIC.value or AccessFlags.STATIC.value,
            registerCount = 13,
            smali = """
                const/high16 v0, 0x42380000
                invoke-interface {p0, v0}, Lza4;->I0(F)I
                move-result v0
                return-void
            """,
        )
        hookRecipientStripScrollPadding(scroll)
        val scrollInsns = scroll.instructions.toList()
        val scrollCall = scrollInsns[1] as RegisterRangeInstruction
        assertEquals(0, scrollCall.startRegister)
        assertEquals(
            "$SCREEN->recipientStripHorizontalPadding(F)F",
            (scrollCall as ReferenceInstruction).reference.toString(),
        )
        assertEquals(0, (scrollInsns[2] as OneRegisterInstruction).registerA)
        assertEquals("Lza4;->I0(F)I", (scrollInsns[3] as ReferenceInstruction).reference.toString())

        val wrongStripPad = syntheticMethod(
            definingClass = "Lv2e;",
            name = "invoke",
            parameters = listOf("Ljava/lang/Object;", "Ljava/lang/Object;"),
            returnType = "Ljava/lang/Object;",
            accessFlags = AccessFlags.PUBLIC.value,
            registerCount = 20,
            smali = """
                const-string v12, "recipient-strip"
                const/high16 v12, 0x41a00000
                invoke-static {v4, v12}, Lo0h;->f(IF)Lf3b;
                return-object v4
            """,
        )
        assertFailsWith<PatchException> { hookRecipientStripPadding(wrongStripPad) }
        assertFailsWith<PatchException> {
            hookRecipientStripScrollPadding(
                syntheticMethod(
                    definingClass = "Lc3e;",
                    name = "c",
                    parameters = listOf("Lza4;", "Lgz8;", "Lep3;", "F", "I"),
                    returnType = "V",
                    accessFlags = AccessFlags.PUBLIC.value or AccessFlags.STATIC.value,
                    registerCount = 13,
                    smali = "return-void",
                ),
            )
        }
    }

    @Test
    fun `hookSendHeaderAndSave wraps both header and save button modifiers in Ltl2 d`() {
        val method = syntheticMethod(
            definingClass = "Ltl2;",
            name = "d",
            parameters = listOf("Z"),
            returnType = "V",
            accessFlags = AccessFlags.PUBLIC.value or AccessFlags.STATIC.value,
            registerCount = 20,
            smali = """
                invoke-static {v3, v11}, Ljf8;->L(La5a;Lkotlin/jvm/functions/Function1;)La5a;
                move-result-object v3
                invoke-static/range {v3 .. v13}, Ltl2;->e(Ljava/lang/String;ILa5a;FZFJLso6;II)V
                invoke-static {v0, v1}, Ljf8;->L(La5a;Lkotlin/jvm/functions/Function1;)La5a;
                move-result-object v0
                invoke-static/range {v2 .. v7}, Lggh;->b(ILso6;La5a;Lkotlin/jvm/functions/Function0;ZZ)V
                return-void
            """,
        )
        hookSendHeaderAndSave(method)
        val insns = method.instructions.toList()
        val headerCall = insns[2] as RegisterRangeInstruction
        assertEquals(3, headerCall.startRegister)
        assertEquals("$SCREEN->sendHeader(Ljava/lang/Object;)Ljava/lang/Object;", (headerCall as ReferenceInstruction).reference.toString())
        assertEquals(3, (insns[3] as OneRegisterInstruction).registerA)
        assertEquals(Opcode.CHECK_CAST, insns[4].opcode)

        val saveCall = insns[8] as RegisterRangeInstruction
        assertEquals(0, saveCall.startRegister)
        assertEquals("$SCREEN->sendSave(Ljava/lang/Object;)Ljava/lang/Object;", (saveCall as ReferenceInstruction).reference.toString())
        assertEquals(0, (insns[9] as OneRegisterInstruction).registerA)
        assertEquals(Opcode.CHECK_CAST, insns[10].opcode)

        val missingSave = syntheticMethod(
            definingClass = "Ltl2;",
            name = "d",
            parameters = listOf("Z"),
            returnType = "V",
            accessFlags = AccessFlags.PUBLIC.value or AccessFlags.STATIC.value,
            registerCount = 20,
            smali = """
                invoke-static {v3, v11}, Ljf8;->L(La5a;Lkotlin/jvm/functions/Function1;)La5a;
                move-result-object v3
                invoke-static/range {v3 .. v13}, Ltl2;->e(Ljava/lang/String;ILa5a;FZFJLso6;II)V
                return-void
            """,
        )
        assertFailsWith<PatchException> { hookSendHeaderAndSave(missingSave) }
    }

    @Test
    fun `hookMemoriesDayViewer falls back to 3 contiguous dead registers when side and width are non-adjacent`() {
        val method = syntheticMethod(
            definingClass = "Lrm8;",
            name = "a",
            parameters = listOf("Ljava/lang/Object;", "Ljava/lang/Object;", "Ljava/lang/Object;"),
            returnType = "Ljava/lang/Object;",
            accessFlags = AccessFlags.PUBLIC.value,
            registerCount = 26, // 22 locals + 4 params
            smali = """
                invoke-virtual {v5}, Leq1;->d()F
                move-result v14
                const/high16 v6, 0x42440000
                sub-float v10, v14, v6
                invoke-virtual {v5}, Leq1;->c()F
                move-result v6
                const/high16 v2, 0x41c40000
                const/4 v13, 0x2
                invoke-static {v13, v2}, Lo0h;->f(IF)Lf3b;
                move-result-object v8
                invoke-static {v12, v10}, Lpme;->e(La5a;F)La5a;
                move-result-object v12
                return-object v12
            """,
        )
        hookMemoriesDayViewer(method)
        val insns = method.instructions.toList()
        val photoIdx = insns.indexOfFirst {
            (it as? ReferenceInstruction)?.reference?.toString() == "$SCREEN->memoriesDayPhotoSize(FFF)F"
        }
        assertTrue(photoIdx >= 3)
        val range = insns[photoIdx] as RegisterRangeInstruction
        assertEquals(3, range.registerCount)
        assertEquals(10, (insns[photoIdx - 3] as TwoRegisterInstruction).registerB)
        assertEquals(14, (insns[photoIdx - 2] as TwoRegisterInstruction).registerB)
        assertEquals(6, (insns[photoIdx - 1] as TwoRegisterInstruction).registerB)
        assertEquals(10, (insns[photoIdx + 1] as OneRegisterInstruction).registerA)
    }

    @Test
    fun `internal modifier and camera helpers wrap expected registers and reject missing anchors`() {
        val tagMethod = syntheticMethod(
            definingClass = "Ledh;",
            name = "g0",
            parameters = listOf("La5a;", "Ljava/lang/String;"),
            returnType = "La5a;",
            accessFlags = AccessFlags.PUBLIC.value or AccessFlags.STATIC.value,
            registerCount = 3, // 1 local + 2 params (p0=v1, p1=v2)
            smali = "return-object p0",
        )
        hookTestTag(tagMethod)
        assertEquals(
            "$SCREEN->tagged(Ljava/lang/Object;Ljava/lang/String;)Ljava/lang/Object;",
            (tagMethod.instructions.first() as ReferenceInstruction).reference.toString(),
        )
        assertFailsWith<PatchException> {
            hookTestTag(
                syntheticMethod(
                    definingClass = "Ledh;",
                    name = "g0",
                    parameters = listOf("La5a;", "Ljava/lang/String;"),
                    returnType = "La5a;",
                    accessFlags = AccessFlags.PUBLIC.value or AccessFlags.STATIC.value,
                    registerCount = 18, // 16 locals -> p0=v16 >= 16
                    smali = "return-object p0",
                ),
            )
        }

        val pageTitles = syntheticMethod(
            definingClass = "Ljh9;",
            name = "a",
            parameters = listOf("Ljava/lang/Object;"),
            returnType = "V",
            accessFlags = AccessFlags.PUBLIC.value,
            registerCount = 10,
            smali = """
                invoke-static {v0, v1, v2, v3, v4}, Lye7;->c(ILso6;La5a;Ljava/lang/String;Lkotlin/jvm/functions/Function0;)V
                invoke-static {v0, v1, v5, v3, v4}, Lye7;->c(ILso6;La5a;Ljava/lang/String;Lkotlin/jvm/functions/Function0;)V
                return-void
            """,
        )
        hookPageTitles(pageTitles)
        assertEquals(
            2,
            pageTitles.instructions.count {
                (it as? ReferenceInstruction)?.reference?.toString() == "$SCREEN->pageTitle(Ljava/lang/Object;)Ljava/lang/Object;"
            },
        )

        val shutter = syntheticMethod(
            definingClass = "Lsh;",
            name = "a",
            parameters = listOf("F"),
            returnType = "V",
            accessFlags = AccessFlags.PUBLIC.value or AccessFlags.STATIC.value,
            registerCount = 6,
            smali = """
                const-string v0, "recording square"
                invoke-static {v1, p0}, Lpme;->m(La5a;F)La5a;
                move-result-object v1
                return-void
            """,
        )
        hookShutter(shutter)
        assertEquals("$SCREEN->shutterSize(F)F", (shutter.instructions.first() as ReferenceInstruction).reference.toString())
        assertTrue(
            shutter.instructions.any {
                (it as? ReferenceInstruction)?.reference?.toString() == "$SCREEN->cameraShutter(Ljava/lang/Object;)Ljava/lang/Object;"
            },
        )

        val iconRot = syntheticMethod(
            definingClass = "Lqk2;",
            name = "a",
            parameters = listOf("Lt72;"),
            returnType = "V",
            accessFlags = AccessFlags.PUBLIC.value or AccessFlags.STATIC.value,
            registerCount = 4,
            smali = """
                iget v1, p0, Lt72;->n:I
                return-void
            """,
        )
        hookIconRotation(iconRot)
        assertEquals(
            "$SCREEN->iconDegrees(I)I",
            (iconRot.instructions.toList()[1] as ReferenceInstruction).reference.toString(),
        )

        val camLayout = syntheticMethod(
            definingClass = "Lcam;",
            name = "a",
            parameters = emptyList(),
            returnType = "V",
            accessFlags = AccessFlags.PUBLIC.value or AccessFlags.STATIC.value,
            registerCount = 6,
            smali = """
                invoke-direct {v0, v1}, Liv7;-><init>(Lni1;)V
                invoke-static {v2, v3}, Lpme;->m(La5a;F)La5a;
                move-result-object v2
                return-void
            """,
        )
        hookCameraLayout(camLayout)
        assertTrue(
            camLayout.instructions.any {
                (it as? ReferenceInstruction)?.reference?.toString() == "$SCREEN->cameraPreview(Ljava/lang/Object;)Ljava/lang/Object;"
            },
        )

        val camFooter = syntheticMethod(
            definingClass = "Lfoot;",
            name = "a",
            parameters = emptyList(),
            returnType = "V",
            accessFlags = AccessFlags.PUBLIC.value or AccessFlags.STATIC.value,
            registerCount = 10,
            smali = """
                invoke-static/range {v2 .. v7}, Lpf7;->a(ZLkzf;La5a;Ldc3;Lso6;I)V
                return-void
            """,
        )
        hookCameraFooter(camFooter)
        val leftCtrl = camFooter.instructions.first() as RegisterRangeInstruction
        assertEquals(4, leftCtrl.startRegister)
        assertEquals("$SCREEN->cameraLeftControl(Ljava/lang/Object;)Ljava/lang/Object;", (leftCtrl as ReferenceInstruction).reference.toString())

        val histCard = syntheticMethod(
            definingClass = "Lgl7;",
            name = "c",
            parameters = emptyList(),
            returnType = "V",
            accessFlags = AccessFlags.PUBLIC.value or AccessFlags.STATIC.value,
            registerCount = 6,
            smali = """
                invoke-static {v2, v3}, Lpme;->m(La5a;F)La5a;
                move-result-object v2
                return-void
            """,
        )
        hookHistoryCard(histCard)
        assertTrue(
            histCard.instructions.any {
                (it as? ReferenceInstruction)?.reference?.toString() == "$SCREEN->historyCard(Ljava/lang/Object;)Ljava/lang/Object;"
            },
        )

        val histReply = syntheticMethod(
            definingClass = "Lno7;",
            name = "a",
            parameters = emptyList(),
            returnType = "V",
            accessFlags = AccessFlags.PUBLIC.value or AccessFlags.STATIC.value,
            registerCount = 6,
            smali = """
                invoke-static {v2}, Lkod;->o(La5a;)La5a;
                move-result-object v2
                const-string v3, "history-reply-closed-bar"
                return-void
            """,
        )
        hookHistoryReply(histReply)
        assertTrue(
            histReply.instructions.any {
                (it as? ReferenceInstruction)?.reference?.toString() == "$SCREEN->historyReply(Ljava/lang/Object;)Ljava/lang/Object;"
            },
        )
    }

    private fun manifest(activities: String) = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(
        """<manifest xmlns:android="http://schemas.android.com/apk/res/android">
            <application>$activities</application>
        </manifest>""".byteInputStream(),
    )

    private fun routeMethod(smali: String) = ImmutableMethod(
        "Lcg;", "invoke", emptyList(), "Ljava/lang/Object;", AccessFlags.PUBLIC.value,
        null, null, MutableMethodImplementation(26),
    ).toMutable().apply { addInstructions(0, smali.trimIndent()) }

    private fun syntheticMethod(
        definingClass: String,
        name: String,
        parameters: List<String>,
        returnType: String,
        accessFlags: Int,
        registerCount: Int,
        smali: String,
    ) = ImmutableMethod(
        definingClass,
        name,
        parameters.map { ImmutableMethodParameter(it, emptySet(), null) },
        returnType,
        accessFlags,
        null,
        null,
        MutableMethodImplementation(registerCount),
    ).toMutable().apply { addInstructions(0, smali.trimIndent()) }
}
