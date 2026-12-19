package com.example.data.local

/** New sync transport is JSON records plus immutable cover objects. ZIP exists only for old backups. */
sealed class CloudDocument {
    data class Records(val json: String) : CloudDocument()
    data class LegacyZip(val bytes: ByteArray) : CloudDocument()
}
