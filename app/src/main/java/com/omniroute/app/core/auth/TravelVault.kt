package com.omniroute.app.core.auth

import android.content.Context
import android.util.AtomicFile
import com.google.gson.Gson
import com.omniroute.app.core.network.dto.TripPlanDto
import java.io.File
import java.util.UUID

/** Always accessed on an IO dispatcher. Never substitute this copy for a server read during sync. */
class TravelVault(context: Context) {
    private val directory = File(context.noBackupFilesDir, "travel")
    private val cipher = TokenCipher()
    private val gson = Gson()

    private fun file(owner: String, key: String): AtomicFile {
        require(owner.isNotBlank())
        val name = UUID.nameUUIDFromBytes((owner + "\u0000" + key).toByteArray())
        return AtomicFile(File(directory, name.toString()))
    }

    fun read(owner: String, key: String): String? = synchronized(lock) {
        runCatching { cipher.decrypt(file(owner, key).readFully().decodeToString()) }.getOrNull()
    }

    fun write(owner: String, key: String, value: String) = synchronized(lock) {
        val target = file(owner, key)
        directory.mkdirs()
        val bytes = cipher.encrypt(value).toByteArray()
        val stream = target.startWrite()
        try {
            stream.write(bytes)
            target.finishWrite(stream)
        } catch (e: Exception) {
            target.failWrite(stream)
            throw e
        }
    }

    fun rememberTrips(owner: String?, trips: List<TripPlanDto>?) {
        if (owner.isNullOrBlank() || trips == null) return
        // Failed local caching must never turn a successful API response into an error.
        runCatching {
            val list = trips.filter { !it.id.isNullOrBlank() && (it.userId.isNullOrBlank() || it.userId == owner) }
            write(owner, "routes", gson.toJson(list))
        }
    }

    fun trips(owner: String): List<TripPlanDto> = runCatching {
        gson.fromJson(read(owner, "routes"), Array<TripPlanDto>::class.java)?.toList().orEmpty()
    }.getOrDefault(emptyList())

    private companion object { val lock = Any() }
}
