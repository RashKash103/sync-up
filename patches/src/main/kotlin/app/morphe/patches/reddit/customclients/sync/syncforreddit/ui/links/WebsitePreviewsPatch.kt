package app.morphe.patches.reddit.customclients.sync.syncforreddit.ui.links

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.util.getReference
import app.morphe.patcher.util.smali.ExternalLabel
import app.morphe.patches.reddit.customclients.sync.syncforreddit.extension.sharedExtensionPatch
import app.morphe.patches.util.requireExtensionMethods
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import com.android.tools.smali.dexlib2.iface.reference.TypeReference

private const val EXTENSION_CLASS_DESCRIPTOR =
    "Lapp/morphe/extension/syncforreddit/ui/links/WebsitePreviews;"

private const val WIDTH_METHOD = "widthFor(I)I"

private const val HEIGHT_METHOD = "heightFor(I)I"

private const val MISSING_METHOD =
    "missing(Landroid/graphics/drawable/Drawable;Landroid/graphics/drawable/Drawable;Z)V"

private const val SHOWING_METHOD = "showing(Landroid/graphics/drawable/Drawable;II)V"

private const val SAYING_METHOD = "saying(Ljava/lang/String;Ljava/lang/Integer;II)V"

private const val CARD_IS_METHOD = "cardIsA(Ljava/lang/Object;Ljava/lang/Integer;)V"

private const val BETWEEN_METHOD = "between(Ljava/lang/Object;)Ljava/lang/String;"

private const val DRAW_METHOD =
    "drawInstead(Landroid/graphics/Canvas;Ljava/lang/CharSequence;IIFIIILandroid/graphics/Paint;)Z"

/** What Sync writes in front of each thing it lays out at the end of a body. */
private const val LINE_BREAK = "\n"

private const val A_CHARACTER_RUN = "Ljava/lang/CharSequence;"

/** The character a span is laid over, which is what each thing gathered is written out as. */
private const val COVERED_OVER = "\uFFFC"

private const val DRAWABLE = "Landroid/graphics/drawable/Drawable;"

/**
 * The one host Sync draws a preview of in a wider shape than the rest, which is the only thing
 * written down anywhere about a preview card.
 *
 * <p>Matched on because the class that draws the card has a name of the minifier's and nothing
 * else to go on — its own fields and methods are single letters, and the width it is built with
 * is an ordinary `int` parameter. The method holding this string answers nothing but whether
 * that host is the one being drawn.
 */
private const val THE_WIDER_SHAPE = "github.com"

/** How a preview card is built: the address, the width to draw it at, and which number it is. */
private const val BUILDS_A_PREVIEW = "(Ljava/lang/String;ILjava/lang/Integer;)V"

/** How a span is drawn, which is the framework's own shape and so cannot be renamed. */
private const val DRAWS_A_PREVIEW =
    "(Landroid/graphics/Canvas;Ljava/lang/CharSequence;IIFIIILandroid/graphics/Paint;)V"

/**
 * The span that draws a website preview card, found by the one host it treats differently.
 *
 * <p>It is a `ReplacementSpan`, which is what tells it from anything else that happens to
 * mention the host: the question is asked of the card itself, so the class answering it is the
 * card.
 */
internal val previewCardFingerprint = Fingerprint(
    parameters = emptyList(),
    returnType = "Z",
    strings = listOf(THE_WIDER_SHAPE),
    custom = { _, classDef ->
        classDef.superclass == "Landroid/text/style/ReplacementSpan;"
    },
)

/**
 * Where the parse writes out everything it has gathered to lay out at the end of a body.
 *
 * <p>Both its name and its class are the minifier's, so it is found by what it is: the one method
 * taking nothing that writes both a line break and the character a span is laid over, on the class
 * that reads the HTML. That class cannot be renamed past `startElement`, which is the parser
 * interface's own.
 */
private val laysOutPreviewsFingerprint = Fingerprint(
    parameters = emptyList(),
    strings = listOf(LINE_BREAK, COVERED_OVER),
    custom = { _, classDef ->
        classDef.methods.any { it.name == "startElement" }
    },
)

/** @return The method's parameters and return type written as one string, to compare shapes by. */
private fun Method.shape() = parameters.joinToString("", "(", ")") { it } + returnType

/** @return Whether this instruction calls that method on that class. */
private fun Instruction.asks(on: String, named: String): Boolean {
    val called = getReference<MethodReference>() ?: return false
    return called.definingClass == on && called.name == named
}

/**
 * Lets a reader choose how large a website preview is drawn, and in what shape.
 *
 * <p>Sync draws one card: a picture as wide as the text with the address written across the foot
 * of it. Issue #64 asked for the small row Sync already draws for a link straight to a picture — a
 * thumbnail at the left with the address beside it — to be offered for a preview as well, since a
 * comment carrying a few links is otherwise mostly pictures.
 *
 * <p><b>Four hooks, and between them they are the whole of the card's geometry.</b> Everything
 * about the shape is settled in two methods, so nothing else has to be understood:
 *
 * <ul>
 *   <li>the width the card is built with, which is a parameter;
 *   <li>the height, which the constructor works out from that width and keeps in a field;
 *   <li>the icons it draws where it has no picture, which the smaller shapes borrow;
 *   <li>the drawing, which is one method and is stood in for whole.
 * </ul>
 *
 * <p><b>The row shapes are drawn by the extension, not borrowed from Sync.</b> Sync's own picture
 * row is a span of its own whose size is settled in two places — one of them the Glide request
 * another class makes for it — so bending it to a second size would bend Sync's own picture rows
 * with it. Standing in for this card's drawing touches nothing else, because the card is only
 * ever built for a website preview.
 *
 * <p><b>Every field the drawing needs is read off the card's own bytecode and handed over.</b>
 * They are private and named by the minifier, so reading them from the extension would mean
 * reflection over names that change with every build; the patch finds each by what the card does
 * with it and injects an `iget`, which costs nothing and fails here rather than on a device.
 *
 * <p>Has no name, and so is not offered on its own.
 */
internal val websitePreviewsPatch = bytecodePatch(
    description = "Lets a reader choose how large a website preview is drawn.",
) {
    dependsOn(sharedExtensionPatch)

    execute {
        requireExtensionMethods(
            "$EXTENSION_CLASS_DESCRIPTOR->$WIDTH_METHOD",
            "$EXTENSION_CLASS_DESCRIPTOR->$HEIGHT_METHOD",
            "$EXTENSION_CLASS_DESCRIPTOR->$MISSING_METHOD",
            "$EXTENSION_CLASS_DESCRIPTOR->$SHOWING_METHOD",
            "$EXTENSION_CLASS_DESCRIPTOR->$SAYING_METHOD",
            "$EXTENSION_CLASS_DESCRIPTOR->$DRAW_METHOD",
            "$EXTENSION_CLASS_DESCRIPTOR->$CARD_IS_METHOD",
            "$EXTENSION_CLASS_DESCRIPTOR->$BETWEEN_METHOD",
        )

        val card = previewCardFingerprint.originalClassDef
        val theCard = card.type

        fun theOne(what: String, found: List<Method>): Method = found.singleOrNull()
            ?: throw PatchException("The website preview card has no single $what")

        val builds = theOne(
            "constructor taking a width",
            card.methods.filter { it.name == "<init>" && it.shape() == BUILDS_A_PREVIEW },
        )
        val building = builds.implementation
            ?: throw PatchException("The website preview card is built by nothing")
        val built = building.instructions.toList()

        if (built.firstOrNull()?.opcode != Opcode.INVOKE_DIRECT) {
            throw PatchException("The website preview card does not begin by being a span")
        }
        val afterTheSuperCall = 1

        // The card it is building, and then its three parameters in order.
        val itself = building.registerCount - builds.parameters.size - 1

        /** @return The field the constructor keeps that register in. */
        fun keptIn(register: Int, how: Opcode, what: String): FieldReference =
            built.firstOrNull { instruction ->
                instruction.opcode == how &&
                    (instruction as? TwoRegisterInstruction)?.registerA == register
            }?.getReference<FieldReference>()
                ?: throw PatchException("The website preview card keeps no $what")

        val address = keptIn(itself + 1, Opcode.IPUT_OBJECT, "address")
        val width = keptIn(itself + 2, Opcode.IPUT, "width")

        // The one field of its type, and the only thing on the card that could be the number the
        // preview is written down as.
        val number = card.fields.filter { it.type == "Ljava/lang/Integer;" }.singleOrNull()
            ?: throw PatchException("The website preview card has no single number")

        // **The height, which is the width in the shape the card is drawn in.** It is worked out
        // in floating point and kept the instant it becomes an integer again, so the `iput` after
        // the one `float-to-int` is it — which needs nothing known about the ratio, and holds for
        // the wider shape a GitHub address is drawn in just the same.
        val worksItOut = built.indexOfFirst { it.opcode == Opcode.FLOAT_TO_INT }
        if (worksItOut < 0) {
            throw PatchException("The website preview card works out no height")
        }
        val keepsHeight = (worksItOut until built.size)
            .firstOrNull { built[it].opcode == Opcode.IPUT }
            ?: throw PatchException("The website preview card keeps no height")
        val height = built[keepsHeight].getReference<FieldReference>()
            ?: throw PatchException("The website preview card keeps its height in nothing")
        val heldIn = built[keepsHeight] as TwoRegisterInstruction

        // **The colour the words are written in**, which the card is told when it is given the
        // view it will be drawn in: whatever that view draws its own text in.
        val dressed = card.methods.firstNotNullOfOrNull { method ->
            val body = method.implementation?.instructions?.toList()
                ?: return@firstNotNullOfOrNull null
            val asked = body.indexOfFirst {
                it.asks("Landroid/widget/TextView;", "getCurrentTextColor")
            }
            if (asked < 0) {
                return@firstNotNullOfOrNull null
            }
            (asked + 1 until body.size).firstNotNullOfOrNull { at ->
                body[at].takeIf { it.opcode == Opcode.IPUT }?.getReference<FieldReference>()
            }
        } ?: throw PatchException("The website preview card is told no text colour")

        // **The picture**, which is the only thing a `Drawable` is kept in: the card is handed
        // one to keep and two icons it builds itself, and only the one it is handed arrives as a
        // parameter.
        val picture = card.methods.mapNotNull { method ->
            if (method.parameters.map { it.toString() } != listOf(DRAWABLE) ||
                method.returnType != "V"
            ) {
                return@mapNotNull null
            }
            val implementation = method.implementation ?: return@mapNotNull null
            val given = implementation.registerCount - method.parameters.size
            implementation.instructions.firstOrNull { instruction ->
                instruction.opcode == Opcode.IPUT_OBJECT &&
                    (instruction as TwoRegisterInstruction).registerA == given
            }?.getReference<FieldReference>()?.takeIf { it.type == DRAWABLE }
        }.distinct().singleOrNull()
            ?: throw PatchException("The website preview card keeps no single picture")

        val draws = theOne(
            "drawing",
            card.methods.filter { it.name == "draw" && it.shape() == DRAWS_A_PREVIEW },
        )
        val drawing = draws.implementation
            ?: throw PatchException("The website preview card draws nothing")
        val drawn = drawing.instructions.toList()

        // **The colour of the card itself**, which is the first thing its own brush is set to.
        val colours = drawn.indexOfFirst { it.asks("Landroid/graphics/Paint;", "setColor") }
        if (colours < 0) {
            throw PatchException("The website preview card sets no colour")
        }
        val panel = (colours - 1 downTo 0).firstNotNullOfOrNull { at ->
            drawn[at].takeIf { it.opcode == Opcode.IGET }?.getReference<FieldReference>()
        } ?: throw PatchException("The website preview card is drawn in no colour of its own")

        val spare = drawing.registerCount - draws.parameters.size - 1
        if (spare < 4) {
            throw PatchException("The website preview card draws with only $spare registers free")
        }

        // **The two icons the card draws where it has no picture**, and the flag saying which:
        // a link while there is still something to wait for, and a picture with a line through it
        // once the fetch has failed. They are the only `Drawable`s the drawing reads besides the
        // picture itself, and the card chooses between them on its one `iget-boolean` — the
        // branch falls through to the first of the two, so that is the one shown while the flag
        // is false. Handing all three over lets the smaller shapes draw exactly what the card
        // draws rather than a bare panel, which reads as something having gone wrong.
        val flagged = drawn.filter { it.opcode == Opcode.IGET_BOOLEAN }
            .mapNotNull { it.getReference<FieldReference>() }
            .distinct()
            .singleOrNull()
            ?: throw PatchException("The website preview card draws on no single flag")
        val standIns = drawn.mapNotNull { it.takeIf { one -> one.opcode == Opcode.IGET_OBJECT } }
            .mapNotNull { it.getReference<FieldReference>() }
            .filter { it.type == DRAWABLE && it != picture }
            .distinct()
        if (standIns.size != 2) {
            throw PatchException(
                "The website preview card draws ${standIns.size} things in place of a picture",
            )
        }
        val (nothingYet, wentWrong) = standIns

        val mutable = mutableClassDefBy(theCard).methods

        // **The drawing, stood in for.** The three calls in front of it hand over everything the
        // card keeps to itself, in the registers the method has spare; the drawing itself is
        // handed the arguments it was given, which are contiguous and so can be passed as a run.
        // Written at index 0, where nothing can branch over it.
        mutable.single { it.name == draws.name && it.parameters == draws.parameters }
            .apply {
                addInstructionsWithLabels(
                    0,
                    """
                        iget-object         v0, p0, $theCard->${address.name}:${address.type}
                        iget-object         v1, p0, $theCard->${number.name}:${number.type}
                        iget                v2, p0, $theCard->${dressed.name}:${dressed.type}
                        iget                v3, p0, $theCard->${panel.name}:${panel.type}
                        invoke-static       { v0, v1, v2, v3 }, $EXTENSION_CLASS_DESCRIPTOR->$SAYING_METHOD
                        iget-object         v0, p0, $theCard->${nothingYet.name}:${nothingYet.type}
                        iget-object         v1, p0, $theCard->${wentWrong.name}:${wentWrong.type}
                        iget-boolean        v2, p0, $theCard->${flagged.name}:${flagged.type}
                        invoke-static       { v0, v1, v2 }, $EXTENSION_CLASS_DESCRIPTOR->$MISSING_METHOD
                        iget-object         v0, p0, $theCard->${picture.name}:${picture.type}
                        iget                v1, p0, $theCard->${width.name}:${width.type}
                        iget                v2, p0, $theCard->${height.name}:${height.type}
                        invoke-static       { v0, v1, v2 }, $EXTENSION_CLASS_DESCRIPTOR->$SHOWING_METHOD
                        invoke-static/range { p1 .. p9 }, $EXTENSION_CLASS_DESCRIPTOR->$DRAW_METHOD
                        move-result         v0
                        if-eqz              v0, :sync_up_lets_sync_draw
                        return-void
                    """,
                    ExternalLabel("sync_up_lets_sync_draw", getInstruction<Instruction>(0)),
                )
            }

        // **Nothing is done to `getSize`, and that is deliberate.** It asks for `-(height + gap)`
        // of ascent and no descent at all, so the static it reads is the room *above* the
        // picture rather than beneath it — and every shape wants that room just the same. An
        // earlier go answered it to nothing for a picture drawn on its own, on the reading that
        // it was a gap underneath; what that did on a device was put the row of pictures hard
        // against the last line of the words.
        mutable.single { it.name == builds.name && it.parameters == builds.parameters }
            .apply {
                // **The height, after the card has worked it out.** Read back from the field
                // rather than taken from the register that was just written, so what is handed
                // over is plainly the height and nothing has to be assumed about what the
                // constructor is holding where. The registers are the `iput`'s own, which it has
                // finished with.
                addInstructions(
                    keepsHeight + 1,
                    """
                        iget                v${heldIn.registerA}, v${heldIn.registerB}, $theCard->${height.name}:${height.type}
                        invoke-static       { v${heldIn.registerA} }, $EXTENSION_CLASS_DESCRIPTOR->$HEIGHT_METHOD
                        move-result         v${heldIn.registerA}
                        iput                v${heldIn.registerA}, v${heldIn.registerB}, $theCard->${height.name}:${height.type}
                    """,
                )

                // **The width**, written last so that the index worked out above is still the
                // one it was read at. It is a parameter the constructor goes on to read several
                // times — the field it keeps, the height it works out, and the rounded corners it
                // builds — all of them afterwards, so rewriting it once covers every use.
                //
                // **After the superclass constructor, not at index 0.** A card is not an object
                // yet until that has run, so handing it over as one is a class that will not
                // verify — which takes the app down the first time a body holding a link is
                // drawn, with nothing said at patch time. Nothing branches over index 1 any more
                // than over index 0, since the instruction in front of it is the super call.
                //
                // **The number goes with it**, because it is the card's own place in the list the
                // layout walks — Sync builds it as `gathered.size() + 1` — and so the one thing
                // that says whether a picture drawn on its own follows another. It is a parameter
                // here and a field named by the minifier afterwards, so this is where to read it.
                addInstructions(
                    afterTheSuperCall,
                    """
                        invoke-static       { p0, p3 }, $EXTENSION_CLASS_DESCRIPTOR->$CARD_IS_METHOD
                        invoke-static       { p2 }, $EXTENSION_CLASS_DESCRIPTOR->$WIDTH_METHOD
                        move-result         p2
                    """,
                )
            }

        // **The line break in front of each preview, which pictures in a row must not each
        // have.** The parse gathers everything it is to lay out — preview cards, Sync's own
        // picture rows, and its icons — and finishes by writing each one out with a line break in
        // front of it. Pictures drawn on their own are meant to read as one row, so they would be
        // a column down the left margin instead; the break is answered for a picture that follows
        // another and left alone for the first of a row, which is what puts the row on a line of
        // its own at the end of the body where everything laid out goes. It is answered per thing
        // laid out rather than wholesale, because Sync's own spans in that same list all want
        // theirs.
        val laysOut = laysOutPreviewsFingerprint.originalMethod
        val written = laysOut.implementation!!.instructions.toList()
        val breaksTheLine = (0 until written.size - 1).firstOrNull { at ->
            written[at].opcode == Opcode.CONST_STRING &&
                written[at].getReference<StringReference>()?.string == LINE_BREAK &&
                written[at + 1].getReference<MethodReference>()
                    ?.parameterTypes?.map { type -> type.toString() } == listOf(A_CHARACTER_RUN)
        } ?: throw PatchException("Nothing writes a line break in front of a preview")

        // The thing being laid out, which the loop has just taken out of the list and cast, and
        // the register the line break was about to be passed in.
        val eachOne = written.take(breaksTheLine)
            .lastOrNull { it.opcode == Opcode.CHECK_CAST }
            ?.let { (it as OneRegisterInstruction).registerA }
            ?: throw PatchException("Nothing in the layout is one of the things gathered")
        val held = (written[breaksTheLine] as OneRegisterInstruction).registerA

        // What it holds to lay out, which is a span in the same package the card is in.
        val inside = theCard.substringBeforeLast('/') + "/"
        val span = written.firstOrNull { instruction ->
            instruction.opcode == Opcode.IGET_OBJECT &&
                instruction.getReference<FieldReference>()?.type?.startsWith(inside) == true
        }?.getReference<FieldReference>()
            ?: throw PatchException("Nothing gathered holds anything to lay out")

        laysOutPreviewsFingerprint.method.addInstructions(
            breaksTheLine + 1,
            """
                iget-object         v$held, v$eachOne, ${span.definingClass}->${span.name}:${span.type}
                invoke-static       { v$held }, $EXTENSION_CLASS_DESCRIPTOR->$BETWEEN_METHOD
                move-result-object  v$held
            """,
        )
    }
}
