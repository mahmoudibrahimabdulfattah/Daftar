package com.mk.daftar.core.cloud.automatic

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The automatic-backup queue in a private directory that Android never backs up or transfers (the app's no-backup
 * area). Every write goes to a temporary file, is synced, and replaces the target with one rename.
 */
internal class FileAutomaticBackupStorage(private val directory: File) : AutomaticBackupStorage {

    override suspend fun readState(): String? = read(STATE)?.decodeToString()

    override suspend fun writeState(text: String): Boolean = write(STATE, text.encodeToByteArray())

    override suspend fun readFile(kind: StagedKind): ByteArray? = read(name(kind))

    override suspend fun writeFile(kind: StagedKind, bytes: ByteArray): Boolean = write(name(kind), bytes)

    override suspend fun deleteFile(kind: StagedKind) {
        withContext(Dispatchers.IO) { File(directory, name(kind)).delete() }
    }

    override suspend fun moveFile(from: StagedKind, to: StagedKind): Boolean = withContext(Dispatchers.IO) {
        File(directory, name(from)).renameTo(File(directory, name(to)))
    }

    override suspend fun clear() {
        withContext(Dispatchers.IO) { directory.listFiles()?.forEach { if (it.name != ERASE_PENDING) it.delete() } }
    }

    override suspend fun erasePending(): Boolean = withContext(Dispatchers.IO) {
        File(directory, ERASE_PENDING).exists()
    }

    override suspend fun setErasePending(pending: Boolean) {
        withContext(Dispatchers.IO) {
            val marker = File(directory, ERASE_PENDING)
            if (pending) {
                directory.mkdirs()
                marker.createNewFile()
            } else {
                marker.delete()
            }
        }
    }

    private suspend fun read(name: String): ByteArray? = withContext(Dispatchers.IO) {
        val file = File(directory, name)
        try {
            if (file.isFile) file.readBytes() else null
        } catch (failure: IOException) {
            null
        }
    }

    private suspend fun write(name: String, bytes: ByteArray): Boolean = withContext(Dispatchers.IO) {
        try {
            directory.mkdirs()
            val temporary = File(directory, "$name.tmp")
            FileOutputStream(temporary).use { output ->
                output.write(bytes)
                output.fd.sync()
            }
            temporary.renameTo(File(directory, name))
        } catch (failure: IOException) {
            false
        }
    }

    private fun name(kind: StagedKind): String = when (kind) {
        StagedKind.STAGED -> "staged.dftar"
        StagedKind.INFLIGHT -> "inflight.dftar"
    }

    private companion object {
        const val STATE = "state.txt"
        const val ERASE_PENDING = "erase.pending"
    }
}
