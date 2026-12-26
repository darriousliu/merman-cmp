package io.merman.drawlist

/**
 * Pure-Kotlin decoder for Merman's deterministic DrawListBin v1 (`MDLB`) binary format.
 *
 * Produces the exact same [MermanDrawList] model as [MermanDrawList.decode] (JSON schema v1)
 * while bypassing UTF-8 JSON serialization and parsing.
 */
internal fun decodeDrawListBinary(bytes: ByteArray): MermanDrawList =
    DrawListBinaryReader(bytes).decode()

private const val MDLB_MAGIC: Long = 0x424c444dL // "MDLB" little-endian
private const val MDLB_VERSION_AND_HEADER: Long = 0x00200001L // binary v1, 32-byte header
private const val MDLB_NONE: Long = 0xffffffffL

private const val SEC_ROOT = 0
private const val SEC_STRINGS = 1
private const val SEC_COLORS = 2
private const val SEC_PAINTS = 3
private const val SEC_STYLES = 4
private const val SEC_EFFECTS = 5
private const val SEC_CLIPS = 6
private const val SEC_MARKERS = 7
private const val SEC_GROUPS = 8
private const val SEC_ITEMS = 9
private const val SEC_COMMANDS = 10
private const val SEC_GEOMETRY = 11
private const val SEC_RUNS = 12
private const val SEC_EDGES = 13
private const val SEC_COUNT = 14

private val SECTION_STRIDES = intArrayOf(1, 0, 32, 40, 0, 0, 0, 0, 32, 0, 8, 8, 28, 0)
private val COMMAND_ARITY = intArrayOf(2, 2, 4, 6, 5, 0)

private class DrawListBinaryReader(
    private val bytes: ByteArray,
) {
    private val sectionStart = IntArray(SEC_COUNT)
    private val sectionBase = IntArray(SEC_COUNT)
    private val sectionCount = IntArray(SEC_COUNT)
    private val sectionLength = IntArray(SEC_COUNT)
    private lateinit var decodedStrings: Array<String?>

    fun decode(): MermanDrawList {
        parseDirectory()
        decodedStrings = arrayOfNulls(sectionCount[SEC_STRINGS])
        validateAll()
        return materialize()
    }

    private fun checkValid(condition: Boolean, message: String = "Invalid DrawListBin v1") {
        if (!condition) throw MermanDrawListException(message)
    }

    private fun u32(offset: Int): Long {
        checkValid(offset >= 0 && offset + 4 <= bytes.size, "DrawListBin read out of bounds")
        return (bytes[offset].toLong() and 0xffL) or
            ((bytes[offset + 1].toLong() and 0xffL) shl 8) or
            ((bytes[offset + 2].toLong() and 0xffL) shl 16) or
            ((bytes[offset + 3].toLong() and 0xffL) shl 24)
    }

    private fun f64(offset: Int): Double {
        checkValid(offset >= 0 && offset + 8 <= bytes.size, "DrawListBin read out of bounds")
        val bits = (bytes[offset].toLong() and 0xffL) or
            ((bytes[offset + 1].toLong() and 0xffL) shl 8) or
            ((bytes[offset + 2].toLong() and 0xffL) shl 16) or
            ((bytes[offset + 3].toLong() and 0xffL) shl 24) or
            ((bytes[offset + 4].toLong() and 0xffL) shl 32) or
            ((bytes[offset + 5].toLong() and 0xffL) shl 40) or
            ((bytes[offset + 6].toLong() and 0xffL) shl 48) or
            ((bytes[offset + 7].toLong() and 0xffL) shl 56)
        return Double.fromBits(bits)
    }

    private fun isPositive(value: Double): Boolean = value.isFinite() && value >= 1e-6

    private fun checkZero(start: Int, end: Int) {
        for (i in start until end) {
            checkValid(bytes[i] == 0.toByte(), "DrawListBin expected zero padding")
        }
    }

    private fun parseDirectory() {
        val prefix = 32 + 16 * SEC_COUNT
        checkValid(bytes.size >= prefix, "DrawListBin payload too short for header and directory")
        checkValid(u32(0) == MDLB_MAGIC, "Invalid DrawListBin magic (expected MDLB)")
        checkValid(u32(4) == MDLB_VERSION_AND_HEADER, "Unsupported DrawListBin version or header size")
        checkValid(u32(8) == MermanDrawList.SCHEMA_VERSION.toLong(), "Unsupported DrawListBin schemaVersion")
        checkValid(u32(12) == 0L, "Unsupported DrawListBin flags")
        checkValid(u32(16) == bytes.size.toLong(), "DrawListBin total byte length mismatch")
        checkValid(u32(20) == SEC_COUNT.toLong(), "Invalid DrawListBin section count")
        checkValid(u32(24) == 32L && u32(28) == 0L, "Invalid DrawListBin directory header")

        var next = prefix.toLong()
        for (s in 0 until SEC_COUNT) {
            val entry = 32 + 16 * s
            val kind = u32(entry)
            val start = u32(entry + 4)
            val length = u32(entry + 8)
            val count = u32(entry + 12)
            checkValid(kind == (s + 1).toLong() && start == next, "Invalid DrawListBin directory entry $s")
            val end = start + length
            val alignedEnd = ((end + 7L) / 8L) * 8L
            checkValid(alignedEnd <= bytes.size.toLong(), "DrawListBin section $s exceeds buffer")
            checkZero(end.toInt(), alignedEnd.toInt())
            next = alignedEnd

            checkValid(count <= Int.MAX_VALUE.toLong(), "DrawListBin section $s count overflow")
            sectionStart[s] = start.toInt()
            sectionLength[s] = length.toInt()
            sectionCount[s] = count.toInt()

            val stride = SECTION_STRIDES[s]
            if (stride != 0) {
                if (s == SEC_ROOT) {
                    checkValid(count == 1L && length >= 68L, "Invalid DrawListBin ROOT section")
                } else {
                    checkValid(length == count * stride.toLong(), "Invalid DrawListBin fixed section $s length")
                }
                sectionBase[s] = start.toInt()
            } else {
                val base = start + 4L * (count + 1L)
                checkValid(base <= end && u32(start.toInt()) == 0L, "Invalid DrawListBin offset table $s")
                sectionBase[s] = base.toInt()
                var previous = base
                for (i in 1..count.toInt()) {
                    val current = base + u32(start.toInt() + i * 4)
                    checkValid(previous <= current && current <= end, "Non-monotonic DrawListBin offsets in $s")
                    if (s == SEC_STRINGS) {
                        validateUtf8(previous.toInt(), current.toInt())
                    }
                    previous = current
                }
                checkValid(previous == end, "DrawListBin offset table $s does not terminate at section end")
            }
        }
        checkValid(next == bytes.size.toLong(), "Trailing bytes after DrawListBin sections")
    }

    private fun validateUtf8(start: Int, end: Int) {
        var i = start
        while (i < end) {
            val lead = bytes[i++].toInt() and 0xff
            if (lead < 128) continue
            checkValid(lead in 0xc2..0xf4, "Invalid UTF-8 lead byte in DrawListBin string pool")
            val trailing = if (lead < 0xe0) 1 else if (lead < 0xf0) 2 else 3
            checkValid(i + trailing <= end, "Truncated UTF-8 sequence in DrawListBin string pool")
            val second = bytes[i].toInt() and 0xff
            if (lead == 0xe0) checkValid(second >= 0xa0)
            if (lead == 0xed) checkValid(second < 0xa0)
            if (lead == 0xf0) checkValid(second >= 0x90)
            if (lead == 0xf4) checkValid(second < 0x90)
            repeat(trailing) {
                checkValid((bytes[i++].toInt() and 0xc0) == 0x80, "Invalid UTF-8 continuation byte")
            }
        }
    }

    private fun at(section: Int, index: Int): Int {
        val stride = SECTION_STRIDES[section]
        return if (stride != 0) {
            sectionBase[section] + stride * index
        } else {
            val rel = u32(sectionStart[section] + 4 * index)
            (sectionBase[section].toLong() + rel).toInt()
        }
    }

    private fun checkRef(section: Int, id: Long, optional: Boolean = false) {
        checkValid(
            id < sectionCount[section].toLong() || (optional && id == MDLB_NONE),
            "DrawListBin reference out of bounds in section $section",
        )
    }

    private fun checkNumbers(offset: Int, count: Int) {
        for (i in 0 until count) {
            checkValid(f64(offset + i * 8).isFinite(), "Non-finite float in DrawListBin")
        }
    }

    private fun checkBox(offset: Int, viewBox: Boolean = false) {
        val x = f64(offset)
        val y = f64(offset + 8)
        val width = f64(offset + 16)
        val height = f64(offset + 24)
        checkValid(
            if (viewBox) isPositive(width) && isPositive(height) else width.isFinite() && height.isFinite() && width >= 0.0 && height >= 0.0,
            "Invalid box dimensions in DrawListBin",
        )
        checkValid((x + width).isFinite() && (y + height).isFinite(), "Non-finite box bounds in DrawListBin")
    }

    private fun checkUnit(offset: Int) {
        val v = f64(offset)
        checkValid(v.isFinite() && v in 0.0..1.0, "Unit value out of range in DrawListBin")
    }

    private fun checkMarkerRef(id: Long, markerSlots: Long) {
        checkValid(id == MDLB_NONE || id < markerSlots, "DrawListBin marker slot out of bounds")
    }

    private fun validateAll() {
        val root = sectionBase[SEC_ROOT]
        val familyId = u32(root)
        checkRef(SEC_STRINGS, familyId)
        checkValid(at(SEC_STRINGS, familyId.toInt() + 1) > at(SEC_STRINGS, familyId.toInt()), "DrawList.family must not be empty")
        checkRef(SEC_STRINGS, u32(root + 4), optional = true)
        checkRef(SEC_STRINGS, u32(root + 8), optional = true)
        checkRef(SEC_COLORS, u32(root + 12), optional = true)
        checkBox(root + 16, viewBox = true)
        checkValid(isPositive(f64(root + 48)) && isPositive(f64(root + 56)), "Viewport dimensions must be positive")
        val markerSlots = u32(root + 64)
        checkValid(68L + 4L * markerSlots == sectionLength[SEC_ROOT].toLong(), "Invalid ROOT marker slot table")
        var definitions = 0L
        for (i in 0 until markerSlots.toInt()) {
            val defId = u32(root + 68 + i * 4)
            checkValid(defId <= definitions, "Non-canonical marker definition index")
            if (defId == definitions) definitions++
        }
        checkValid(definitions == sectionCount[SEC_MARKERS].toLong(), "Marker definition count mismatch")

        validateResources()
        validateCommands()
        validateEdges(markerSlots)
        var cmdCursor = validateMarkers()

        var itemCursor = 0
        var runCursor = 0
        var edgeCursor = 1
        val edgeCount = sectionCount[SEC_EDGES]

        for (i in 0 until sectionCount[SEC_GROUPS]) {
            val g = at(SEC_GROUPS, i)
            val flags = u32(g)
            checkValid(flags < 16L, "Invalid group flags")
            checkRef(SEC_STRINGS, u32(g + 4), optional = true)
            checkRef(SEC_EFFECTS, u32(g + 8), optional = true)
            val hasInteraction = (flags and 8L) != 0L
            for (p in listOf(g + 12, g + 16, g + 20)) {
                if (hasInteraction) checkRef(SEC_STRINGS, u32(p), optional = true)
                else checkValid(u32(p) == MDLB_NONE, "Unexpected interaction field without interaction flag")
            }
            val firstItem = u32(g + 24)
            val itemCount = u32(g + 28)
            checkValid(firstItem == itemCursor.toLong() && firstItem + itemCount <= sectionCount[SEC_ITEMS].toLong())
            val stop = (firstItem + itemCount).toInt()
            val role = (flags and 7L).toInt()

            while (itemCursor < stop) {
                val p = at(SEC_ITEMS, itemCursor)
                val end = at(SEC_ITEMS, itemCursor + 1)
                checkValid(p + 8 <= end)
                val kind = u32(p).toInt()
                val resId = u32(p + 4)
                checkValid(kind in 0..7)
                checkRef(if (kind < 6) SEC_PAINTS else SEC_STYLES, resId)

                if (role == DrawRole.Edge.ordinal && edgeCount > 1) {
                    checkValid(edgeCursor < edgeCount)
                    if (at(SEC_EDGES, edgeCursor) != at(SEC_EDGES, edgeCursor + 1)) {
                        checkValid((kind == 4 || kind == 5) && u32(at(SEC_PAINTS, resId.toInt()) + 4) != MDLB_NONE)
                    }
                    edgeCursor++
                }

                when (kind) {
                    0 -> {
                        checkValid(end - p - 8 == 40)
                        checkBox(p + 8)
                        val radius = f64(p + 40)
                        checkValid(radius.isFinite() && radius >= 0.0)
                    }
                    1 -> {
                        checkValid(end - p - 8 == 24)
                        checkNumbers(p + 8, 3)
                        checkValid(isPositive(f64(p + 24)))
                    }
                    2 -> {
                        checkValid(end - p - 8 == 32)
                        checkNumbers(p + 8, 4)
                        checkValid(isPositive(f64(p + 24)) && isPositive(f64(p + 32)))
                    }
                    3 -> {
                        val payload = end - p - 8
                        checkValid(payload >= 48 && payload % 16 == 0)
                        checkNumbers(p + 8, payload / 8)
                    }
                    4, 5 -> {
                        checkValid(p + 24 <= end && (end - p) % 4 == 0 && u32(p + 8) == cmdCursor.toLong())
                        cmdCursor = checkPathEnd(cmdCursor, u32(p + 12).toInt())
                        checkMarkerRef(u32(p + 16), markerSlots)
                        checkMarkerRef(u32(p + 20), markerSlots)
                        if (kind == 5) checkValid(p + 28 <= end)
                        var j = p + 24
                        while (j < end) {
                            val clipId = u32(j)
                            checkRef(SEC_CLIPS, clipId)
                            val clipKind = u32(at(SEC_CLIPS, clipId.toInt()))
                            checkValid((clipKind == 2L) == (kind == 5 && j == p + 24))
                            j += 4
                        }
                    }
                    6, 7 -> {
                        checkValid(p + 20 <= end && u32(p + 8) == runCursor.toLong())
                        val count = u32(p + 12)
                        val textFlags = u32(p + 16)
                        checkValid(textFlags < 64L && (textFlags and 3L) < 3L && (textFlags and 12L) < 12L)
                        if (kind == 6) {
                            checkValid(count == 1L && (textFlags and 16L) == 0L)
                        } else {
                            checkValid(count > 0L)
                        }
                        val boundsOff = p + 20 + if ((textFlags and 16L) != 0L) 8 else 0
                        val expectedEnd = boundsOff + if ((textFlags and 32L) != 0L) 32 else 0
                        checkValid(expectedEnd == end)
                        if ((textFlags and 16L) != 0L) checkValid(isPositive(f64(p + 20)))
                        if ((textFlags and 32L) != 0L) checkBox(boundsOff)
                        checkValid(runCursor.toLong() + count <= sectionCount[SEC_RUNS].toLong())
                        runCursor += count.toInt()
                    }
                }
                itemCursor++
            }
        }
        checkValid(cmdCursor == sectionCount[SEC_COMMANDS])
        checkValid(runCursor == sectionCount[SEC_RUNS])
        checkValid(itemCursor == sectionCount[SEC_ITEMS])
        checkValid(edgeCursor == edgeCount)

        for (i in 0 until runCursor) {
            val r = at(SEC_RUNS, i)
            checkRef(SEC_STRINGS, u32(r))
            checkNumbers(r + 4, 3)
        }
    }

    private fun validateResources() {
        for (i in 0 until sectionCount[SEC_COLORS]) {
            val p = at(SEC_COLORS, i)
            for (c in 0 until 3) {
                val v = f64(p + c * 8)
                checkValid(v.isFinite() && v in 0.0..255.0)
            }
            checkUnit(p + 24)
        }
        for (i in 0 until sectionCount[SEC_PAINTS]) {
            val p = at(SEC_PAINTS, i)
            checkRef(SEC_COLORS, u32(p), optional = true)
            val stroke = u32(p + 4)
            if (stroke == MDLB_NONE) {
                checkZero(p + 8, p + 40)
                continue
            }
            checkRef(SEC_COLORS, stroke)
            val flags = u32(p + 8)
            checkValid(flags < 32L && (flags and 3L) < 3L && (flags and 12L) < 12L && u32(p + 12) == 0L)
            checkNumbers(p + 16, 3)
            checkValid(f64(p + 16) >= 0.0 && f64(p + 24) >= 0.0 && f64(p + 32) >= 0.0)
            if ((flags and 16L) == 0L) checkZero(p + 24, p + 40)
        }
        for (i in 0 until sectionCount[SEC_STYLES]) {
            val p = at(SEC_STYLES, i)
            val end = at(SEC_STYLES, i + 1)
            checkValid(p + 24 <= end)
            val familyCount = u32(p + 12)
            checkValid(p.toLong() + 24L + 8L * familyCount == end.toLong())
            checkRef(SEC_COLORS, u32(p))
            val weight = u32(p + 4)
            checkValid(weight == MDLB_NONE || weight in 1L..1000L)
            checkValid(u32(p + 8) < 3L && isPositive(f64(p + 16)))
            var j = p + 24
            while (j < end) {
                val kind = u32(j)
                if (kind == 0L) checkRef(SEC_STRINGS, u32(j + 4))
                else checkValid(kind == 1L && u32(j + 4) < DrawGenericFontFamily.entries.size.toLong())
                j += 8
            }
        }
        for (i in 0 until sectionCount[SEC_EFFECTS]) {
            val p = at(SEC_EFFECTS, i)
            val end = at(SEC_EFFECTS, i + 1)
            val flags = u32(p)
            val opacity = p + 4 + if ((flags and 1L) != 0L) 48 else 0
            val clip = opacity + if ((flags and 2L) != 0L) 8 else 0
            val clipEnd = clip + if ((flags and 4L) != 0L) 32 else 0
            checkValid(flags < 8L && clipEnd == end)
            if ((flags and 1L) != 0L) checkNumbers(p + 4, 6)
            if ((flags and 2L) != 0L) checkUnit(opacity)
            if ((flags and 4L) != 0L) checkBox(clip)
        }
        for (i in 0 until sectionCount[SEC_CLIPS]) {
            val p = at(SEC_CLIPS, i)
            val end = at(SEC_CLIPS, i + 1)
            val kind = u32(p)
            if (kind < 2L) {
                checkValid(p + (if (kind == 1L) 84 else 44) == end)
                checkBox(p + 4)
                checkNumbers(p + 36, if (kind == 1L) 6 else 1)
                if (kind == 0L) checkValid(f64(p + 36) >= 0.0)
            } else {
                checkValid(kind == 2L && p + 48 <= end && u32(p + 4) <= 1L)
                val cutoutCount = u32(p + 8)
                val circleCount = u32(p + 12)
                val circles = p.toLong() + 48L + 32L * cutoutCount
                checkValid(circles + 24L * circleCount == end.toLong())
                checkNumbers(p + 16, (end - p - 16) / 8)
                var j = p + 16
                while (j < circles.toInt()) {
                    checkValid(f64(j) < f64(j + 16) && f64(j + 8) < f64(j + 24))
                    j += 32
                }
                while (j < end) {
                    checkValid(isPositive(f64(j + 16)))
                    j += 24
                }
            }
        }
    }

    private fun validateCommands() {
        var geometry = 0L
        for (i in 0 until sectionCount[SEC_COMMANDS]) {
            val p = at(SEC_COMMANDS, i)
            val tag = u32(p)
            val op = (tag and 255L).toInt()
            checkValid(op in 0..5 && if (op == 4) tag < 1024L else tag == op.toLong())
            checkValid(u32(p + 4) == geometry)
            if (op == 4) {
                val arc = at(SEC_GEOMETRY, geometry.toInt())
                checkValid(f64(arc) >= 0.0 && f64(arc + 8) >= 0.0)
            }
            geometry += COMMAND_ARITY[op]
        }
        checkValid(geometry == sectionCount[SEC_GEOMETRY].toLong())
        checkNumbers(sectionBase[SEC_GEOMETRY], geometry.toInt())
    }

    private fun checkPathEnd(start: Int, count: Int): Int {
        checkValid(count > 0 && start.toLong() + count.toLong() <= sectionCount[SEC_COMMANDS].toLong())
        checkValid(u32(at(SEC_COMMANDS, start)) == 0L, "Path must begin with moveTo")
        return start + count
    }

    private fun validateMarkers(): Int {
        var command = 0
        for (i in 0 until sectionCount[SEC_MARKERS]) {
            val p = at(SEC_MARKERS, i)
            val end = at(SEC_MARKERS, i + 1)
            checkValid(p + 44 <= end)
            val flags = u32(p)
            checkValid(flags < 128L && (flags and 6L) != 6L && (flags and 24L) != 24L && u32(p + 4) == command.toLong())
            checkNumbers(p + 8, 4)
            checkValid(isPositive(f64(p + 24)) && isPositive(f64(p + 32)))
            var parts = p + 40
            if ((flags and 64L) != 0L) {
                checkBox(parts, viewBox = true)
                parts += 32
            }
            if ((flags and 6L) == 4L) {
                checkNumbers(parts, 1)
                parts += 8
            }
            val count = u32(parts)
            checkValid(count > 0L && parts.toLong() + 4L + count * 8L == end.toLong())
            var j = parts + 4
            while (j < end) {
                checkRef(SEC_PAINTS, u32(j))
                command = checkPathEnd(command, u32(j + 4).toInt())
                j += 8
            }
        }
        return command
    }

    private fun validateEdges(markerSlots: Long) {
        checkValid(sectionCount[SEC_EDGES] > 0)
        val slots = at(SEC_EDGES, 0)
        val end = at(SEC_EDGES, 1)
        checkValid((end - slots) % 4 == 0)
        var p = slots
        while (p < end) {
            val id = u32(p)
            if (id != MDLB_NONE) {
                checkRef(SEC_CLIPS, id)
                checkValid(u32(at(SEC_CLIPS, id.toInt())) == 0L)
            }
            p += 4
        }
        for (i in 1 until sectionCount[SEC_EDGES]) {
            val start = at(SEC_EDGES, i)
            val stop = at(SEC_EDGES, i + 1)
            checkValid((stop - start) % 16 == 0)
            var q = start
            while (q < stop) {
                val slotOff = slots.toLong() + 4L * u32(q)
                checkValid(slotOff < end.toLong() && u32(slotOff.toInt()) != MDLB_NONE)
                checkRef(SEC_COLORS, u32(q + 4))
                checkMarkerRef(u32(q + 8), markerSlots)
                checkMarkerRef(u32(q + 12), markerSlots)
                q += 16
            }
        }
    }

    // --- Materialization ---

    private fun string(id: Long): String {
        val idx = id.toInt()
        return decodedStrings[idx] ?: bytes.decodeToString(
            startIndex = at(SEC_STRINGS, idx),
            endIndex = at(SEC_STRINGS, idx + 1),
            throwOnInvalidSequence = true,
        ).also { decodedStrings[idx] = it }
    }

    private fun optString(id: Long): String? = if (id == MDLB_NONE) null else string(id)
    private fun optIndex(id: Long): Int? = if (id == MDLB_NONE) null else id.toInt()
    private fun point(offset: Int): DrawPoint = DrawPoint(f64(offset), f64(offset + 8))
    private fun box(offset: Int): DrawBox = DrawBox(
        x = f64(offset),
        y = f64(offset + 8),
        width = f64(offset + 16),
        height = f64(offset + 24),
    )

    private fun transform(offset: Int): DrawGroupTransform = DrawGroupTransform(
        colX = point(offset),
        colY = point(offset + 16),
        translation = point(offset + 32),
    )

    private fun color(id: Long): DrawColor {
        val p = at(SEC_COLORS, id.toInt())
        return DrawColor(f64(p), f64(p + 8), f64(p + 16), f64(p + 24))
    }

    private fun optColor(id: Long): DrawColor? = if (id == MDLB_NONE) null else color(id)

    private fun paint(id: Long): DrawPaint {
        val p = at(SEC_PAINTS, id.toInt())
        val fill = optColor(u32(p))
        val strokeColorId = u32(p + 4)
        val stroke = if (strokeColorId == MDLB_NONE) {
            null
        } else {
            val flags = u32(p + 8).toInt()
            DrawStroke(
                color = color(strokeColorId),
                width = f64(p + 16),
                dash = if ((flags and 16) != 0) f64(p + 24) to f64(p + 32) else null,
                lineCap = DrawLineCap.entries[flags and 3],
                lineJoin = DrawLineJoin.entries[(flags shr 2) and 3],
            )
        }
        return DrawPaint(fill = fill, stroke = stroke)
    }

    private fun style(id: Long): DrawTextStyle {
        val p = at(SEC_STYLES, id.toInt())
        val end = at(SEC_STYLES, id.toInt() + 1)
        val families = ArrayList<DrawFontFamily>((end - p - 24) / 8)
        var j = p + 24
        while (j < end) {
            val kind = u32(j)
            val arg = u32(j + 4)
            families += if (kind == 0L) {
                DrawFontFamily.Named(string(arg))
            } else {
                DrawFontFamily.Generic(DrawGenericFontFamily.entries[arg.toInt()])
            }
            j += 8
        }
        return DrawTextStyle(
            families = families,
            size = f64(p + 16),
            weight = optIndex(u32(p + 4)),
            style = DrawFontStyle.entries[u32(p + 8).toInt()],
            fill = color(u32(p)),
        )
    }

    private fun effects(id: Long): DrawGroupEffects? {
        if (id == MDLB_NONE) return null
        val p = at(SEC_EFFECTS, id.toInt())
        val flags = u32(p).toInt()
        val opacityOff = p + 4 + if ((flags and 1) != 0) 48 else 0
        val clipOff = opacityOff + if ((flags and 2) != 0) 8 else 0
        return DrawGroupEffects(
            transform = if ((flags and 1) != 0) transform(p + 4) else null,
            opacity = if ((flags and 2) != 0) f64(opacityOff) else null,
            clip = if ((flags and 4) != 0) box(clipOff) else null,
        )
    }

    private fun commands(start: Int, count: Int): List<DrawPathCommand> = List(count) { offset ->
        val c = at(SEC_COMMANDS, start + offset)
        val opcode = bytes[c].toInt() and 0xff
        val flags = bytes[c + 1].toInt() and 0xff
        val g = at(SEC_GEOMETRY, u32(c + 4).toInt())
        when (opcode) {
            0 -> DrawPathCommand.MoveTo(point(g))
            1 -> DrawPathCommand.LineTo(point(g))
            2 -> DrawPathCommand.QuadTo(control = point(g), end = point(g + 16))
            3 -> DrawPathCommand.CubicTo(
                control1 = point(g),
                control2 = point(g + 16),
                end = point(g + 32),
            )
            4 -> DrawPathCommand.ArcTo(
                radii = point(g),
                xAxisRotationDeg = f64(g + 16),
                largeArc = (flags and 1) != 0,
                clockwise = (flags and 2) != 0,
                end = point(g + 24),
            )
            else -> DrawPathCommand.Close
        }
    }

    private fun marker(defId: Long): DrawMarker {
        val idx = defId.toInt()
        val p = at(SEC_MARKERS, idx)
        val end = at(SEC_MARKERS, idx + 1)
        val flags = u32(p).toInt()
        val hasViewBox = (flags and 64) != 0
        val angleOff = p + 40 + if (hasViewBox) 32 else 0
        val orientation = (flags shr 1) and 3
        val overflow = (flags shr 3) and 3
        val partsOff = angleOff + if (orientation == 2) 8 else 0
        val partCount = u32(partsOff).toInt()

        var cmdStart = u32(p + 4).toInt()
        val parts = ArrayList<DrawMarkerPart>(partCount)
        var j = partsOff + 4
        while (j < end) {
            val partPaint = paint(u32(j))
            val cmdCount = u32(j + 4).toInt()
            parts += DrawMarkerPart(commands = commands(cmdStart, cmdCount), paint = partPaint)
            cmdStart += cmdCount
            j += 8
        }

        val first = parts[0]
        return DrawMarker(
            viewBox = if (hasViewBox) box(p + 40) else null,
            reference = point(p + 8),
            width = f64(p + 24),
            height = f64(p + 32),
            units = if ((flags and 1) != 0) DrawMarkerUnits.StrokeWidth else DrawMarkerUnits.UserSpaceOnUse,
            orient = when (orientation) {
                0 -> DrawMarkerOrient.Auto
                1 -> DrawMarkerOrient.AutoStartReverse
                else -> DrawMarkerOrient.Angle(f64(angleOff))
            },
            roundStroke = (flags and 32) != 0,
            commands = first.commands,
            paint = first.paint,
            extraParts = if (parts.size > 1) parts.subList(1, parts.size) else emptyList(),
            overflowVisible = when (overflow) {
                1 -> false
                2 -> true
                else -> null
            },
        )
    }

    private fun clipRect(offset: Int): DrawClipRect = DrawClipRect(
        min = point(offset),
        max = point(offset + 16),
    )

    private fun clipWindow(id: Long): DrawClipWindow {
        val idx = id.toInt()
        val p = at(SEC_CLIPS, idx)
        val end = at(SEC_CLIPS, idx + 1)
        val cutoutCount = u32(p + 8).toInt()
        val circlesOff = p + 48 + 32 * cutoutCount
        val cutouts = List(cutoutCount) { k -> clipRect(p + 48 + 32 * k) }
        val circleCount = (end - circlesOff) / 24
        val circleCutouts = List(circleCount) { k ->
            val off = circlesOff + 24 * k
            DrawClipCircle(center = point(off), radius = f64(off + 16))
        }
        return DrawClipWindow(
            frame = clipRect(p + 16),
            cutouts = cutouts,
            separateMarkers = u32(p + 4) != 0L,
            circleCutouts = circleCutouts,
        )
    }

    private fun item(index: Int): DrawItem {
        val p = at(SEC_ITEMS, index)
        val end = at(SEC_ITEMS, index + 1)
        val kind = u32(p).toInt()
        val resId = u32(p + 4)
        return when (kind) {
            0 -> DrawItem.Rect(
                bounds = box(p + 8),
                radius = f64(p + 40),
                paint = paint(resId),
            )
            1 -> DrawItem.Circle(
                center = point(p + 8),
                radius = f64(p + 24),
                paint = paint(resId),
            )
            2 -> DrawItem.Ellipse(
                center = point(p + 8),
                radii = point(p + 24),
                paint = paint(resId),
            )
            3 -> {
                val count = (end - p - 8) / 16
                DrawItem.Polygon(
                    points = List(count) { k -> point(p + 8 + 16 * k) },
                    paint = paint(resId),
                )
            }
            4, 5 -> {
                val clipsStart = p + if (kind == 5) 28 else 24
                val clipCount = (end - clipsStart) / 4
                val clips = List(clipCount) { k ->
                    val c = at(SEC_CLIPS, u32(clipsStart + 4 * k).toInt())
                    val bounds = box(c + 4)
                    if (u32(c) == 0L) {
                        DrawLocalClip.Rect(bounds = bounds, radius = f64(c + 36))
                    } else {
                        DrawLocalClip.TransformedRect(bounds = bounds, transform = transform(c + 36))
                    }
                }
                val path = DrawPath(
                    commands = commands(u32(p + 8).toInt(), u32(p + 12).toInt()),
                    paint = paint(resId),
                    startMarker = optIndex(u32(p + 16)),
                    endMarker = optIndex(u32(p + 20)),
                    clips = clips,
                )
                if (kind == 5) {
                    DrawItem.WindowedPath(path = path, window = clipWindow(u32(p + 24)))
                } else {
                    DrawItem.Path(path = path)
                }
            }
            6, 7 -> {
                val firstRun = u32(p + 8).toInt()
                val runCount = u32(p + 12).toInt()
                val flags = u32(p + 16).toInt()
                val anchor = DrawTextAnchor.entries[flags and 3]
                val baseline = DrawTextBaseline.entries[(flags shr 2) and 3]
                val textStyle = style(resId)
                val reservedBounds = if ((flags and 32) != 0) box(end - 32) else null
                if (kind == 6) {
                    val r = at(SEC_RUNS, firstRun)
                    DrawItem.Text(
                        text = string(u32(r)),
                        position = point(r + 4),
                        dy = f64(r + 20),
                        anchor = anchor,
                        baseline = baseline,
                        style = textStyle,
                        reservedBounds = reservedBounds,
                    )
                } else {
                    val runs = List(runCount) { k ->
                        val r = at(SEC_RUNS, firstRun + k)
                        DrawTextRun(
                            text = string(u32(r)),
                            position = point(r + 4),
                            dy = f64(r + 20),
                        )
                    }
                    DrawItem.TextRuns(
                        runs = runs,
                        anchor = anchor,
                        baseline = baseline,
                        style = textStyle,
                        textLength = if ((flags and 16) != 0) f64(p + 20) else null,
                        reservedBounds = reservedBounds,
                    )
                }
            }
            else -> throw MermanDrawListException("Unsupported DrawListBin item kind $kind")
        }
    }

    private fun edgeLayers(): DrawEdgeLayers {
        val slotsStart = at(SEC_EDGES, 0)
        val slotsEnd = at(SEC_EDGES, 1)
        val slotCount = (slotsEnd - slotsStart) / 4
        val clips = List(slotCount) { k ->
            val id = u32(slotsStart + 4 * k)
            if (id == MDLB_NONE) {
                null
            } else {
                val c = at(SEC_CLIPS, id.toInt())
                DrawSurfaceClip(bounds = box(c + 4), radius = f64(c + 36))
            }
        }
        val rowCount = sectionCount[SEC_EDGES] - 1
        val paths = List(rowCount) { rowIdx ->
            val start = at(SEC_EDGES, rowIdx + 1)
            val stop = at(SEC_EDGES, rowIdx + 2)
            val layerCount = (stop - start) / 16
            List(layerCount) { k ->
                val off = start + 16 * k
                DrawEdgeLayer(
                    clip = u32(off).toInt(),
                    color = color(u32(off + 4)),
                    startMarker = optIndex(u32(off + 8)),
                    endMarker = optIndex(u32(off + 12)),
                )
            }
        }
        return DrawEdgeLayers(clips = clips, paths = paths)
    }

    private fun materialize(): MermanDrawList {
        val root = sectionBase[SEC_ROOT]
        val markerSlots = u32(root + 64).toInt()
        val markers = List(markerSlots) { slot -> marker(u32(root + 68 + 4 * slot)) }
        val groups = List(sectionCount[SEC_GROUPS]) { index ->
            val g = at(SEC_GROUPS, index)
            val flags = u32(g).toInt()
            val firstItem = u32(g + 24).toInt()
            val itemCount = u32(g + 28).toInt()
            DrawGroup(
                id = optString(u32(g + 4)),
                role = DrawRole.entries[flags and 7],
                effects = effects(u32(g + 8)),
                interaction = if ((flags and 8) != 0) {
                    DrawInteraction(
                        href = optString(u32(g + 12)),
                        target = optString(u32(g + 16)),
                        tooltip = optString(u32(g + 20)),
                    )
                } else {
                    null
                },
                items = List(itemCount) { k -> item(firstItem + k) },
            )
        }
        return MermanDrawList(
            schemaVersion = MermanDrawList.SCHEMA_VERSION,
            family = string(u32(root)),
            viewport = DrawViewport(
                viewBox = box(root + 16),
                width = f64(root + 48),
                height = f64(root + 56),
                canvas = optColor(u32(root + 12)),
            ),
            metadata = DrawMetadata(
                title = optString(u32(root + 4)),
                description = optString(u32(root + 8)),
            ),
            markers = markers,
            groups = groups,
            edgeLayers = edgeLayers(),
        )
    }
}
