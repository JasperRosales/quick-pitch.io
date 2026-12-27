package io.quickpitch.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer

/**
 * Materials, past pitches and settings. Everything stays on the device, one small file per item.
 * Changes show at once and are then written, so a full disk never costs someone the pitch they just gave.
 */
class Library(private val store: Store) {
    private val _materials = MutableStateFlow<List<Material>>(emptyList())
    private val _sessions = MutableStateFlow<List<Session>>(emptyList())
    private val _settings = MutableStateFlow(Settings())

    /** Newest first. */
    val materials: StateFlow<List<Material>> = _materials.asStateFlow()
    val sessions: StateFlow<List<Session>> = _sessions.asStateFlow()
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    /** Two quick changes to one file would otherwise trip over each other's draft and lose both. */
    private val writing = Mutex()

    suspend fun load() {
        _settings.value = read(SETTINGS, Settings.serializer()) ?: Settings()
        _materials.value = readAll(MATERIALS, Material.serializer()).sortedByDescending { it.createdAt }
        _sessions.value = readAll(SESSIONS, Session.serializer()).sortedByDescending { it.createdAt }
        sweep()
    }

    /** Closing the app in the middle of a pitch leaves a recording with no pitch to delete it from. */
    private suspend fun sweep() {
        val kept = store.list(SESSIONS).mapTo(mutableSetOf()) { it.substringBefore('.') }
        for (file in store.list(AUDIO)) if (file.substringBefore('.') !in kept) store.delete("$AUDIO/$file")
    }

    suspend fun save(material: Material) {
        _materials.update { list -> (list.filter { it.id != material.id } + material).sortedByDescending { it.createdAt } }
        write("$MATERIALS/${material.id}.json", Material.serializer(), material)
    }

    suspend fun save(session: Session) {
        _sessions.update { list -> (list.filter { it.id != session.id } + session).sortedByDescending { it.createdAt } }
        write("$SESSIONS/${session.id}.json", Session.serializer(), session)
    }

    suspend fun save(settings: Settings) {
        _settings.value = settings
        write(SETTINGS, Settings.serializer(), settings)
    }

    suspend fun delete(material: Material) {
        _materials.update { list -> list.filter { it.id != material.id } }
        writing.withLock { store.delete("$MATERIALS/${material.id}.json") }
    }

    suspend fun delete(session: Session) {
        _sessions.update { list -> list.filter { it.id != session.id } }
        writing.withLock {
            store.delete("$SESSIONS/${session.id}.json")
            store.delete(audioKey(session.id))
        }
    }

    /** The attempt before [session] at the same topic, to show whether it got better. */
    fun previous(session: Session): Session? = _sessions.value
        .filter { it.createdAt < session.createdAt && it.take.modeId == session.take.modeId && it.take.topic == session.take.topic }
        .maxByOrNull { it.createdAt }

    private suspend fun <T> readAll(folder: String, serializer: KSerializer<T>): List<T> =
        store.list(folder).filter { it.endsWith(".json") }.mapNotNull { read("$folder/$it", serializer) }

    /** One unreadable file must not take the rest of the history with it. */
    private suspend fun <T> read(key: String, serializer: KSerializer<T>): T? =
        store.read(key)?.let { bytes -> withContext(Dispatchers.Default) { runCatching { json.decodeFromString(serializer, bytes.decodeToString()) }.getOrNull() } }

    private suspend fun <T> write(key: String, serializer: KSerializer<T>, value: T) = writing.withLock {
        store.write(key, withContext(Dispatchers.Default) { json.encodeToString(serializer, value).encodeToByteArray() })
    }

    companion object {
        private const val SETTINGS = "settings.json"
        private const val MATERIALS = "materials"
        private const val SESSIONS = "sessions"
        private const val AUDIO = "audio"
        fun audioKey(sessionId: String) = "$AUDIO/$sessionId.wav"
    }
}
