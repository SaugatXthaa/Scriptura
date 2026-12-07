package com.scriptura.metropulse.maps

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.free
import kotlinx.cinterop.memcpy
import kotlinx.cinterop.nativeHeap
import kotlinx.cinterop.ptr
import kotlinx.cinterop.refTo
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.UByteVar
import platform.Foundation.NSBundle
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileHandle
import platform.Foundation.NSNumber
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.fileHandleForReadingAtPath
import platform.Foundation.fileHandleForWritingAtPath
import platform.Foundation.readDataUpToLength
import platform.Foundation.seekToFileOffset
import platform.Foundation.seekToEndOfFile
import platform.Foundation.writeData
import platform.Foundation.writeToFile
import platform.Foundation.closeFile
import platform.CoreCrypto.CC_SHA256
import platform.CoreCrypto.CC_SHA256_CTX
import platform.CoreCrypto.CC_SHA256_Final
import platform.CoreCrypto.CC_SHA256_Init
import platform.CoreCrypto.CC_SHA256_Update

/* iOS region store: Caches/map-regions/<id>/<artifact> + bundled assets
 * from the .app bundle (Web/ and Data/ folders packed by build-ipa.sh). */

@OptIn(ExperimentalForeignApi::class)
internal fun NSData.toByteArray(): ByteArray {
    val n = length.toInt()
    val out = ByteArray(n)
    if (n > 0) {
        bytes?.let { src ->
            out.usePinned { dst -> memcpy(dst.addressOf(0), src, n.convert()) }
        }
    }
    return out
}

@OptIn(ExperimentalForeignApi::class)
internal fun ByteArray.toNSData(): NSData {
    val pinned = this.refTo(0)
    return NSData.create(bytes = pinned, length = size.convert())
}

actual class MapRegionStore actual constructor() {

    private fun documentsDir(): String? = runCatching {
        NSSearchPathForDirectoriesInDomains(NSCachesDirectory, NSUserDomainMask, true)
            .firstOrNull() as? String
    }.getOrNull()

    /* Regions live under Caches so the OS may reclaim them — the region
     * manager re-downloads on demand. Demo region is restored automatically. */
    private fun regionsRoot(): String? = documentsDir()?.let { it.trimEnd('/') + "/map-regions" }

    private fun regionDir(id: String): String? = regionsRoot()?.let { it + "/" + id }

    actual fun ensureBundledDemoRegion() {
        runCatching {
            val dir = regionDir(DEMO_ID) ?: return
            val target = dir + "/map"
            NSFileManager.defaultManager.createDirectoryAtPath(
                dir, withIntermediateDirectories = true, attributes = null, error = null,
            )
            val fm = NSFileManager.defaultManager
            if (fm.fileExistsAtPath(target)) return
            val bundled = NSBundle.mainBundle.pathForResource("map", ofType = "pmtiles", inDirectory = "Data/$DEMO_ID")
                ?: return
            fm.copyItemAtPath(bundled, target, error = null)
        }
    }

    actual fun installedRegions(): List<MapInstalledRegion> = runCatching {
        val root = regionsRoot() ?: return emptyList()
        val fm = NSFileManager.defaultManager
        val children = fm.contentsOfDirectoryAtPath(root, error = null) ?: return emptyList()
        children.mapNotNull { idC ->
            val id = idC as? String ?: return@mapNotNull null
            val dirContents = fm.contentsOfDirectoryAtPath(root + "/" + id, error = null)
            val artifacts = dirContents?.mapNotNull { it as? String }
                ?.filter { it.endsWith(".part").not() }
                ?: emptyList()
            MapInstalledRegion(id, artifacts)
        }
    }.getOrDefault(emptyList())

    actual fun hasArtifact(regionId: String, artifact: String): Boolean {
        val path = regionDir(regionId)?.let { it + "/" + artifact } ?: return false
        return NSFileManager.defaultManager.fileExistsAtPath(path)
    }

    actual fun appendPartial(regionId: String, artifact: String, bytes: ByteArray) {
        runCatching {
            val dir = regionDir(regionId) ?: return
            NSFileManager.defaultManager.createDirectoryAtPath(
                dir, withIntermediateDirectories = true, attributes = null, error = null,
            )
            val path = dir + "/$artifact.part"
            if (!NSFileManager.defaultManager.fileExistsAtPath(path)) {
                NSFileManager.defaultManager.createFileAtPath(path, contents = null, attributes = null)
            }
            val handle = NSFileHandle.fileHandleForWritingAtPath(path) ?: return
            handle.seekToEndOfFile()
            handle.writeData(bytes.toNSData())
            handle.closeFile()
        }
    }

    actual fun partialBytes(regionId: String, artifact: String): Long {
        val path = regionDir(regionId)?.let { it + "/$artifact.part" } ?: return 0
        val attrs = NSFileManager.defaultManager.attributesOfItemAtPath(path, error = null)
        return (attrs?.get("NSFileSize") as? NSNumber)?.longLongValue ?: 0
    }

    actual fun partialPath(regionId: String, artifact: String): String? =
        regionDir(regionId)?.let { it + "/$artifact.part" }

    actual fun commitPartial(regionId: String, artifact: String) {
        runCatching {
            val dir = regionDir(regionId) ?: return
            val partial = dir + "/$artifact.part"
            val final = dir + "/" + artifact
            val fm = NSFileManager.defaultManager
            if (fm.fileExistsAtPath(final)) fm.removeItemAtPath(final, error = null)
            fm.moveItemAtPath(partial, final, error = null)
        }
    }

    actual fun discardPartial(regionId: String, artifact: String) {
        runCatching {
            regionDir(regionId)?.let {
                NSFileManager.defaultManager.removeItemAtPath(it + "/$artifact.part", error = null)
            }
        }
    }

    actual fun deleteRegion(regionId: String) {
        runCatching {
            regionDir(regionId)?.let { NSFileManager.defaultManager.removeItemAtPath(it, error = null) }
        }
    }

    actual fun partialSha256(regionId: String, artifact: String): String? {
        val path = regionDir(regionId)?.let { it + "/$artifact.part" } ?: return null
        return sha256OfFile(path)
    }

    actual fun regionFilePath(regionId: String, artifact: String): String? {
        val path = regionDir(regionId)?.let { it + "/" + artifact } ?: return null
        return if (NSFileManager.defaultManager.fileExistsAtPath(path)) path else null
    }

    actual fun bundledAssetBytes(assetPath: String): ByteArray? = runCatching {
        val bundlePath = when {
            assetPath.startsWith("web/") -> assetPath.replaceFirst("web/", "Web/")
            assetPath.startsWith("glyphs/") -> assetPath.replaceFirst("glyphs/", "Glyphs/")
            else -> assetPath
        }
        val idx = bundlePath.lastIndexOf('/')
        if (idx <= 0) return null
        val dir = bundlePath.substring(0, idx)
        val nameExt = bundlePath.substring(idx + 1)
        val dot = nameExt.lastIndexOf('.')
        if (dot <= 0) return null
        val path = NSBundle.mainBundle.pathForResource(
            nameExt.substring(0, dot), ofType = nameExt.substring(dot + 1), inDirectory = dir,
        ) ?: return null
        NSData.dataWithContentsOfFile(path)?.toByteArray()
    }.getOrNull()

    /** Range read used by the map scheme handler. */
    internal fun readRegionRange(path: String, start: Long, length: Long): ByteArray? = runCatching {
        val handle = NSFileHandle.fileHandleForReadingAtPath(path) ?: return null
        handle.seekToFileOffset(start.convert())
        val data = handle.readDataUpToLength(length.convert(), error = null)
        handle.closeFile()
        data?.toByteArray()
    }.getOrNull()

    private fun sha256OfFile(path: String): String? = runCatching {
        val handle = NSFileHandle.fileHandleForReadingAtPath(path) ?: return null
        val ctx = nativeHeap.alloc<CC_SHA256_CTX>()
        val digest = nativeHeap.allocArray<UByteVar>(32)
        var result: String? = null
        try {
            CC_SHA256_Init(ctx.ptr)
            while (true) {
                val chunk = handle.readDataUpToLength(1uL shl 20, error = null) ?: break
                if (chunk.length == 0uL) break
                val bytesArr = chunk.toByteArray()
                if (bytesArr.isEmpty()) break
                bytesArr.usePinned { pinned ->
                    CC_SHA256_Update(ctx.ptr, pinned.addressOf(0), bytesArr.size.convert())
                }
                if (chunk.length < (1uL shl 20)) break
            }
            CC_SHA256_Final(digest, ctx.ptr)
            val sb = StringBuilder(64)
            for (i in 0 until 32) {
                val b = digest[i].toUByte().toInt()
                sb.append("0123456789abcdef"[b shr 4])
                sb.append("0123456789abcdef"[b and 15])
            }
            result = sb.toString()
        } finally {
            handle.closeFile()
            nativeHeap.free(ctx)
            nativeHeap.free(digest)
        }
        result
    }.getOrNull()

    companion object {
        const val DEMO_ID = "liechtenstein"
    }
}
