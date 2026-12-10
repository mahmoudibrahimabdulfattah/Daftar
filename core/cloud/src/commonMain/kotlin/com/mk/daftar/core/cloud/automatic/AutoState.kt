package com.mk.daftar.core.cloud.automatic

/** Why uploads are held until someone acts. Time-based waits are [AutoState.nextAttemptAtMillis], not a pause. */
enum class AutoPause {
    /** Another device replaced or deleted the automatic copy. Resumes on [com.mk.daftar.core.domain.cloud.AutomaticBackup.takeOver]. */
    OTHER_WRITER,

    /** The last file was above the cloud limit. Cleared by the next change. */
    OVERSIZE,

    /** The account was signed out elsewhere or refused. Cleared when the same account signs in again. */
    SIGN_IN,
}

/** The last transient trouble, shown next to the last upload time. */
enum class AutoNotice { NONE, OFFLINE, QUOTA, FAILED }

/** A prepared ciphertext file. It never carries record contents. */
data class StagedMeta(
    val backupId: String,
    val enrollmentId: String,
    /** The change revision whose snapshot this file holds. */
    val revision: Long,
    val sha256: String,
    val size: Int,
    /** The snapshot had no records. Such a file can never take over another device's automatic copy. */
    val empty: Boolean,
    /** Keyed digest of the snapshot this file holds, see [AutoState.ackedDigest]. */
    val contentDigest: String = "",
) {
    companion object
}

/**
 * Everything automatic backup keeps between runs, in no-backup private storage. Changes are counted by [changeRevision];
 * a successful upload acknowledges the revision its file held, so only later changes stay pending.
 */
data class AutoState(
    val uid: String,
    val enrollmentId: String,
    val changeRevision: Long,
    val ackedRevision: Long = 0,
    val firstPendingAtMillis: Long? = null,
    val lastChangeAtMillis: Long? = null,
    /** The automatic copy this device last wrote. Every write compares against it. */
    val ackedBackupId: String? = null,
    val ackedAtMillis: Long? = null,
    /**
     * The keyed digest of the vault content the last acknowledged upload held. After a crash between a data commit and
     * the persisted change counter, the next unlock compares the vault against it and marks the lost change pending.
     */
    val ackedDigest: String? = null,
    /** This device may replace whatever automatic copy exists. Set by an explicit choice, cleared by the first upload. */
    val takeover: Boolean = false,
    val staged: StagedMeta? = null,
    /** A file whose upload ended without an answer. It is retried, with its own id, before anything newer is sent. */
    val inflight: StagedMeta? = null,
    val lastDispatchAtMillis: Long? = null,
    val attempts: Int = 0,
    val nextAttemptAtMillis: Long? = null,
    val notice: AutoNotice = AutoNotice.NONE,
    val pause: AutoPause? = null,
) {
    /** Changes exist that the last acknowledged upload does not hold. */
    val changesPending: Boolean
        get() = changeRevision > ackedRevision

    /** Text form, one `key=value` line each. Values never contain a line break. */
    fun encode(): String = buildString {
        put("v", "1")
        put("uid", uid)
        put("enrollment", enrollmentId)
        put("revision", changeRevision.toString())
        put("acked", ackedRevision.toString())
        firstPendingAtMillis?.let { put("firstPending", it.toString()) }
        lastChangeAtMillis?.let { put("lastChange", it.toString()) }
        ackedBackupId?.let { put("ackedId", it) }
        ackedAtMillis?.let { put("ackedAt", it.toString()) }
        ackedDigest?.let { put("ackedDigest", it) }
        if (takeover) put("takeover", "1")
        staged?.let { put("staged", it.encode()) }
        inflight?.let { put("inflight", it.encode()) }
        lastDispatchAtMillis?.let { put("dispatch", it.toString()) }
        put("attempts", attempts.toString())
        nextAttemptAtMillis?.let { put("next", it.toString()) }
        put("notice", notice.name)
        pause?.let { put("pause", it.name) }
    }

    companion object {
        /** Parses [text], or returns null when it is not a state this version wrote. */
        fun decode(text: String): AutoState? {
            val fields = text.lineSequence().filter { it.isNotEmpty() }.mapNotNull { line ->
                val at = line.indexOf('=')
                if (at <= 0) null else line.substring(0, at) to line.substring(at + 1)
            }.toMap()
            if (fields["v"] != "1") return null
            return try {
                AutoState(
                    uid = fields["uid"] ?: return null,
                    enrollmentId = fields["enrollment"] ?: return null,
                    changeRevision = fields["revision"]?.toLong() ?: return null,
                    ackedRevision = fields["acked"]?.toLong() ?: return null,
                    firstPendingAtMillis = fields["firstPending"]?.toLong(),
                    lastChangeAtMillis = fields["lastChange"]?.toLong(),
                    ackedBackupId = fields["ackedId"],
                    ackedAtMillis = fields["ackedAt"]?.toLong(),
                    ackedDigest = fields["ackedDigest"],
                    takeover = fields["takeover"] == "1",
                    staged = fields["staged"]?.let { StagedMeta.decode(it) ?: return null },
                    inflight = fields["inflight"]?.let { StagedMeta.decode(it) ?: return null },
                    lastDispatchAtMillis = fields["dispatch"]?.toLong(),
                    attempts = fields["attempts"]?.toInt() ?: 0,
                    nextAttemptAtMillis = fields["next"]?.toLong(),
                    notice = fields["notice"]?.let { AutoNotice.valueOf(it) } ?: AutoNotice.NONE,
                    pause = fields["pause"]?.let { AutoPause.valueOf(it) },
                )
            } catch (failure: IllegalArgumentException) {
                null
            }
        }
    }
}

private fun StringBuilder.put(key: String, value: String) {
    append(key).append('=').append(value).append('\n')
}

private fun StagedMeta.encode(): String =
    listOf(backupId, enrollmentId, revision, sha256, size, if (empty) 1 else 0, contentDigest)
        .joinToString(",")

private fun StagedMeta.Companion.decode(text: String): StagedMeta? {
    val parts = text.split(',')
    if (parts.size != 7) return null
    return try {
        StagedMeta(parts[0], parts[1], parts[2].toLong(), parts[3], parts[4].toInt(), parts[5] == "1", parts[6])
    } catch (failure: NumberFormatException) {
        null
    }
}
