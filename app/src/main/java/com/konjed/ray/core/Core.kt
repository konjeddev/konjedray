package com.konjed.ray.core

import android.content.Context
import com.konjed.ray.go.libkray.Libkray
/** One place for everything that talks to Xray, which is built into the app (libkray, in-process). */
object Core {
    private lateinit var app: Context

    fun init(context: Context) {
        app = context.applicationContext
        runCatching { Libkray.initEnv(app.filesDir.absolutePath) }
    }

    val latestVersion: String by lazy { runCatching { Libkray.coreVersion() }.getOrDefault("?") }

    /** Screenshot tests only: there's no real core there. */
    internal var previewVersion: String? = null
    fun version() = previewVersion ?: latestVersion

    // ------------------------------------------------------------------ run

    // Keep only the active configuration in memory. Never persist a viewer copy.
    @Volatile private var runningConfig: Pair<String, String>? = null
    fun activeJson(id: String): String? = runningConfig?.takeIf { it.first == id }?.second

    @Synchronized
    fun start(config: String, profileId: String) {
        stop()
        val pinned = pinInsecure(config)
        Libkray.start(pinned)
        runningConfig = profileId to pinned
    }

    @Synchronized
    fun stop() {
        runningConfig = null
        runCatching { Libkray.stop() }
    }

    // ------------------------------------------------------------------ check & measure

    fun validRegex(pattern: String): Boolean = Libkray.validRegex(pattern)

    /** Turns "allowInsecure" into a pin of the certificate the server shows now (connects to it). */
    fun pinInsecure(config: String): String = Libkray.pinInsecure(config)

    /** Checks a config with the core. Returns "" when it's valid. */
    fun validate(config: String): String = runCatching { Libkray.validate(config) }.getOrElse { it.message ?: "invalid" }

    /** Response time of a server, using a temporary core (works while disconnected). */
    fun measureDelay(config: String, url: String): Long = Libkray.measureDelay(config, url)

    /** A client through one server for the speed and latency tests. Close it (also from another thread) to stop. */
    class TestSession(private val session: com.konjed.ray.go.libkray.Session) : java.io.Closeable {
        private val closed = java.util.concurrent.atomic.AtomicBoolean()
        val bytes: Long get() = session.bytes()
        fun ping(url: String): Long = session.ping(url)
        fun download(url: String): Long = session.download(url)
        fun upload(url: String, size: Long): Long = session.upload(url, size)
        override fun close() {
            if (closed.compareAndSet(false, true)) session.close()
        }
    }

    fun openTest(config: String): TestSession = TestSession(Libkray.openSession(config))

    /** Response time through the running tunnel. */
    fun measureRunning(url: String): Long = Libkray.measureRunning(url)

    /** Fetches a small page through the running tunnel. */
    fun fetchRunning(url: String): String = Libkray.fetchRunning(url)

    fun errorText(e: String): String = runCatching { Libkray.errorText(e) }.getOrDefault(e)
}
