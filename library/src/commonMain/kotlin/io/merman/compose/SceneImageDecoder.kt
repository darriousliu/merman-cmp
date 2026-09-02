package io.merman.compose

import androidx.compose.ui.graphics.ImageBitmap
import io.merman.scene.MermanScene
import kotlin.io.encoding.Base64

/** Decodes one encoded raster (PNG, JPEG, GIF, or WebP) with the platform image codec. */
internal expect fun decodeSceneImageBitmap(bytes: ByteArray): ImageBitmap?

/**
 * Decodes every image resource of [scene] once so a canvas can draw `drawImage` commands by id.
 * Resources the platform cannot decode are skipped; their commands draw nothing.
 */
internal fun decodeSceneImages(scene: MermanScene): Map<String, ImageBitmap> =
    scene.resources.images.mapNotNull { resource ->
        val bytes = runCatching { Base64.decode(resource.dataBase64) }.getOrNull()
            ?: return@mapNotNull null
        val bitmap = runCatching { decodeSceneImageBitmap(bytes) }.getOrNull()
            ?: return@mapNotNull null
        resource.id to bitmap
    }.toMap()
