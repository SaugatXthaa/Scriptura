package com.scriptura.metropulse.maps

import android.content.Context
import com.scriptura.metropulse.AppContext
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

/* Android region store: filesDir/map-regions/<id>/<artifact> +
 * bundled assets from the "map-assets" source dir (web/, glyphs/, data/). */

actual class MapRegionStore actual constructor() {

    private val regionsDir: File
        get() = File(AppContext.get().filesDir, "map-regions")

    actual fun ensureBundledDemoRegion() {
        runCatching {
            val demoDir = File(regionsDir, DEMO_ID)
            val target = File(demoDir, "map")
            if (target.exists() && target.length() > 0) return
            demoDir.mkdirs()
            val ctx = AppContext.get()
            ctx.assets.open("data/$DEMO_ID/map.pmtiles").use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            }
        }
    }

    actual fun installedRegions(): List<MapInstalledRegion> = runCatching {
        val dir = regionsDir
        if (!dir.exists()) return emptyList()
        dir.listFiles { f -> f.isDirectory }
            ?.map { d ->
                MapInstalledRegion(
                    d.name,
                    d.listFiles()?.filter { it.isFile && it.length() > 0 }
                        ?.map { it.name } ?: emptyList(),
                )
            }
            ?: emptyList()
    }.getOrDefault(emptyList())

    actual fun hasArtifact(regionId: String, artifact: String): Boolean =
        File(File(regionsDir, regionId), artifact).takeIf { it.isFile }?.length() ?: 0 > 0

    actual fun appendPartial(regionId: String, artifact: String, bytes: ByteArray) {
        runCatching {
            val dir = File(regionsDir, regionId).apply { mkdirs() }
            File(dir, "$artifact.part").let { f ->
                f.appendBytes(bytes)
            }
        }
    }

    actual fun partialBytes(regionId: String, artifact: String): Long =
        File(File(regionsDir, regionId), "$artifact.part").takeIf { it.isFile }?.length() ?: 0

    actual fun partialPath(regionId: String, artifact: String): String? =
        File(File(regionsDir, regionId), "$artifact.part").absolutePath

    actual fun commitPartial(regionId: String, artifact: String) {
        runCatching {
            val dir = File(regionsDir, regionId)
            val partial = File(dir, "$artifact.part")
            if (partial.exists()) partial.renameTo(File(dir, artifact))
        }
    }

    actual fun discardPartial(regionId: String, artifact: String) {
        runCatching { File(File(regionsDir, regionId), "$artifact.part").delete() }
    }

    actual fun deleteRegion(regionId: String) {
        runCatching { File(regionsDir, regionId).deleteRecursively() }
    }

    actual fun partialSha256(regionId: String, artifact: String): String? =
        sha256Of(File(File(regionsDir, regionId), "$artifact.part"))

    actual fun regionFilePath(regionId: String, artifact: String): String? {
        val f = File(File(regionsDir, regionId), artifact)
        return if (f.isFile && f.length() > 0) f.absolutePath else null
    }

    actual fun bundledAssetBytes(assetPath: String): ByteArray? = runCatching {
        val ctx = AppContext.get()
        ctx.assets.open(assetPath).use { it.readBytes() }
    }.getOrNull()

    /** Random-access stream for the interceptor (Range requests on tiles). */
    fun openRegionFile(path: String): FileInputStream? = runCatching {
        FileInputStream(File(path))
    }.getOrNull()

    private fun sha256Of(file: File): String? = runCatching {
        if (!file.isFile) return null
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buf = ByteArray(1 shl 20)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                digest.update(buf, 0, n)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    }.getOrNull()

    companion object {
        const val DEMO_ID = "liechtenstein"
    }
}
