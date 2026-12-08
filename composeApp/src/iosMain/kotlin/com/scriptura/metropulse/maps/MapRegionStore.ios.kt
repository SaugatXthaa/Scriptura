package com.scriptura.metropulse.maps

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArrayOf
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.convert
import kotlinx.cinterop.free
import kotlinx.cinterop.get
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.nativeHeap
import kotlinx.cinterop.ptr
import kotlinx.cinterop.readBytes
import kotlinx.cinterop.refTo
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.UByteVar
import platform.Foundation.NSBundle
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSNumber
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUserDefaults
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.writeToFile
import platform.CoreCrypto.CC_SHA256
import platform.CoreCrypto.CC_SHA256_CTX
import platform.CoreCrypto.CC_SHA256_Final
import platform.CoreCrypto.CC_SHA256_Init
import platform.CoreCrypto.CC_SHA256_Update

/* iOS region store: Caches/map-regions/<id>/<artifact> + bundled assets
 * from the .app bundle (Web/ and Data/ folders packed by build-ipa.sh).
 * All reads go through NSData.create + toByteArray (no NSFileHandle stream
 * APIs — those cinterop symbols are version-fragile). */

@OptIn(ExperimentalForeignApi::class)
internal fun NSData.toByteArray(): ByteArray {
    val n = length.toInt()
    if (n <= 0) return ByteArray(0)
    val src = bytes ?: return ByteArray(n)
    return src.readBytes(n)
}

@OptIn(ExperimentalForeignApi::class)
internal fun ByteArray.toNSData(): NSData = memScoped {
    val ptr = allocArrayOf(this@toNSData)
    NSData.create(bytes = ptr, length = size.convert())
}

@OptIn(ExperimentalForeignApi::class)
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
            /* Three lookup strategies, most-explicit first. The plain
             * pathForResource(inDirectory:) call returned nil on at least one
             * re-signed install (v1.9.7 empty-map report), which silently
             * skipped the demo copy and left the map with no offline data.
             * The direct bundlePath join cannot fail to find a file that is
             * physically in the .app. The outcome is recorded for the
             * DIAGNOSTIC REPORT (mp_map_demo) so an on-device miss is
             * visible in the field instead of being a silent no-op. */
            val bundlePath = NSBundle.mainBundle.bundlePath.trimEnd('/')
            val direct = bundlePath + "/Data/" + DEMO_ID + "/map.pmtiles"
            val bundled = when {
                fm.fileExistsAtPath(direct) -> direct
                else -> NSBundle.mainBundle.pathForResource("map", ofType = "pmtiles", inDirectory = "Data/$DEMO_ID")
                    ?: NSBundle.mainBundle.pathForResource("map", ofType = "pmtiles", inDirectory = "Data/$DEMO_ID/")
            }
            if (bundled == null) {
                NSUserDefaults.standardUserDefaults.setObject("missing-in-bundle", "mp_map_demo")
                NSUserDefaults.standardUserDefaults.synchronize()
                return
            }
            val ok = fm.copyItemAtPath(bundled, target, error = null)
            NSUserDefaults.standardUserDefaults.setObject(
                if (ok) "copied" else "copy-failed", "mp_map_demo",
            )
            NSUserDefaults.standardUserDefaults.synchronize()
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
            /* append = existing bytes + new bytes, rewritten atomically
             * (avoids NSFileHandle streaming APIs) */
            val existing = if (NSFileManager.defaultManager.fileExistsAtPath(path)) {
                NSData.create(contentsOfFile = path)?.toByteArray() ?: ByteArray(0)
            } else ByteArray(0)
            val merged = ByteArray(existing.size + bytes.size)
            existing.copyInto(merged, 0)
            bytes.copyInto(merged, existing.size)
            merged.toNSData().writeToFile(path, atomically = true)
        }
    }

    actual fun partialBytes(regionId: String, artifact: String): Long {
        val path = regionDir(regionId)?.let { it + "/$artifact.part" } ?: return 0
        return runCatching {
            NSData.create(contentsOfFile = path)?.length?.toLong() ?: 0
        }.getOrDefault(0)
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
        NSData.create(contentsOfFile = path)?.toByteArray()
    }.getOrNull()

    /** Range read used by the map scheme handler (start..start+length). */
    internal fun readRegionRange(path: String, start: Long, length: Long): ByteArray? = runCatching {
        val all = NSData.create(contentsOfFile = path)?.toByteArray() ?: return null
        if (start < 0 || start >= all.size) return null
        val end = minOf(all.size.toLong(), start + length).toInt()
        all.copyOfRange(start.toInt(), end)
    }.getOrNull()

    private fun sha256OfFile(path: String): String? = runCatching {
        val all = NSData.create(contentsOfFile = path)?.toByteArray() ?: return null
        sha256Bytes(all)
    }.getOrNull()

    companion object {
        const val DEMO_ID = "liechtenstein"
    }
}

/* Single-pass SHA-256 over a fully materialized byte array (region artifacts
 * are tens of MB at most — one CC_SHA256_Update call is fine). */
@OptIn(ExperimentalForeignApi::class)
private fun sha256Bytes(bytes: ByteArray): String? = runCatching {
    memScoped {
        val ctx = alloc<CC_SHA256_CTX>()
        val digest = allocArray<UByteVar>(32)
        val out = ByteArray(32)
        bytes.usePinned { p ->
            CC_SHA256_Init(ctx.ptr)
            CC_SHA256_Update(ctx.ptr, p.addressOf(0), bytes.size.convert())
            CC_SHA256_Final(digest, ctx.ptr)
            for (i in 0 until 32) out[i] = digest[i].toByte()
        }
        buildString {
            for (i in 0 until 32) {
                val b = out[i].toInt() and 0xff
                append("0123456789abcdef"[b shr 4])
                append("0123456789abcdef"[b and 15])
            }
        }
    }
}.getOrNull()
