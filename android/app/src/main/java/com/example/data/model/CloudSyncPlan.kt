package com.example.data.model

/** Never overwrite a divergent local or cloud library automatically. */
object CloudSyncPlan {
    enum class Action { ACK, UPLOAD, DOWNLOAD, CONFLICT }
    fun decide(remoteRevision: Long, remoteDigest: String, localDigest: String,
        baselineRevision: Long?, baselineLocal: String?, baselineRemote: String?, pristine: Boolean,
        legacySameWriter: Boolean): Action {
        if (remoteRevision == 0L) return if (baselineRevision == null) Action.UPLOAD else Action.CONFLICT
        if (remoteDigest == localDigest) return Action.ACK
        if (baselineRevision == null) return when {
            pristine -> Action.DOWNLOAD
            legacySameWriter -> Action.UPLOAD
            else -> Action.CONFLICT
        }
        if (remoteRevision < baselineRevision) return Action.CONFLICT
        val localChanged = localDigest != baselineLocal
        val remoteChanged = remoteRevision != baselineRevision || remoteDigest != baselineRemote
        return when {
            !localChanged && !remoteChanged -> Action.ACK
            localChanged && !remoteChanged -> Action.UPLOAD
            !localChanged && remoteChanged -> Action.DOWNLOAD
            else -> Action.CONFLICT
        }
    }
}
