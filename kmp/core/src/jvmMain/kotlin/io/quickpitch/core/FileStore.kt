package io.quickpitch.core

import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class FileStore(private val root: File) : Store {
    fun file(key: String) = File(root, key)

    override suspend fun list(folder: String): List<String> = withContext(Dispatchers.IO) { file(folder).list()?.toList().orEmpty() }

    override suspend fun read(key: String): ByteArray? = withContext(Dispatchers.IO) { file(key).takeIf { it.isFile }?.readBytes() }

    /** Written beside the target, then swapped in, so a crash halfway never leaves a broken file. */
    override suspend fun write(key: String, bytes: ByteArray) = withContext(Dispatchers.IO) {
        val target = file(key)
        target.parentFile?.mkdirs()
        val draft = File(target.path + ".tmp")
        draft.writeBytes(bytes)
        if (!draft.renameTo(target)) {
            // Windows won't rename over an existing file.
            target.delete()
            if (!draft.renameTo(target)) throw IOException("Could not save $key")
        }
    }

    override suspend fun delete(key: String) = withContext(Dispatchers.IO) { file(key).delete(); Unit }
}
