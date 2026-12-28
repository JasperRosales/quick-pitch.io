package io.quickpitch.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.quickpitch.core.Http
import kotlin.time.Duration.Companion.hours
import kotlin.time.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/** A newer version, and where this device's file is. */
data class Release(val version: String, val url: String, val bytes: Long, val sha256: String?)

enum class Stage { Resting, Checking, Loading, Ready }

/** Finds newer versions on GitHub and moves to them with one tap, plus the confirmation the system asks for. */
class Updates(
    private val http: Http,
    private val updater: Updater?,
    private val scope: CoroutineScope,
    private val free: () -> Boolean,
) {
    /** This copy's own version. Null if it isn't the app's job to update it. */
    val version: String? get() = updater?.version
    val installs: Boolean get() = updater?.installs == true
    val beta: Boolean get() = updater?.beta == true

    var release by mutableStateOf<Release?>(null)
        private set
    var stage by mutableStateOf(Stage.Resting)
        private set
    var progress by mutableFloatStateOf(0f)
        private set
    var note by mutableStateOf<String?>(null)
        private set
    var hidden by mutableStateOf(false)
        private set

    private var busy = false
    private var checked: TimeSource.Monotonic.ValueTimeMark? = null

    /** Looks by itself now and then, and whenever it's [asked]. It only reports back if it was asked. */
    fun check(asked: Boolean) {
        val updater = updater ?: return
        if (busy || stage != Stage.Resting || !asked && checked?.let { it.elapsedNow() < 6.hours } == true) return
        busy = true
        if (asked) {
            stage = Stage.Checking
            note = null
        }
        scope.launch {
            try {
                val latest = latest(updater)
                checked = TimeSource.Monotonic.markNow()
                if (stage == Stage.Loading || stage == Stage.Ready) return@launch
                if (latest != null && isNewer(latest.version, updater.version)) {
                    if (latest.version != release?.version) hidden = false
                    release = latest
                } else if (asked) note = "You have the newest version."
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                if (asked) note = "Couldn't check for updates. Check your connection and try again."
            } finally {
                busy = false
                if (stage == Stage.Checking) stage = Stage.Resting
            }
        }
    }

    fun update() {
        val updater = updater ?: return
        val release = release ?: return
        if (stage == Stage.Ready) return install(updater)
        if (stage != Stage.Resting) return
        stage = Stage.Loading
        progress = 0f
        note = null
        scope.launch {
            note = updater.download(release) { progress = it }
            stage = if (note == null) Stage.Ready else Stage.Resting
            if (note == null && free()) install(updater)
        }
    }

    fun hide() { hidden = true }

    private fun install(updater: Updater) {
        if (runCatching { updater.install() }.isSuccess) return
        stage = Stage.Resting
        note = "The installer didn't open."
    }

    private suspend fun latest(updater: Updater): Release? {
        // GitHub never calls a beta the latest release, so that one has to be picked from the list, which has the newest first.
        val reply = http.send(if (updater.beta) "$RELEASES?per_page=30" else "$RELEASES/latest", mapOf("Accept" to "application/vnd.github+json"), null)
        check(reply.status == 200) { "GitHub answered ${reply.status}" }
        val answer = Json.parseToJsonElement(reply.body)
        fun file(release: JsonObject) = release.getValue("assets").jsonArray.map { it.jsonObject }.firstOrNull { it["name"]?.jsonPrimitive?.contentOrNull == updater.file }
        // A release without this device's file has nothing to offer it.
        val body = if (updater.beta) answer.jsonArray.map { it.jsonObject }.firstOrNull { file(it) != null } ?: return null else answer.jsonObject
        val asset = file(body) ?: return null
        return Release(
            version = body.getValue("tag_name").jsonPrimitive.content.removePrefix("v"),
            url = asset.getValue("browser_download_url").jsonPrimitive.content,
            bytes = asset["size"]?.jsonPrimitive?.longOrNull ?: 0,
            sha256 = asset["digest"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:"),
        )
    }

    companion object {
        const val PAGE = "https://quick-pitch-io.netlify.app/#get"
        private const val RELEASES = "https://api.github.com/repos/JasperRosales/quick-pitch.io/releases"

        internal fun isNewer(version: String, than: String): Boolean {
            val a = version.split('.').map { it.toIntOrNull() ?: 0 }
            val b = than.split('.').map { it.toIntOrNull() ?: 0 }
            for (i in 0 until maxOf(a.size, b.size)) {
                val difference = a.getOrElse(i) { 0 } - b.getOrElse(i) { 0 }
                if (difference != 0) return difference > 0
            }
            return false
        }
    }
}
