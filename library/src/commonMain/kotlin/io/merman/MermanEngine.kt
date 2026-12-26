package io.merman

/** Reusable engine with immutable constructor-owned services (such as host text measurement). */
expect class MermanEngine(
    optionsJson: String? = null,
    services: MermanEngineServices? = null,
) : AutoCloseable {
    fun execute(
        operationId: String,
        source: String,
        optionsJson: String? = null,
        uri: String? = null,
    ): MermanOperationResult

    fun execute(
        operationId: String,
        source: String,
        control: MermanOperationControl,
        optionsJson: String? = null,
        uri: String? = null,
    ): MermanOperationResult

    fun drawListJson(source: String, optionsJson: String? = null): String
    fun drawListBinary(source: String, optionsJson: String? = null): ByteArray
    fun renderSvg(source: String, optionsJson: String? = null): String
    fun parseJson(source: String, optionsJson: String? = null): String
    fun layoutJson(source: String, optionsJson: String? = null): String
    fun edgeGeometryJson(source: String, optionsJson: String? = null): String
    fun svgPlanJson(source: String, optionsJson: String? = null): String
    fun exportThemePresetJson(presetId: String): String
    fun resolveThemeJson(requestJson: String): String

    override fun close()
}
