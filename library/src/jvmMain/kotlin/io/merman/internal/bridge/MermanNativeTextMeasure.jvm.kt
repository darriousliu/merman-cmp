package io.merman.internal.bridge

import com.sun.jna.Callback
import com.sun.jna.CallbackReference
import com.sun.jna.Pointer
import com.sun.jna.Structure
import io.merman.MermanException
import io.merman.MermanTextDirection
import io.merman.MermanTextMeasureRequest
import io.merman.MermanTextMeasurementOperation
import io.merman.MermanTextMeasurementPhase
import io.merman.MermanTextMeasurer
import io.merman.MermanTextWhiteSpace
import io.merman.MermanTextWrapMode

/**
 * JNA mapping of `MermanNativeTextMeasureRequest`.
 *
 * Keep the field order in lockstep with `crates/merman-ffi/include/merman.h`; the ABI-3 discovery
 * digest does not cover the text-measurement protocol structs.
 */
internal class MermanNativeTextMeasureRequestStruct : Structure() {
    @JvmField
    var structSize: Int = 0

    @JvmField
    var textMeasurementProtocolVersion: Int = 0

    @JvmField
    var text: MermanNativeSlice = MermanNativeSlice()

    @JvmField
    var fontFamily: MermanNativeSlice = MermanNativeSlice()

    @JvmField
    var fontSize: Double = 0.0

    @JvmField
    var fontWeight: MermanNativeSlice = MermanNativeSlice()

    @JvmField
    var fontStyle: MermanNativeSlice = MermanNativeSlice()

    @JvmField
    var maxWidth: Double = 0.0

    @JvmField
    var lineHeight: Double = 0.0

    @JvmField
    var letterSpacing: Double = 0.0

    @JvmField
    var wordSpacing: Double = 0.0

    @JvmField
    var wrapMode: Int = 0

    @JvmField
    var direction: Int = 0

    @JvmField
    var whiteSpace: Int = 0

    @JvmField
    var hasMaxWidth: Byte = 0

    @JvmField
    var phase: Int = 0

    @JvmField
    var operation: Int = 0

    override fun getFieldOrder(): List<String> = listOf(
        "structSize",
        "textMeasurementProtocolVersion",
        "text",
        "fontFamily",
        "fontSize",
        "fontWeight",
        "fontStyle",
        "maxWidth",
        "lineHeight",
        "letterSpacing",
        "wordSpacing",
        "wrapMode",
        "direction",
        "whiteSpace",
        "hasMaxWidth",
        "phase",
        "operation",
    )
}

/** JNA mapping of `MermanNativeTextMeasureResult`. */
internal class MermanNativeTextMeasureResultStruct : Structure() {
    @JvmField
    var structSize: Int = 0

    @JvmField
    var handled: Byte = 0

    @JvmField
    var hasRawWidth: Byte = 0

    @JvmField
    var resultKind: Int = 0

    @JvmField
    var width: Double = 0.0

    @JvmField
    var height: Double = 0.0

    @JvmField
    var length: Double = 0.0

    @JvmField
    var bboxLeft: Double = 0.0

    @JvmField
    var bboxRight: Double = 0.0

    @JvmField
    var rawWidth: Double = 0.0

    @JvmField
    var lineCount: MermanNativeSizeT = MermanNativeSizeT()

    override fun getFieldOrder(): List<String> = listOf(
        "structSize",
        "handled",
        "hasRawWidth",
        "resultKind",
        "width",
        "height",
        "length",
        "bboxLeft",
        "bboxRight",
        "rawWidth",
        "lineCount",
    )
}

/** JNA mapping of `MermanNativeTextMeasureCallback`. */
internal fun interface MermanNativeTextMeasureFn : Callback {
    fun invoke(request: Pointer, outResult: Pointer, userData: Pointer?): Int
}

/**
 * Adapts a Kotlin [MermanTextMeasurer] to the native text-measurement callback.
 *
 * The engine owns this bridge for its whole lifetime: JNA only tracks the trampoline through the
 * callback object, so dropping the reference while native code still holds [functionPointer] would
 * free the trampoline underneath a live engine.
 */
internal class MermanNativeTextMeasureBridge(private val measurer: MermanTextMeasurer) {
    private val callback = MermanNativeTextMeasureFn { request, outResult, _ ->
        respond(request, outResult)
        NATIVE_STATUS_OK
    }

    val functionPointer: Pointer = CallbackReference.getFunctionPointer(callback)

    private fun respond(requestPointer: Pointer, resultPointer: Pointer) {
        val result = Structure.newInstance(
            MermanNativeTextMeasureResultStruct::class.java,
            resultPointer,
        )
        result.read()
        val measured = try {
            decode(requestPointer)?.let(measurer::measure)
        } catch (error: Throwable) {
            if (error is VirtualMachineError) throw error
            // A failed host request falls back to Merman's built-in measurement for that request.
            null
        }
        if (measured == null) {
            result.handled = 0
            result.write()
            return
        }
        result.handled = 1
        result.resultKind = measured.resultKind
        result.width = measured.width
        result.height = measured.height
        result.length = measured.length
        result.bboxLeft = measured.bboxLeft
        result.bboxRight = measured.bboxRight
        result.hasRawWidth = if (measured.hasRawWidth) 1 else 0
        result.rawWidth = measured.rawWidth
        result.lineCount = MermanNativeSizeT(measured.lineCount)
        result.write()
    }

    private fun decode(requestPointer: Pointer): MermanTextMeasureRequest? {
        val request = Structure.newInstance(
            MermanNativeTextMeasureRequestStruct::class.java,
            requestPointer,
        )
        request.read()
        val protocolVersion = MermanTextMeasurementOperation.PROTOCOL_VERSION
        if (request.textMeasurementProtocolVersion != protocolVersion) {
            return null
        }
        val wrapMode = MermanTextWrapMode.fromCode(request.wrapMode) ?: return null
        val direction = MermanTextDirection.fromCode(request.direction) ?: return null
        val whiteSpace = MermanTextWhiteSpace.fromCode(request.whiteSpace) ?: return null
        val phase = MermanTextMeasurementPhase.fromCode(request.phase) ?: return null
        return MermanTextMeasureRequest(
            text = request.text.utf8OrEmpty(),
            fontFamily = request.fontFamily.utf8OrEmpty(),
            fontSize = request.fontSize,
            fontWeight = request.fontWeight.utf8OrEmpty(),
            fontStyle = request.fontStyle.utf8OrEmpty(),
            maxWidth = request.maxWidth.takeIf { request.hasMaxWidth != 0.toByte() },
            lineHeight = request.lineHeight,
            letterSpacing = request.letterSpacing,
            wordSpacing = request.wordSpacing,
            wrapMode = wrapMode,
            direction = direction,
            whiteSpace = whiteSpace,
            phase = phase,
            operation = request.operation,
        )
    }
}

private fun MermanNativeSlice.utf8OrEmpty(): String {
    val pointer = data ?: return ""
    val size = length.toLong()
    if (size <= 0L) return ""
    if (size > Int.MAX_VALUE) {
        throw MermanException.internalContract(
            "Merman native text-measurement slice exceeds the addressable JVM range",
        )
    }
    return pointer.getByteArray(0, size.toInt()).decodeToString(throwOnInvalidSequence = false)
}
