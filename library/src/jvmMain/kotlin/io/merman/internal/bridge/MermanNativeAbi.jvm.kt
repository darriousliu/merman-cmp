package io.merman.internal.bridge

import com.sun.jna.Function
import com.sun.jna.IntegerType
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import com.sun.jna.Structure
import com.sun.jna.ptr.LongByReference
import io.merman.Merman
import io.merman.MermanEngineServices
import io.merman.MermanException
import io.merman.MermanOperationResult
import io.merman.internal.MermanBindingOperationId
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Locale

private const val NATIVE_ABI_VERSION = 4
private const val NATIVE_MINIMUM_PREFIX_LAYOUT_DIGEST =
    "sha256:625a760f4d5514b346e13e514c3095e202eb718497c410634d7c5bfd3e1fdce2"

internal const val NATIVE_STATUS_OK = 0

private object NativeOperation {
    private val codes = mapOf(
        MermanBindingOperationId.SVG to 1,
        MermanBindingOperationId.PNG to 2,
        MermanBindingOperationId.JPEG to 3,
        MermanBindingOperationId.PDF to 4,
        MermanBindingOperationId.ASCII to 5,
        MermanBindingOperationId.SEMANTIC_JSON to 6,
        MermanBindingOperationId.LAYOUT_JSON to 7,
        MermanBindingOperationId.ANALYSIS_JSON to 8,
        MermanBindingOperationId.ANALYSIS_FACTS_JSON to 9,
        MermanBindingOperationId.VALIDATION_JSON to 10,
        MermanBindingOperationId.DOCUMENT_ANALYSIS_JSON to 11,
        MermanBindingOperationId.DOCUMENT_ANALYSIS_FACTS_JSON to 12,
        MermanBindingOperationId.SVG_PLAN_JSON to 13,
        MermanBindingOperationId.EDGE_GEOMETRY_JSON to 14,
        MermanBindingOperationId.RESOLVE_THEME to 18,
        MermanBindingOperationId.EXPORT_THEME_PRESET to 19,
        MermanBindingOperationId.DRAW_LIST_JSON to 20,
        MermanBindingOperationId.DRAW_LIST_BIN to 21,
    )

    fun code(operationId: String): Int = codes[operationId]
        ?: throw MermanException(
            "{\"version\":1,\"ok\":false,\"status\":7," +
                "\"status_name\":\"unsupported-operation\"," +
                "\"kind\":\"unknown-operation\",\"capability_id\":null," +
                "\"message\":\"${escapeJsonString("Unknown Merman operation `$operationId`")}\"}",
        )
}

/** JNA mapping for C's unsigned `size_t`, including 64-bit Windows where `long` is 32-bit. */
internal class MermanNativeSizeT() : IntegerType(Native.SIZE_T_SIZE, 0, true) {
    constructor(value: Long) : this() {
        setValue(value)
    }

    override fun toByte(): Byte = toLong().toByte()

    override fun toShort(): Short = toLong().toShort()
}

internal open class MermanNativeSlice : Structure() {
    @JvmField
    var structSize: Int = 0

    @JvmField
    var data: Pointer? = null

    @JvmField
    var length: MermanNativeSizeT = MermanNativeSizeT()

    override fun getFieldOrder(): List<String> = listOf("structSize", "data", "length")
}

internal class MermanNativeSliceByValue : MermanNativeSlice(), Structure.ByValue

internal class MermanNativeBuffer : Structure() {
    @JvmField
    var structSize: Int = 0

    @JvmField
    var data: Pointer? = null

    @JvmField
    var length: MermanNativeSizeT = MermanNativeSizeT()

    override fun getFieldOrder(): List<String> = listOf("structSize", "data", "length")
}

internal class MermanNativeEngineConfig : Structure() {
    @JvmField
    var structSize: Int = 0

    @JvmField
    var optionsJson: MermanNativeSlice = MermanNativeSlice()

    @JvmField
    var textMeasure: Pointer? = null

    @JvmField
    var textMeasureUserData: Pointer? = null

    override fun getFieldOrder(): List<String> = listOf(
        "structSize",
        "optionsJson",
        "textMeasure",
        "textMeasureUserData",
    )
}

internal class MermanNativeOperationRequest : Structure() {
    @JvmField
    var structSize: Int = 0

    @JvmField
    var operation: Int = 0

    @JvmField
    var source: MermanNativeSlice = MermanNativeSlice()

    @JvmField
    var uri: MermanNativeSlice = MermanNativeSlice()

    @JvmField
    var optionsJson: MermanNativeSlice = MermanNativeSlice()

    override fun getFieldOrder(): List<String> = listOf(
        "structSize",
        "operation",
        "source",
        "uri",
        "optionsJson",
    )
}

internal class MermanNativeResult : Structure() {
    @JvmField
    var structSize: Int = 0

    @JvmField
    var allocationToken: Long = 0

    @JvmField
    var status: Int = 0

    @JvmField
    var operation: Int = 0

    @JvmField
    var mediaType: MermanNativeSlice = MermanNativeSlice()

    @JvmField
    var data: MermanNativeBuffer = MermanNativeBuffer()

    @JvmField
    var metadataOrErrorJson: MermanNativeBuffer = MermanNativeBuffer()

    override fun getFieldOrder(): List<String> = listOf(
        "structSize",
        "allocationToken",
        "status",
        "operation",
        "mediaType",
        "data",
        "metadataOrErrorJson",
    )

    fun prepareForCall() {
        clear()
        structSize = size()
        write()
    }
}

internal class MermanNativeApiRequest : Structure() {
    @JvmField
    var structSize: Int = 0

    @JvmField
    var expectedAbiVersion: Int = 0

    @JvmField
    var expectedMinimumPrefixLayoutDigest: MermanNativeSlice = MermanNativeSlice()

    override fun getFieldOrder(): List<String> = listOf(
        "structSize",
        "expectedAbiVersion",
        "expectedMinimumPrefixLayoutDigest",
    )
}

internal class MermanNativeApi : Structure() {
    @JvmField
    var structSize: Int = 0

    @JvmField
    var abiVersion: Int = 0

    @JvmField
    var minimumPrefixLayoutDigest: MermanNativeSlice = MermanNativeSlice()

    @JvmField
    var fullDescriptorDigest: MermanNativeSlice = MermanNativeSlice()

    @JvmField
    var capabilityCatalogDigest: MermanNativeSlice = MermanNativeSlice()

    @JvmField
    var packageVersion: MermanNativeSlice = MermanNativeSlice()

    @JvmField
    var runtimeCatalog: Pointer? = null

    @JvmField
    var engineNew: Pointer? = null

    @JvmField
    var engineTryClose: Pointer? = null

    @JvmField
    var executeCollect: Pointer? = null

    @JvmField
    var resultFree: Pointer? = null

    @JvmField
    var metadataCollect: Pointer? = null

    @JvmField
    var engineNewWithServices: Pointer? = null

    @JvmField
    var operationControlNew: Pointer? = null

    @JvmField
    var operationControlCancel: Pointer? = null

    @JvmField
    var operationControlRelease: Pointer? = null

    @JvmField
    var executeCollectControlled: Pointer? = null

    @JvmField
    var engineNewWithFonts: Pointer? = null

    override fun getFieldOrder(): List<String> = listOf(
        "structSize",
        "abiVersion",
        "minimumPrefixLayoutDigest",
        "fullDescriptorDigest",
        "capabilityCatalogDigest",
        "packageVersion",
        "runtimeCatalog",
        "engineNew",
        "engineTryClose",
        "executeCollect",
        "resultFree",
        "metadataCollect",
        "engineNewWithServices",
        "operationControlNew",
        "operationControlCancel",
        "operationControlRelease",
        "executeCollectControlled",
        "engineNewWithFonts",
    )
}

internal class MermanNativeIconPack : Structure() {
    @JvmField
    var structSize: Int = 0

    @JvmField
    var json: MermanNativeSlice = MermanNativeSlice()

    @JvmField
    var registrationName: MermanNativeSlice = MermanNativeSlice()

    override fun getFieldOrder(): List<String> = listOf(
        "structSize",
        "json",
        "registrationName",
    )
}

internal class MermanNativeEngineServicesConfig : Structure() {
    @JvmField
    var structSize: Int = 0

    @JvmField
    var engineConfig: MermanNativeEngineConfig = MermanNativeEngineConfig()

    @JvmField
    var iconPacks: Pointer? = null

    @JvmField
    var iconPackCount: MermanNativeSizeT = MermanNativeSizeT()

    override fun getFieldOrder(): List<String> = listOf(
        "structSize",
        "engineConfig",
        "iconPacks",
        "iconPackCount",
    )
}

private class BorrowedUtf8(value: String?) {
    private val bytes: ByteArray? = value?.toByteArray(Charsets.UTF_8)
    private val memory: Memory? = bytes?.let { bytes ->
        Memory(maxOf(1, bytes.size).toLong()).also { memory ->
            if (bytes.isNotEmpty()) {
                memory.write(0, bytes, 0, bytes.size)
            }
        }
    }

    val slice: MermanNativeSlice = MermanNativeSlice().apply {
        structSize = size()
        data = memory
        length = MermanNativeSizeT(bytes?.size?.toLong() ?: 0)
    }

    val byValueSlice: MermanNativeSliceByValue = MermanNativeSliceByValue().apply {
        structSize = size()
        data = memory
        length = MermanNativeSizeT(bytes?.size?.toLong() ?: 0)
    }
}

private data class NativeFunctions(
    val library: NativeLibrary,
    val runtimeCatalog: Function,
    val engineNew: Function,
    val engineTryClose: Function,
    val executeCollect: Function,
    val resultFree: Function,
    val metadataCollect: Function,
    val engineNewWithServices: Function,
    val operationControlNew: Function,
    val operationControlCancel: Function,
    val operationControlRelease: Function,
    val executeCollectControlled: Function,
    val packageVersion: String,
)

private data class OwnedNativeResult(
    val mediaType: ByteArray,
    val data: ByteArray,
    val metadataOrErrorJson: ByteArray,
)

/**
 * A live native engine token plus the host callback trampolines it borrows.
 *
 * Native code keeps raw function pointers into [textMeasure], so the bridge must outlive the
 * engine; holding it here ties both lifetimes to the owning [MermanEngine].
 */
internal class MermanNativeEngineToken(
    val value: Long,
    @Suppress("unused") private val textMeasure: MermanNativeTextMeasureBridge?,
)

/** Process-wide ABI-v3 bridge. The native library and its function table live for the JVM lifetime. */
internal object MermanNativeRuntime {
    private val native: NativeFunctions by lazy(LazyThreadSafetyMode.SYNCHRONIZED, ::discover)

    val packageVersion: String
        get() = native.packageVersion

    fun ensureLoaded() {
        native
    }

    fun runtimeCatalogJson(): String = withProducedResult(
        expectedOperation = 0,
        call = { result -> native.runtimeCatalog.invokeInt(arrayOf(result.pointer)) },
        decode = { result -> result.metadataOrErrorJson.requiredUtf8("runtime catalog") },
    )

    fun metadataJson(id: String): String {
        val borrowedId = BorrowedUtf8(id)
        return withProducedResult(
            expectedOperation = 0,
            call = { result ->
                native.metadataCollect.invokeInt(
                    arrayOf(borrowedId.byValueSlice, result.pointer),
                )
            },
            decode = { result -> result.metadataOrErrorJson.requiredUtf8("metadata `$id`") },
        )
    }

    fun createEngine(
        optionsJson: String?,
        services: MermanEngineServices?,
    ): MermanNativeEngineToken {
        val textMeasure = services?.textMeasurer?.let(::MermanNativeTextMeasureBridge)
        val iconPackSet = services?.iconPackSet
        val token = if (iconPackSet == null) {
            createEngineWithoutIconPacks(optionsJson, textMeasure)
        } else {
            iconPackSet.withBorrowedPacks { packJson, registrationNames ->
                createEngineWithIconPacks(optionsJson, packJson, registrationNames, textMeasure)
            }
        }
        return MermanNativeEngineToken(token, textMeasure)
    }

    fun execute(
        engine: Long,
        operationId: String,
        source: String,
        optionsJson: String?,
        uri: String?,
        control: Long?,
    ): MermanOperationResult {
        val operation = NativeOperation.code(operationId)
        val sourceBytes = BorrowedUtf8(source)
        val uriBytes = BorrowedUtf8(uri)
        val optionsBytes = BorrowedUtf8(optionsJson)
        val request = MermanNativeOperationRequest().apply {
            structSize = size()
            this.operation = operation
            this.source = sourceBytes.slice
            this.uri = uriBytes.slice
            this.optionsJson = optionsBytes.slice
            write()
        }

        return withProducedResult(
            expectedOperation = operation,
            call = { output ->
                if (control == null) {
                    native.executeCollect.invokeInt(
                        arrayOf(engine, request.pointer, output.pointer),
                    )
                } else {
                    native.executeCollectControlled.invokeInt(
                        arrayOf(engine, control, request.pointer, output.pointer),
                    )
                }
            },
            decode = { result ->
                MermanOperationResult(
                    operationId = operationId,
                    mediaType = result.mediaType.requiredUtf8("operation media type"),
                    data = result.data,
                    metadataJson = result.metadataOrErrorJson.requiredUtf8("operation metadata"),
                )
            },
        )
    }

    fun tryCloseEngine(engine: Long) {
        val status = native.engineTryClose.invokeInt(arrayOf(engine))
        if (status != NATIVE_STATUS_OK) {
            throw statusException(status, "Unable to close Merman engine")
        }
    }

    fun createOperationControl(timeoutMs: Long?): Long {
        require(timeoutMs == null || timeoutMs >= 0) { "timeoutMs must not be negative" }
        val token = LongByReference(0)
        withProducedResult(
            expectedOperation = 0,
            call = { result ->
                native.operationControlNew.invokeInt(
                    arrayOf(
                        timeoutMs ?: 0L,
                        if (timeoutMs == null) 0.toByte() else 1.toByte(),
                        token,
                        result.pointer,
                    ),
                )
            },
            decode = { Unit },
        )
        return token.value.takeIf { it != 0L }
            ?: throw MermanException.internalContract(
                "Merman returned a null operation-control token after successful construction",
            )
    }

    fun cancelOperationControl(control: Long) {
        val status = native.operationControlCancel.invokeInt(arrayOf(control))
        if (status != NATIVE_STATUS_OK) {
            throw statusException(status, "Unable to cancel Merman operation control")
        }
    }

    fun releaseOperationControl(control: Long) {
        val status = native.operationControlRelease.invokeInt(arrayOf(control))
        if (status != NATIVE_STATUS_OK) {
            throw statusException(status, "Unable to release Merman operation control")
        }
    }

    private fun createEngineWithoutIconPacks(
        optionsJson: String?,
        textMeasureBridge: MermanNativeTextMeasureBridge?,
    ): Long {
        val borrowedOptions = BorrowedUtf8(optionsJson)
        val config = MermanNativeEngineConfig().apply {
            structSize = size()
            this.optionsJson = borrowedOptions.slice
            textMeasure = textMeasureBridge?.functionPointer
            textMeasureUserData = null
            write()
        }
        val token = LongByReference(0)
        withProducedResult(
            expectedOperation = 0,
            call = { result ->
                native.engineNew.invokeInt(arrayOf(config.pointer, token, result.pointer))
            },
            decode = { Unit },
        )
        return requireEngineToken(token.value)
    }

    private fun createEngineWithIconPacks(
        optionsJson: String?,
        packJson: Array<String>,
        registrationNames: Array<String?>,
        textMeasureBridge: MermanNativeTextMeasureBridge?,
    ): Long {
        if (packJson.size != registrationNames.size) {
            throw MermanException.internalContract(
                "Merman icon pack JSON and registration-name arrays differ in length",
            )
        }
        val borrowedOptions = BorrowedUtf8(optionsJson)
        val engineConfig = MermanNativeEngineConfig().apply {
            structSize = size()
            this.optionsJson = borrowedOptions.slice
            textMeasure = textMeasureBridge?.functionPointer
            textMeasureUserData = null
        }

        @Suppress("UNCHECKED_CAST")
        val nativePacks = if (packJson.isEmpty()) {
            emptyArray()
        } else {
            MermanNativeIconPack().toArray(packJson.size) as Array<MermanNativeIconPack>
        }
        val borrowedJson = packJson.map(::BorrowedUtf8)
        val borrowedNames = registrationNames.map(::BorrowedUtf8)
        nativePacks.forEachIndexed { index, pack ->
            pack.structSize = pack.size()
            pack.json = borrowedJson[index].slice
            pack.registrationName = borrowedNames[index].slice
            pack.write()
        }

        val services = MermanNativeEngineServicesConfig().apply {
            structSize = size()
            this.engineConfig = engineConfig
            iconPacks = nativePacks.firstOrNull()?.pointer
            iconPackCount = MermanNativeSizeT(nativePacks.size.toLong())
            write()
        }
        val token = LongByReference(0)
        withProducedResult(
            expectedOperation = 0,
            call = { result ->
                native.engineNewWithServices.invokeInt(
                    arrayOf(services.pointer, token, result.pointer),
                )
            },
            decode = { Unit },
        )
        return requireEngineToken(token.value)
    }

    private fun requireEngineToken(token: Long): Long = token.takeIf { it != 0L }
        ?: throw MermanException.internalContract(
            "Merman returned a null engine token after successful construction",
        )

    private inline fun <T> withProducedResult(
        expectedOperation: Int,
        call: (MermanNativeResult) -> Int,
        decode: (OwnedNativeResult) -> T,
    ): T {
        val result = MermanNativeResult().apply(MermanNativeResult::prepareForCall)
        try {
            val callStatus = call(result)
            result.read()
            if (callStatus != NATIVE_STATUS_OK || result.status != NATIVE_STATUS_OK) {
                val rawError = result.metadataOrErrorJson.copyBytesOrNull()
                    ?.decodeToString(throwOnInvalidSequence = false)
                if (rawError != null) {
                    throw MermanException(rawError)
                }
                val failureStatus = callStatus.takeIf { it != NATIVE_STATUS_OK } ?: result.status
                throw statusException(failureStatus, "Merman native call failed")
            }
            if (result.allocationToken == 0L) {
                throw MermanException.internalContract(
                    "Merman native call succeeded without an owned result allocation",
                )
            }
            if (result.operation != expectedOperation) {
                throw MermanException.internalContract(
                    "Merman native result operation does not match the request",
                )
            }
            val ownedResult = OwnedNativeResult(
                mediaType = result.mediaType.copyBytes("operation media type"),
                data = result.data.copyBytes("operation data"),
                metadataOrErrorJson = result.metadataOrErrorJson.copyBytes(
                    "metadata or error payload",
                ),
            )
            return decode(ownedResult)
        } finally {
            native.resultFree.invokeVoid(arrayOf(result.pointer))
        }
    }

    private fun discover(): NativeFunctions {
        val library = loadLibrary()
        val discovery = library.getFunction("merman_get_native_api")
        val expectedDigest = BorrowedUtf8(NATIVE_MINIMUM_PREFIX_LAYOUT_DIGEST)
        val request = MermanNativeApiRequest().apply {
            structSize = size()
            expectedAbiVersion = NATIVE_ABI_VERSION
            expectedMinimumPrefixLayoutDigest = expectedDigest.slice
            write()
        }
        val api = MermanNativeApi().apply {
            clear()
            structSize = size()
            write()
        }
        val status = discovery.invokeInt(arrayOf(request.pointer, api.pointer))
        if (status != NATIVE_STATUS_OK) {
            throw statusException(status, "Merman native ABI discovery failed")
        }
        api.read()
        if (api.abiVersion != NATIVE_ABI_VERSION) {
            throw MermanException.internalContract(
                "Merman native ABI ${api.abiVersion} was discovered; expected $NATIVE_ABI_VERSION",
            )
        }
        val actualDigest = api.minimumPrefixLayoutDigest.requiredUtf8(
            "native ABI minimum-prefix layout digest",
        )
        if (actualDigest != NATIVE_MINIMUM_PREFIX_LAYOUT_DIGEST) {
            throw MermanException.internalContract(
                "Merman native ABI minimum-prefix layout digest does not match ABI 4",
            )
        }
        val controlledPrefixSize = api.size() - Native.POINTER_SIZE
        if (api.structSize < controlledPrefixSize) {
            throw MermanException.internalContract(
                "Merman native ABI 4 table does not expose operation-control functions",
            )
        }

        return NativeFunctions(
            library = library,
            runtimeCatalog = api.runtimeCatalog.requiredFunction("runtime_catalog"),
            engineNew = api.engineNew.requiredFunction("engine_new"),
            engineTryClose = api.engineTryClose.requiredFunction("engine_try_close"),
            executeCollect = api.executeCollect.requiredFunction("execute_collect"),
            resultFree = api.resultFree.requiredFunction("result_free"),
            metadataCollect = api.metadataCollect.requiredFunction("metadata_collect"),
            engineNewWithServices = api.engineNewWithServices.requiredFunction(
                "engine_new_with_services",
            ),
            operationControlNew = api.operationControlNew.requiredFunction(
                "operation_control_new",
            ),
            operationControlCancel = api.operationControlCancel.requiredFunction(
                "operation_control_cancel",
            ),
            operationControlRelease = api.operationControlRelease.requiredFunction(
                "operation_control_release",
            ),
            executeCollectControlled = api.executeCollectControlled.requiredFunction(
                "execute_collect_controlled",
            ),
            packageVersion = api.packageVersion.requiredUtf8("native package version"),
        )
    }

    private fun loadLibrary(): NativeLibrary {
        val explicitPath = System.getProperty("io.merman.native.library.path")
            ?.takeIf(String::isNotBlank)
            ?: System.getenv("MERMAN_NATIVE_LIBRARY_PATH")?.takeIf(String::isNotBlank)
        if (explicitPath != null) {
            return NativeLibrary.getInstance(explicitPath)
        }

        val platform = currentNativePlatform()
        val resourcePath = "/META-INF/merman/native/${platform.directory}/${platform.fileName}"
        val resource = MermanNativeRuntime::class.java.getResourceAsStream(resourcePath)
        if (resource != null) {
            val directory = Files.createTempDirectory("merman-native-").toFile().apply {
                deleteOnExit()
            }
            val extracted = directory.resolve(platform.fileName).apply { deleteOnExit() }
            resource.use { input ->
                Files.copy(input, extracted.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
            return NativeLibrary.getInstance(extracted.absolutePath)
        }

        return NativeLibrary.getInstance("merman_ffi")
    }
}

private data class NativePlatform(val directory: String, val fileName: String)

private fun currentNativePlatform(): NativePlatform {
    val os = System.getProperty("os.name").lowercase(Locale.ROOT)
    val architecture = when (System.getProperty("os.arch").lowercase(Locale.ROOT)) {
        "aarch64", "arm64" -> "aarch64"
        "amd64", "x86_64", "x64" -> "x86-64"
        else -> throw UnsatisfiedLinkError(
            "Unsupported Merman JVM architecture: ${System.getProperty("os.arch")}",
        )
    }
    return when {
        "mac" in os || "darwin" in os -> NativePlatform(
            directory = "darwin-$architecture",
            fileName = "libmerman_ffi.dylib",
        )
        "linux" in os -> NativePlatform(
            directory = "linux-$architecture",
            fileName = "libmerman_ffi.so",
        )
        "windows" in os -> {
            if (architecture != "x86-64") {
                throw UnsatisfiedLinkError("Merman JVM supports Windows x86-64 only")
            }
            NativePlatform(
                directory = "windows-x86-64",
                fileName = "merman_ffi.dll",
            )
        }
        else -> throw UnsatisfiedLinkError(
            "Unsupported Merman JVM operating system: ${System.getProperty("os.name")}",
        )
    }
}

private fun Pointer?.requiredFunction(name: String): Function = this?.let(Function::getFunction)
    ?: throw MermanException.internalContract(
        "Merman native ABI 4 function `$name` is unavailable",
    )

private fun ByteArray.requiredUtf8(description: String): String {
    return try {
        decodeToString(throwOnInvalidSequence = true)
    } catch (_: CharacterCodingException) {
        throw MermanException.internalContract("Merman $description is not valid UTF-8")
    }
}

private fun MermanNativeSlice.requiredUtf8(description: String): String =
    copyBytes(description).requiredUtf8(description)

private fun MermanNativeSlice.copyBytes(description: String): ByteArray = copyNativeBytes(
    data = data,
    length = length.toLong(),
    description = description,
)

private fun MermanNativeBuffer.copyBytes(description: String): ByteArray = copyNativeBytes(
    data = data,
    length = length.toLong(),
    description = description,
)

private fun MermanNativeBuffer.copyBytesOrNull(): ByteArray? {
    val byteLength = length.toLong()
    if (byteLength == 0L) return null
    return copyNativeBytes(data, byteLength, "native error payload")
}

private fun copyNativeBytes(
    data: Pointer?,
    length: Long,
    description: String,
): ByteArray {
    if (length < 0 || length > Int.MAX_VALUE.toLong()) {
        throw MermanException.internalContract(
            "Merman $description length cannot be represented by a JVM byte array",
        )
    }
    if (length == 0L) return byteArrayOf()
    val pointer = data ?: throw MermanException.internalContract(
        "Merman $description has a null pointer with a non-zero length",
    )
    return pointer.getByteArray(0, length.toInt())
}

private val nativeStatusNames = mapOf(
    1 to "invalid-argument",
    2 to "utf8-error",
    3 to "options-json-error",
    4 to "no-diagram",
    5 to "parse-error",
    6 to "render-error",
    7 to "unsupported-operation",
    8 to "panic",
    9 to "internal-error",
    10 to "resource-limit-exceeded",
    11 to "abi-mismatch",
    12 to "abi-layout-mismatch",
    13 to "callback-error",
    14 to "reentrant-call",
    15 to "invalid-engine",
    16 to "busy",
    17 to "cancelled",
)

private fun statusException(status: Int, message: String): MermanException {
    val statusName = nativeStatusNames[status]
        ?: return MermanException.internalContract("$message (unknown native status $status)")
    val kind = when (status) {
        14 -> "reentrant-call"
        16 -> "busy"
        else -> "generic"
    }
    if (status == 10 || status == 17) {
        return MermanException.internalContract("$message (native status $statusName)")
    }
    val escapedMessage = escapeJsonString(message)
    return MermanException(
        "{\"version\":1,\"ok\":false,\"status\":$status," +
            "\"status_name\":\"$statusName\",\"kind\":\"$kind\"," +
            "\"capability_id\":null,\"message\":\"$escapedMessage\"}",
    )
}

private fun escapeJsonString(value: String): String = buildString(value.length) {
    value.forEach { character ->
        when (character) {
            '\\' -> append("\\\\")
            '"' -> append("\\\"")
            '\b' -> append("\\b")
            '\u000C' -> append("\\f")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            else -> if (character < ' ') {
                append("\\u")
                append(character.code.toString(16).padStart(4, '0'))
            } else {
                append(character)
            }
        }
    }
}
