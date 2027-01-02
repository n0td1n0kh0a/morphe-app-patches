package me.toidicakhia.patches.t2s

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.removeInstruction
import app.morphe.patcher.patch.*
import app.morphe.patcher.util.matchSingle
import app.morphe.patcher.util.proxy.mutableTypes.MutableClass
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction10x
import com.android.tools.smali.dexlib2.Opcode
import me.toidicakhia.patches.util.addPublicInstanceField

private const val COMPACT_RULES_HELPER =
    "Lme/toidicakhia/extension/t2s/T2sCompactRules;"
private const val PREMADE_HEADER_LAMBDA = "Ll/ew5;"
private const val RULE_LIST_LAMBDA = "Ll/rw5;"
private const val RULE_UI_HELPERS = "Ll/ta;"
private const val LAZY_LIST_SCOPE = "Ll/hz2;"
private const val PREMADE_LIST_FIELD = "t2sPremade"

/**
 * Turns the "Pre-made rules" section into one compact strip while keeping the
 * stock section header:
 *
 * - portrait / narrow (under 600dp): a three-column mini switch row inside one
 *   card (label over a compact Switch per rule);
 * - landscape / wide (600dp+): a single row of tappable status chips showing
 *   the short rule name and On/Off state.
 *
 * Both layouts are driven by a filtered display list prepared from the query
 * observed in the Compose content, so the "Search rules" filter still hides
 * non-matching pre-made rules.
 */
internal fun patchCompactPremadeRules() {
    val headerClass = mutableClassDefBy(PREMADE_HEADER_LAMBDA)
    headerClass.addPublicInstanceField(PREMADE_LIST_FIELD, "Ljava/util/List;")

    patchPremadeListCapture()
    suppressStockPremadeRows()
    rewritePremadeHeaderLambda()
    installCompactRuleComposables(mutableClassDefBy(RULE_UI_HELPERS))
}

private fun MutableClass.addSyntheticStaticMethod(
    name: String,
    parameterTypes: List<String>,
    returnType: String,
    registerCount: Int,
    body: String,
): MutableMethod {
    val method = MutableMethod(
        ImmutableMethod(
            type,
            name,
            parameterTypes.map { ImmutableMethodParameter(it, emptySet(), null) },
            returnType,
            AccessFlags.PUBLIC.value or AccessFlags.STATIC.value,
            emptySet(),
            emptySet(),
            ImmutableMethodImplementation(
                registerCount,
                listOf(ImmutableInstruction10x(Opcode.NOP)),
                emptyList(),
                emptyList(),
            ),
        ),
    )
    method.addInstructions(0, body.trimIndent())
    method.removeInstruction(method.implementation!!.instructions.lastIndex)
    methods.add(method)
    return method
}

private fun MutableMethod.requireIndex(
    description: String,
    predicate: (index: Int, instruction: ReferenceInstruction) -> Boolean,
): Int {
    val instructions = implementation?.instructions?.toList()
        ?: throw PatchException("$definingClass->$name has no implementation.")
    return instructions.indices.firstOrNull { index ->
        val instruction = instructions[index] as? ReferenceInstruction ?: return@firstOrNull false
        predicate(index, instruction)
    } ?: throw PatchException("Could not find $description in $definingClass->$name.")
}

/**
 * rw5.M creates the header lambda (Ll/ew5) before it loads the pre-made list.
 * Store the full pre-made list on that lambda so the compact strip can number
 * rules from their original position even while a search filter is active.
 */
private fun patchPremadeListCapture() {
    val method = T2sRuleListFingerprint.matchSingle().method
    val instructions = method.implementation?.instructions?.toList()
        ?: throw PatchException("$RULE_LIST_LAMBDA->M has no implementation.")
    val initIndex = instructions.indexOfFirst { instruction ->
        val ref = (instruction as? ReferenceInstruction)?.reference as? MethodReference
        ref != null && ref.definingClass == PREMADE_HEADER_LAMBDA && ref.name == "<init>"
    }
    if (initIndex < 0) {
        throw PatchException("Could not find the pre-made header lambda construction in $RULE_LIST_LAMBDA->M.")
    }
    val headerRegister = (0 until initIndex).reversed().firstNotNullOfOrNull { index ->
        val instruction = instructions[index]
        if (instruction.opcode == Opcode.NEW_INSTANCE &&
            ((instruction as? ReferenceInstruction)?.reference?.toString()) == PREMADE_HEADER_LAMBDA
        ) {
            (instruction as? OneRegisterInstruction)?.registerA
        } else {
            null
        }
    } ?: throw PatchException("Could not read the pre-made header lambda register in $RULE_LIST_LAMBDA->M.")
    method.addInstructions(
        initIndex + 1,
        """
            iget-object v9, p0, $RULE_LIST_LAMBDA->E:Ljava/util/List;
            iput-object v9, v$headerRegister, $PREMADE_HEADER_LAMBDA->$PREMADE_LIST_FIELD:Ljava/util/List;
        """.trimIndent(),
    )
}

/**
 * rw5.M emits the pre-made rows through LazyListScope.items(count, ...). The
 * compact strip is rendered by the header item itself, so the stock items call
 * gets a count of zero and the big cards are no longer composed.
 */
private fun suppressStockPremadeRows() {
    val method = T2sRuleListFingerprint.matchSingle().method
    val callIndex = method.requireIndex("pre-made items call") { _, instruction ->
        val ref = instruction.reference as? MethodReference
        ref != null && ref.definingClass == LAZY_LIST_SCOPE && ref.name == "a" &&
            ref.parameterTypes == listOf("I", "Ll/q52;", "Ll/q52;", "Ll/zk0;")
    }
    method.addInstructions(callIndex, "const/4 v4, 0x0")
}

/**
 * Replaces the header lambda body: renders the dropdown card (title with the
 * active rule count and a chevron) and its expanded body. The stock "Pre-made
 * rules" title is no longer drawn separately; the dropdown card is the section
 * header. The lambda's own modifier (E) is passed to the dropdown so wide
 * layouts keep the same centered content column as the rule cards.
 */
private fun rewritePremadeHeaderLambda() {
    val headerClass = mutableClassDefBy(PREMADE_HEADER_LAMBDA)
    val method = headerClass.methods.firstOrNull { candidate ->
        candidate.name == "I" && candidate.parameterTypes.map { it.toString() } ==
            listOf("Ljava/lang/Object;", "Ljava/lang/Object;", "Ljava/lang/Object;")
    } ?: throw PatchException("Could not find $PREMADE_HEADER_LAMBDA->I.")
    val count = method.implementation?.instructions?.count()
        ?: throw PatchException("$PREMADE_HEADER_LAMBDA->I has no implementation.")
    repeat(count) { method.removeInstruction(0) }
    method.addInstructions(
        0,
        """
            check-cast p1, Ll/gx2;
            move-object v3, p2
            check-cast v3, Ll/fn0;
            iget-object v0, p0, $PREMADE_HEADER_LAMBDA->$PREMADE_LIST_FIELD:Ljava/util/List;
            iget-object v1, p0, $PREMADE_HEADER_LAMBDA->E:Ll/jg3;
            invoke-static {v0, v1, v3}, Ll/ta;->t2sCompactPremade(Ljava/util/List;Ll/jg3;Ll/fn0;)V
            sget-object p1, Ll/he6;->a:Ll/he6;
            return-object p1
        """.trimIndent(),
    )
}

private fun installCompactRuleComposables(helperClass: MutableClass) {
    // Entry point rendered by the pre-made header item: a dropdown card whose
    // header row shows the title and active count, and whose body (one card
    // with a label + switch per rule, identical in portrait and landscape) is
    // shown only while the remembered state is true.
    helperClass.addSyntheticStaticMethod(
        name = "t2sCompactPremade",
        parameterTypes = listOf("Ljava/util/List;", "Ll/jg3;", "Ll/fn0;"),
        returnType = "V",
        registerCount = 10,
        body = """
            move-object/from16 v0, p2
            check-cast v0, Ll/gn0;
            invoke-static {v0}, $RULE_UI_HELPERS->t2sObserveQuery(Ll/fn0;)Ll/dj3;
            move-result-object v1
            invoke-interface {v1}, Ll/h95;->getValue()Ljava/lang/Object;
            move-result-object v1
            check-cast v1, Ljava/lang/String;
            invoke-static {p0, v1}, $COMPACT_RULES_HELPER->prepare(Ljava/util/List;Ljava/lang/String;)V
            invoke-static {}, $COMPACT_RULES_HELPER->count()I
            move-result v1
            if-lez v1, :empty

            const v2, 0x7a1c0de7
            invoke-virtual {v0, v2}, Ll/gn0;->e(I)V

            const v2, 0x7a1c0de6
            invoke-virtual {v0, v2}, Ll/gn0;->e(I)V
            invoke-virtual {v0}, Ll/gn0;->b0()Ljava/lang/Object;
            move-result-object v3
            sget-object v4, Ll/fn0${'$'}a;->a:Ll/fn0${'$'}a${'$'}a;
            if-ne v3, v4, :state_ready
            sget-object v4, Ljava/lang/Boolean;->FALSE:Ljava/lang/Boolean;
            invoke-static {v4}, Ll/vb5;->u(Ljava/lang/Object;)Ll/pz3;
            move-result-object v3
            invoke-virtual {v0, v3}, Ll/gn0;->H0(Ljava/lang/Object;)V
            :state_ready
            const/4 v2, 0x0
            invoke-virtual {v0, v2}, Ll/gn0;->R(Z)V

            check-cast v3, Ll/dj3;
            move-object v4, v3
            invoke-static {p1, v4, v0}, $RULE_UI_HELPERS->t2sDropdownHeader(Ll/jg3;Ll/dj3;Ll/fn0;)V

            invoke-interface {v4}, Ll/dj3;->getValue()Ljava/lang/Object;
            move-result-object v2
            check-cast v2, Ljava/lang/Boolean;
            invoke-virtual {v2}, Ljava/lang/Boolean;->booleanValue()Z
            move-result v2
            if-eqz v2, :closed

            const v2, 0x7a1c0de2
            invoke-virtual {v0, v2}, Ll/gn0;->e(I)V
            invoke-static {p1, v0}, $RULE_UI_HELPERS->t2sPremadeBody(Ll/jg3;Ll/fn0;)V
            const/4 v2, 0x0
            invoke-virtual {v0, v2}, Ll/gn0;->R(Z)V
            :closed
            const/4 v2, 0x0
            invoke-virtual {v0, v2}, Ll/gn0;->R(Z)V
            return-void
            :empty
            return-void
        """.trimIndent(),
    )

    // Clickable dropdown header card: sits in the same centered column as the
    // rule cards, with 16dp horizontal inset.
    helperClass.addSyntheticStaticMethod(
        name = "t2sDropdownHeader",
        parameterTypes = listOf("Ll/jg3;", "Ll/dj3;", "Ll/fn0;"),
        returnType = "V",
        registerCount = 16,
        body = """
            move-object/from16 v0, p2
            check-cast v0, Ll/gn0;
            move-object/from16 v1, p0
            const/high16 v2, 0x41800000
            const/high16 v3, 0x41400000
            const/high16 v4, 0x41800000
            const/high16 v5, 0x40800000
            const/4 v6, 0x0
            invoke-static/range {v1 .. v6}, Ll/fb;->H(Ll/jg3;FFFFI)Ll/jg3;
            move-result-object v1
            sget-object v2, Ll/b25;->a:Ll/zt1;
            invoke-interface {v1, v2}, Ll/jg3;->l0(Ll/jg3;)Ll/jg3;
            move-result-object v1
            invoke-static {p1}, $COMPACT_RULES_HELPER->newExpandToggle(Ljava/lang/Object;)Ljava/lang/Object;
            move-result-object v2
            check-cast v2, Ll/o52;
            invoke-static {v1, v2}, Ll/zd0;->c(Ll/jg3;Ll/o52;)Ll/jg3;
            move-result-object v1
            invoke-static {p1}, $COMPACT_RULES_HELPER->newHeaderContent(Ljava/lang/Object;)Ljava/lang/Object;
            move-result-object v6
            check-cast v6, Ll/e62;
            const/4 v2, 0x1
            move-object v3, v1
            const/4 v4, 0x0
            const/4 v5, 0x0
            move-object v7, v0
            const/high16 v8, 0x30000
            const/16 v9, 0x18
            move v1, v2
            invoke-static/range {v1 .. v9}, Ll/dp2;->a(ZZLl/jg3;Ll/iv0;FLl/e62;Ll/fn0;II)V
            return-void
        """.trimIndent(),
    )

    // Content of the dropdown header card: title on the start, chevron on the
    // end. SpaceBetween keeps the chevron pinned even when the title wraps.
    helperClass.addSyntheticStaticMethod(
        name = "t2sDropdownHeaderContent",
        parameterTypes = listOf("Ll/dj3;", "Ll/fn0;"),
        returnType = "V",
        registerCount = 15,
        body = rowScaffoldBody(
            groupKey = "0x7a1c0de8",
            arrangement = "Ll/yh;->g:Ll/yh${'$'}f;",
            alignment = "Ll/t5${'$'}a;->j:Ll/bt${'$'}b;",
            paddingHex = listOf("0x41800000", "0x41400000", "0x41400000", "0x41400000"),
            rowKey1 = "0x7ab4aae9",
            rowKey2 = "-0x286e2e7f",
            baseModifierLine = "sget-object v1, Ll/b25;->a:Ll/zt1;",
            composerParam = "p1",
            children = """
                invoke-static {p0, v0}, $RULE_UI_HELPERS->t2sDropdownTitle(Ll/dj3;Ll/fn0;)V
                invoke-static {p0, v0}, $RULE_UI_HELPERS->t2sDropdownChevron(Ll/dj3;Ll/fn0;)V
            """.trimIndent(),
        ).trimIndent(),
    )

    // Header title text: "Pre-made rules (N rules active)". Reading each
    // displayed rule's LiveData state subscribes the title to toggle changes so
    // the active count updates immediately.
    helperClass.addSyntheticStaticMethod(
        name = "t2sDropdownTitle",
        parameterTypes = listOf("Ll/dj3;", "Ll/fn0;"),
        returnType = "V",
        registerCount = 32,
        body = """
            move-object/from16 v0, p1
            check-cast v0, Ll/gn0;
            const/4 v2, 0x0
            const/4 v3, 0x0
            invoke-static {}, $COMPACT_RULES_HELPER->fullCount()I
            move-result v5
            :loop
            if-ge v3, v5, :after_loop
            invoke-static {v3}, $COMPACT_RULES_HELPER->fullSlotState(I)Ljava/lang/Object;
            move-result-object v4
            if-eqz v4, :next
            check-cast v4, Ll/y33;
            invoke-static {v4, v0}, Ll/j0;->l(Ll/y33;Ll/fn0;)Ll/dj3;
            move-result-object v4
            invoke-interface {v4}, Ll/dj3;->getValue()Ljava/lang/Object;
            move-result-object v4
            check-cast v4, Ljava/lang/Boolean;
            if-eqz v4, :next
            invoke-virtual {v4}, Ljava/lang/Boolean;->booleanValue()Z
            move-result v4
            if-eqz v4, :next
            add-int/lit8 v2, v2, 0x1
            :next
            add-int/lit8 v3, v3, 0x1
            goto :loop
            :after_loop
            invoke-static {v2}, $COMPACT_RULES_HELPER->dropdownTitle(I)Ljava/lang/String;
            move-result-object v6
            sget-object v7, Ll/jg3${'$'}a;->D:Ll/jg3${'$'}a;
            sget-object v4, Ll/th0;->a:Ll/ja5;
            invoke-virtual {v0, v4}, Ll/gn0;->x(Ll/dc4;)Ljava/lang/Object;
            move-result-object v4
            check-cast v4, Ll/sh0;
            invoke-virtual {v4}, Ll/sh0;->f()J
            move-result-wide v8
            const-wide/16 v10, 0x0
            const/4 v12, 0x0
            const/4 v13, 0x0
            const/4 v14, 0x0
            const-wide/16 v15, 0x0
            const/16 v17, 0x0
            const/16 v18, 0x0
            const-wide/16 v19, 0x0
            const/16 v21, 0x0
            const/16 v22, 0x0
            const/16 v23, 0x1
            const/16 v24, 0x0
            sget-object v4, Ll/jd6;->a:Ll/ja5;
            invoke-virtual {v0, v4}, Ll/gn0;->x(Ll/dc4;)Ljava/lang/Object;
            move-result-object v4
            check-cast v4, Ll/id6;
            iget-object v4, v4, Ll/id6;->h:Ll/jz5;
            move-object/from16 v25, v4
            move-object/from16 v26, v0
            const/16 v27, 0x30
            const/16 v28, 0x0
            const/16 v29, 0x7ff8
            invoke-static/range {v6 .. v29}, Ll/qs5;->b(Ljava/lang/String;Ll/jg3;JJLl/n22;Ll/p22;Ll/v12;JLl/zo5;Ll/zn5;JIZILl/q52;Ll/jz5;Ll/fn0;III)V
            return-void
        """.trimIndent(),
    )

    // Dropdown chevron: arrow drop down while collapsed, arrow drop up while
    // expanded. Uses the app's own Material icon drawables.
    helperClass.addSyntheticStaticMethod(
        name = "t2sDropdownChevron",
        parameterTypes = listOf("Ll/dj3;", "Ll/fn0;"),
        returnType = "V",
        registerCount = 14,
        body = """
            move-object/from16 v0, p1
            check-cast v0, Ll/gn0;
            invoke-interface {p0}, Ll/dj3;->getValue()Ljava/lang/Object;
            move-result-object v1
            check-cast v1, Ljava/lang/Boolean;
            invoke-virtual {v1}, Ljava/lang/Boolean;->booleanValue()Z
            move-result v1
            const v2, 0x7f080127
            if-eqz v1, :use_icon
            const v2, 0x7f080128
            :use_icon
            invoke-static {v2, v0}, Ll/i90;->x(ILl/fn0;)Ll/fz3;
            move-result-object v6
            const/4 v7, 0x0
            sget-object v8, Ll/jg3${'$'}a;->D:Ll/jg3${'$'}a;
            const-wide/16 v9, 0x0
            move-object v11, v0
            const/16 v12, 0x38
            const/16 v13, 0x8
            invoke-static/range {v6 .. v13}, Ll/bi2;->b(Ll/fz3;Ljava/lang/String;Ll/jg3;JLl/fn0;II)V
            return-void
        """.trimIndent(),
    )

    // Dropdown body: one rounded card hosting the three-column switch row.
    // The same card is used in portrait and landscape so the three pre-made
    // rules share one background in every orientation.
    helperClass.addSyntheticStaticMethod(
        name = "t2sPremadeBody",
        parameterTypes = listOf("Ll/jg3;", "Ll/fn0;"),
        returnType = "V",
        registerCount = 12,
        body = """
            move-object v1, p0
            const/high16 v2, 0x41800000
            const/high16 v3, 0x41000000
            const/high16 v4, 0x41800000
            const/high16 v5, 0x41400000
            const/4 v6, 0x0
            invoke-static/range {v1 .. v6}, Ll/fb;->H(Ll/jg3;FFFFI)Ll/jg3;
            move-result-object v3
            invoke-static {}, $COMPACT_RULES_HELPER->newBodyContent()Ljava/lang/Object;
            move-result-object v6
            check-cast v6, Ll/e62;
            const/4 v1, 0x1
            const/4 v2, 0x1
            const/4 v4, 0x0
            const/4 v5, 0x0
            move-object v7, p1
            const/high16 v8, 0x30000
            const/16 v9, 0x18
            invoke-static/range {v1 .. v9}, Ll/dp2;->a(ZZLl/jg3;Ll/iv0;FLl/e62;Ll/fn0;II)V
            return-void
        """.trimIndent(),
    )

    // Content of the body card: one Row with three evenly spaced columns.
    helperClass.addSyntheticStaticMethod(
        name = "t2sPremadeBodyContent",
        parameterTypes = listOf("Ll/fn0;"),
        returnType = "V",
        registerCount = 15,
        body = rowScaffoldBody(
            groupKey = "0x7a1c0de5",
            arrangement = "Ll/yh;->f:Ll/yh${'$'}g;",
            alignment = "Ll/t5${'$'}a;->j:Ll/bt${'$'}b;",
            paddingHex = listOf("0x41000000", "0x41400000", "0x41000000", "0x41400000"),
            rowKey1 = "0x7ab4aae9",
            rowKey2 = "-0x286e2e7f",
            baseModifierLine = "sget-object v1, Ll/jg3${'$'}a;->D:Ll/jg3${'$'}a;",
            composerParam = "p0",
            children = """
                const/4 v1, 0x0
                invoke-static {v1, v0}, $RULE_UI_HELPERS->t2sPremadeSlot(ILl/fn0;)V
                const/4 v1, 0x1
                invoke-static {v1, v0}, $RULE_UI_HELPERS->t2sPremadeSlot(ILl/fn0;)V
                const/4 v1, 0x2
                invoke-static {v1, v0}, $RULE_UI_HELPERS->t2sPremadeSlot(ILl/fn0;)V
            """.trimIndent(),
        ).trimIndent(),
    )

    // One column: short label above a compact Switch, identical in portrait
    // and landscape.
    helperClass.addSyntheticStaticMethod(
        name = "t2sPremadeSlot",
        parameterTypes = listOf("I", "Ll/fn0;"),
        returnType = "V",
        registerCount = 32,
        body = """
            move/from16 v3, p0
            invoke-static {v3}, $COMPACT_RULES_HELPER->slotRule(I)Ljava/lang/Object;
            move-result-object v0
            if-eqz v0, :empty
            move-object/from16 v4, p1
            move-object/from16 v0, v4
            check-cast v0, Ll/gn0;
            invoke-static {v0}, $RULE_UI_HELPERS->t2sObserveQuery(Ll/fn0;)Ll/dj3;
            move-result-object v1
            invoke-interface {v1}, Ll/h95;->getValue()Ljava/lang/Object;
            move-result-object v1
            sget-object v4, Ll/jg3${'$'}a;->D:Ll/jg3${'$'}a;
            const/high16 v5, 0x40800000
            const/high16 v6, 0x40800000
            const/high16 v7, 0x40800000
            const/high16 v8, 0x40800000
            const/4 v9, 0x0
            invoke-static/range {v4 .. v9}, Ll/fb;->H(Ll/jg3;FFFFI)Ll/jg3;
            move-result-object v1
            sget-object v4, Ll/yo4;->a:Ll/yo4;
            const/high16 v5, 0x3f800000
            const/4 v6, 0x1
            invoke-virtual {v4, v1, v5, v6}, Ll/yo4;->b(Ll/jg3;FZ)Ll/jg3;
            move-result-object v1
            const v2, -0x1cd0f17e
            invoke-virtual {v0, v2}, Ll/gn0;->e(I)V
            sget-object v6, Ll/yh;->c:Ll/yh${'$'}j;
            sget-object v7, Ll/t5${'$'}a;->m:Ll/bt${'$'}a;
            invoke-static {v6, v7, v0}, Ll/uh0;->a(Ll/yh${'$'}k;Ll/bt${'$'}a;Ll/fn0;)Ll/gb3;
            move-result-object v6
            const v7, -0x4ee9b9da
            invoke-virtual {v0, v7}, Ll/gn0;->e(I)V
            sget-object v7, Ll/jo0;->e:Ll/ja5;
            invoke-virtual {v0, v7}, Ll/gn0;->x(Ll/dc4;)Ljava/lang/Object;
            move-result-object v7
            check-cast v7, Ll/w51;
            sget-object v8, Ll/jo0;->k:Ll/ja5;
            invoke-virtual {v0, v8}, Ll/gn0;->x(Ll/dc4;)Ljava/lang/Object;
            move-result-object v8
            check-cast v8, Ll/sv2;
            sget-object v9, Ll/jo0;->o:Ll/ja5;
            invoke-virtual {v0, v9}, Ll/gn0;->x(Ll/dc4;)Ljava/lang/Object;
            move-result-object v9
            check-cast v9, Ll/ik6;
            sget-object v10, Ll/zm0;->d:Ll/zm0${'$'}a;
            invoke-virtual {v10}, Ljava/lang/Object;->getClass()Ljava/lang/Class;
            sget-object v10, Ll/zm0${'$'}a;->b:Ll/kw2${'$'}a;
            invoke-static {v1}, Ll/z8;->n(Ll/jg3;)Ll/zk0;
            move-result-object v12
            iget-object v1, v0, Ll/gn0;->a:Ll/qh;
            instance-of v1, v1, Ll/qh;
            if-nez v1, :ok
            invoke-static {}, Ll/z8;->m()V
            const/4 v1, 0x0
            throw v1
            :ok
            invoke-virtual {v0}, Ll/gn0;->r()V
            iget-boolean v1, v0, Ll/gn0;->L:Z
            if-eqz v1, :use_node
            invoke-virtual {v0, v10}, Ll/gn0;->l(Ll/o52;)V
            goto :after_node
            :use_node
            invoke-virtual {v0}, Ll/gn0;->z()V
            :after_node
            const/4 v1, 0x0
            iput-boolean v1, v0, Ll/gn0;->x:Z
            sget-object v10, Ll/zm0${'$'}a;->e:Ll/zm0${'$'}a${'$'}c;
            invoke-static {v0, v6, v10}, Ll/wr0;->w(Ll/fn0;Ljava/lang/Object;Ll/e62;)V
            sget-object v6, Ll/zm0${'$'}a;->d:Ll/zm0${'$'}a${'$'}a;
            invoke-static {v0, v7, v6}, Ll/wr0;->w(Ll/fn0;Ljava/lang/Object;Ll/e62;)V
            sget-object v6, Ll/zm0${'$'}a;->f:Ll/zm0${'$'}a${'$'}b;
            invoke-static {v0, v8, v6}, Ll/wr0;->w(Ll/fn0;Ljava/lang/Object;Ll/e62;)V
            sget-object v6, Ll/zm0${'$'}a;->g:Ll/zm0${'$'}a${'$'}e;
            invoke-static {v0, v9, v6, v0}, Ll/t8;->f(Ll/gn0;Ll/ik6;Ll/zm0${'$'}a${'$'}e;Ll/gn0;)Ll/i25;
            move-result-object v7
            const/4 v5, 0x0
            const v9, 0x7ab4aae9
            const v10, -0x455f09d5
            move-object v6, v12
            move-object v8, v0
            invoke-static/range {v5 .. v10}, Ll/u8;->b(ILl/zk0;Ll/i25;Ll/gn0;II)V
            invoke-static {v3}, $COMPACT_RULES_HELPER->slotLabel(I)Ljava/lang/String;
            move-result-object v6
            sget-object v7, Ll/jg3${'$'}a;->D:Ll/jg3${'$'}a;
            sget-object v4, Ll/th0;->a:Ll/ja5;
            invoke-virtual {v0, v4}, Ll/gn0;->x(Ll/dc4;)Ljava/lang/Object;
            move-result-object v4
            check-cast v4, Ll/sh0;
            invoke-virtual {v4}, Ll/sh0;->f()J
            move-result-wide v8
            const-wide/16 v10, 0x0
            const/4 v12, 0x0
            const/4 v13, 0x0
            const/4 v14, 0x0
            const-wide/16 v15, 0x0
            const/16 v17, 0x0
            const/16 v18, 0x0
            const-wide/16 v19, 0x0
            const/16 v21, 0x0
            const/16 v22, 0x0
            const/16 v23, 0x1
            const/16 v24, 0x0
            sget-object v2, Ll/jd6;->a:Ll/ja5;
            invoke-virtual {v0, v2}, Ll/gn0;->x(Ll/dc4;)Ljava/lang/Object;
            move-result-object v2
            check-cast v2, Ll/id6;
            iget-object v2, v2, Ll/id6;->j:Ll/jz5;
            move-object/from16 v25, v2
            move-object/from16 v26, v0
            const/16 v27, 0x30
            const/16 v28, 0x0
            const/16 v29, 0x7ff8
            invoke-static/range {v6 .. v29}, Ll/qs5;->b(Ljava/lang/String;Ll/jg3;JJLl/n22;Ll/p22;Ll/v12;JLl/zo5;Ll/zn5;JIZILl/q52;Ll/jz5;Ll/fn0;III)V
            invoke-static {v3}, $COMPACT_RULES_HELPER->slotState(I)Ljava/lang/Object;
            move-result-object v1
            check-cast v1, Ll/y33;
            invoke-static {v1, v0}, Ll/j0;->l(Ll/y33;Ll/fn0;)Ll/dj3;
            move-result-object v1
            invoke-interface {v1}, Ll/h95;->getValue()Ljava/lang/Object;
            move-result-object v1
            check-cast v1, Ljava/lang/Boolean;
            invoke-virtual {v1}, Ljava/lang/Boolean;->booleanValue()Z
            move-result v1
            invoke-static {v3}, $COMPACT_RULES_HELPER->newSwitchToggle(I)Ljava/lang/Object;
            move-result-object v7
            check-cast v7, Ll/q52;
            sget-object v8, Ll/jg3${'$'}a;->D:Ll/jg3${'$'}a;
            const/4 v9, 0x0
            const/4 v10, 0x0
            invoke-static {v0}, Ll/gg;->d(Ll/fn0;)Ll/q41;
            move-result-object v11
            const/16 v13, 0x30
            const/16 v14, 0x18
            move-object v12, v0
            move v6, v1
            invoke-static/range {v6 .. v14}, Ll/uf5;->a(ZLl/q52;Ll/jg3;ZLl/ni3;Ll/tf5;Ll/fn0;II)V
            const/4 v1, 0x0
            const/4 v4, 0x1
            const/4 v5, 0x0
            invoke-static {v0, v1, v1, v4, v1}, Ll/ry;->c(Ll/gn0;ZZZZ)V
            invoke-virtual {v0, v1}, Ll/gn0;->R(Z)V
            :empty
            return-void
        """.trimIndent(),
    )

}

/**
 * Shared inline Row scaffold used at the content of the compact strip. It
 * mirrors the Compose compiler output for Row(Modifier, Arrangement, Alignment)
 * { children }, including the group start/end pairs the runtime expects.
 */
private fun rowScaffoldBody(
    groupKey: String,
    arrangement: String,
    alignment: String,
    paddingHex: List<String>,
    rowKey1: String,
    rowKey2: String,
    baseModifierLine: String,
    composerParam: String,
    children: String,
): String {
    val (startPad, topPad, endPad, bottomPad) = paddingHex
    return """
        $baseModifierLine
        const/high16 v2, $startPad
        const/high16 v3, $topPad
        const/high16 v4, $endPad
        const/high16 v5, $bottomPad
        const/4 v6, 0x0
        invoke-static/range {v1 .. v6}, Ll/fb;->H(Ll/jg3;FFFFI)Ll/jg3;
        move-result-object v1
        move-object v0, $composerParam
        check-cast v0, Ll/gn0;
        const v2, 0x2952b718
        invoke-virtual {v0, v2}, Ll/gn0;->e(I)V
        sget-object v6, $arrangement
        sget-object v7, $alignment
        invoke-static {v6, v7, v0}, Ll/vo4;->a(Ll/yh${'$'}d;Ll/bt${'$'}b;Ll/fn0;)Ll/gb3;
        move-result-object v6
        const v7, -0x4ee9b9da
        invoke-virtual {v0, v7}, Ll/gn0;->e(I)V
        sget-object v7, Ll/jo0;->e:Ll/ja5;
        invoke-virtual {v0, v7}, Ll/gn0;->x(Ll/dc4;)Ljava/lang/Object;
        move-result-object v7
        check-cast v7, Ll/w51;
        sget-object v8, Ll/jo0;->k:Ll/ja5;
        invoke-virtual {v0, v8}, Ll/gn0;->x(Ll/dc4;)Ljava/lang/Object;
        move-result-object v8
        check-cast v8, Ll/sv2;
        sget-object v9, Ll/jo0;->o:Ll/ja5;
        invoke-virtual {v0, v9}, Ll/gn0;->x(Ll/dc4;)Ljava/lang/Object;
        move-result-object v9
        check-cast v9, Ll/ik6;
        sget-object v10, Ll/zm0;->d:Ll/zm0${'$'}a;
        invoke-virtual {v10}, Ljava/lang/Object;->getClass()Ljava/lang/Class;
        sget-object v10, Ll/zm0${'$'}a;->b:Ll/kw2${'$'}a;
        invoke-static {v1}, Ll/z8;->n(Ll/jg3;)Ll/zk0;
        move-result-object v12
        iget-object v1, v0, Ll/gn0;->a:Ll/qh;
        instance-of v1, v1, Ll/qh;
        if-nez v1, :ok
        invoke-static {}, Ll/z8;->m()V
        const/4 v1, 0x0
        throw v1
        :ok
        invoke-virtual {v0}, Ll/gn0;->r()V
        iget-boolean v1, v0, Ll/gn0;->L:Z
        if-eqz v1, :use_node
        invoke-virtual {v0, v10}, Ll/gn0;->l(Ll/o52;)V
        goto :after_node
        :use_node
        invoke-virtual {v0}, Ll/gn0;->z()V
        :after_node
        const/4 v1, 0x0
        iput-boolean v1, v0, Ll/gn0;->x:Z
        sget-object v10, Ll/zm0${'$'}a;->e:Ll/zm0${'$'}a${'$'}c;
        invoke-static {v0, v6, v10}, Ll/wr0;->w(Ll/fn0;Ljava/lang/Object;Ll/e62;)V
        sget-object v6, Ll/zm0${'$'}a;->d:Ll/zm0${'$'}a${'$'}a;
        invoke-static {v0, v7, v6}, Ll/wr0;->w(Ll/fn0;Ljava/lang/Object;Ll/e62;)V
        sget-object v6, Ll/zm0${'$'}a;->f:Ll/zm0${'$'}a${'$'}b;
        invoke-static {v0, v8, v6}, Ll/wr0;->w(Ll/fn0;Ljava/lang/Object;Ll/e62;)V
        sget-object v6, Ll/zm0${'$'}a;->g:Ll/zm0${'$'}a${'$'}e;
        invoke-static {v0, v9, v6, v0}, Ll/t8;->f(Ll/gn0;Ll/ik6;Ll/zm0${'$'}a${'$'}e;Ll/gn0;)Ll/i25;
        move-result-object v7
        const/4 v5, 0x0
        const v9, $rowKey1
        const v10, $rowKey2
        move-object v6, v12
        move-object v8, v0
        invoke-static/range {v5 .. v10}, Ll/u8;->b(ILl/zk0;Ll/i25;Ll/gn0;II)V
        $children
        const/4 v1, 0x0
        invoke-virtual {v0, v1}, Ll/gn0;->R(Z)V
        invoke-virtual {v0, v1}, Ll/gn0;->R(Z)V
        const/4 v2, 0x1
        const/4 v3, 0x0
        invoke-static {v0, v2, v3, v3}, Ll/ry;->b(Ll/gn0;ZZZ)V
        return-void
    """.trimIndent()
}
