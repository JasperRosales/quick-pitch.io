@file:OptIn(BetaInteropApi::class, ExperimentalForeignApi::class)

package io.quickpitch.app

import io.quickpitch.core.Store
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.writeToFile
import platform.posix.memcpy

/** The app's own folder. Like on Android, it is left out of the phone's cloud backup. */
class FolderStore : Store {
    private val files get() = NSFileManager.defaultManager
    private val root = NSSearchPathForDirectoriesInDomains(NSApplicationSupportDirectory, NSUserDomainMask, true).first() as String + "/QuickPitch"

    init {
        makeFolder(root)
        NSURL.fileURLWithPath(root).setResourceValue(true, NSURLIsExcludedFromBackupKey, null)
    }

    fun path(key: String) = "$root/$key"

    /** The path for a file that is about to be written, with its folder in place. */
    fun newPath(key: String) = path(key).also { makeFolder(it.substringBeforeLast('/')) }

    override suspend fun list(folder: String): List<String> = withContext(Dispatchers.IO) {
        files.contentsOfDirectoryAtPath(path(folder), null).orEmpty().map { it as String }
    }

    override suspend fun read(key: String): ByteArray? = withContext(Dispatchers.IO) { NSData.dataWithContentsOfFile(path(key))?.toByteArray() }

    override suspend fun write(key: String, bytes: ByteArray) = withContext(Dispatchers.IO) {
        // Atomic, so a crash halfway never leaves a broken file.
        if (!bytes.toData().writeToFile(newPath(key), atomically = true)) throw IllegalStateException("Could not save $key")
    }

    override suspend fun delete(key: String) = withContext(Dispatchers.IO) { files.removeItemAtPath(path(key), null); Unit }

    private fun makeFolder(path: String) {
        files.createDirectoryAtPath(path, withIntermediateDirectories = true, attributes = null, error = null)
    }
}

fun NSData.toByteArray(): ByteArray = ByteArray(length.toInt()).also { out ->
    if (out.isNotEmpty()) out.usePinned { memcpy(it.addressOf(0), bytes, length) }
}

fun ByteArray.toData(): NSData = if (isEmpty()) NSData() else usePinned { NSData.create(bytes = it.addressOf(0), length = size.toULong()) }
