package com.konjed.ray.ui

import com.konjed.ray.core.Core
import com.konjed.ray.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class Running { None, Speed, Latency }

/** What the server test popup shows. */
data class TestState(
    val serverId: String = "",
    val running: Running = Running.None,
    /** true while the upload half of the speed test runs. */
    val uploading: Boolean = false,
    val down: Long? = null,
    val up: Long? = null,
    val downLine: List<Long> = emptyList(),
    val upLine: List<Long> = emptyList(),
    val ping: Long? = null,
    val used: Long = 0,
    val latency: Latency = Latency(),
    val count: Int = 10,
    val speedError: String? = null,
    val latencyError: String? = null,
)

/** Runs one speed or latency test at a time. */
class ServerTester(private val scope: CoroutineScope, private val explain: (Throwable) -> String) {
    private val _state = MutableStateFlow(TestState())
    val state = _state.asStateFlow()
    private var job: Job? = null
    @Volatile private var session: Core.TestSession? = null

    fun open(p: Profile) {
        stop()
        val last = Repository.speeds.value[p.id]
        _state.value = TestState(serverId = p.id, down = last?.down, up = last?.up, count = _state.value.count)
    }

    /** Shows a made-up state, for the screenshots. */
    fun preview(s: TestState) { _state.value = s }

    fun setCount(n: Int) = _state.update { it.copy(count = n) }

    fun stop() {
        job?.cancel()
        job = null
        val s = session
        session = null
        if (s != null) Thread { runCatching { s.close() } }.start()
        _state.update { it.copy(running = Running.None) }
    }

    private fun run(p: Profile, kind: Running, fail: (TestState, String) -> TestState, test: suspend (Core.TestSession) -> Unit) {
        stop()
        job = scope.launch {
            var mine: Core.TestSession? = null
            try {
                withContext(Dispatchers.IO) {
                    val s = Repository.settings
                    val config = Repository.runtimeConfig(p, s.copy(routingEnabled = false))
                    // opening can't be interrupted, so keep hold of the result even if Stop was tapped meanwhile
                    withContext(NonCancellable) { mine = Core.openTest(config) }
                    ensureActive()
                    session = mine
                    test(mine!!)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ensureActive()
                _state.update { fail(it, if (e.message.orEmpty().let { m -> "deadline" in m || "imeout" in m }) t("Timed out")
                    else if (kind == Running.Speed && refused(e)) t("Cloudflare refused the speed test through this server. Try again in a few minutes.")
                    else explain(e)) }
            } finally {
                withContext(NonCancellable + Dispatchers.IO) { runCatching { mine?.close() } }
            }
            _state.update { it.copy(running = Running.None) }
        }
        _state.update { it.copy(running = kind) }
    }

    fun speed(p: Profile) {
        _state.update { it.copy(down = null, up = null, downLine = emptyList(), upLine = emptyList(), ping = null, used = 0, uploading = false, speedError = null) }
        run(p, Running.Speed, { s, e -> s.copy(speedError = e) }) { s ->
            s.ping(SPEED_PING_URL)
            val ping = s.ping(SPEED_PING_URL)
            _state.update { it.copy(ping = ping) }
            val down = transfer(s, 0, skip = 0, { st, v -> st.copy(downLine = st.downLine + v, down = v) }) { orSmaller(SPEED_DOWN_BYTES, SPEED_DOWN_SMALL) { s.download(speedDownUrl(it)) } }
            _state.update { it.copy(down = down, uploading = true) }
            Repository.setSpeeds(p.id, Speeds(down, null))
            val up = transfer(s, _state.value.used, skip = 2, { st, v -> st.copy(upLine = st.upLine + v, up = v) }) { orSmaller(SPEED_UP_BYTES, SPEED_UP_SMALL) { s.upload(SPEED_UP_URL, it) } }
            _state.update { it.copy(up = up) }
            Repository.setSpeeds(p.id, Speeds(down, up))
        }
    }

    private fun refused(e: Throwable) = e.message.orEmpty().let { "status 403" in it || "status 429" in it }

    /** Cloudflare sometimes refuses a big transfer; then the small one is tried, once. */
    private fun orSmaller(big: Long, small: Long, move: (Long) -> Long): Long = try {
        move(big)
    } catch (e: Exception) {
        if (refused(e)) move(small) else throw e
    }

    /**
     * Runs [block] while reading how fast bytes move, four times a second, averaged over the last second.
     * [skip] leaves out the first readings: an upload fills the phone's own buffers first, which isn't real speed.
     */
    private suspend fun transfer(s: Core.TestSession, usedBefore: Long, skip: Int, show: (TestState, Long) -> TestState, block: () -> Long): Long = coroutineScope {
        val result = async(Dispatchers.IO) { runCatching(block) }
        val seen = ArrayDeque(listOf(System.nanoTime() to 0L))
        var moving = 0
        while (!result.isCompleted) {
            withTimeoutOrNull(250) { result.join() }
            val now = System.nanoTime()
            // the byte count starts again from 0 when the transfer begins
            val total = s.bytes
            if (result.isCompleted) {
                _state.update { it.copy(used = usedBefore + total) }
                break
            }
            if (total < seen.last().second) seen.clear()
            if (total > 0) moving++
            seen.addLast(now to total)
            if (moving <= skip) {
                // still filling buffers: start measuring from here
                while (seen.size > 1) seen.removeFirst()
                continue
            }
            while (seen.size > 5) seen.removeFirst()
            val (at, from) = seen.first()
            if (now > at) _state.update { show(it, (total - from) * 8_000_000_000L / (now - at)).copy(used = usedBefore + total) }
        }
        result.await().getOrThrow()
    }

    fun latency(p: Profile, url: String) {
        _state.update { it.copy(latency = Latency(), latencyError = null) }
        run(p, Running.Latency, { s, e -> s.copy(latencyError = e) }) { s ->
            // one request that isn't counted, so connecting doesn't inflate the average
            s.ping(url)
            repeat(_state.value.count) {
                currentCoroutineContext().ensureActive()
                val ms = runCatching { s.ping(url) }.getOrNull()
                currentCoroutineContext().ensureActive()
                _state.update { it.copy(latency = Latency(it.latency.results + ms)) }
            }
            _state.value.latency.average?.let { Repository.setDelay(p.id, it) }
        }
    }
}
