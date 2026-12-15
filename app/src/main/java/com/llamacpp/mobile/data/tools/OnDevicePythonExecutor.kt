package com.llamacpp.mobile.data.tools

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Message
import android.os.Messenger
import android.os.Process
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/** Runs Python code and returns formatted output. Abstracted so JVM tests can run without ART. */
interface PythonExecutor {
    suspend fun execute(code: String, timeoutMs: Long = PythonRunnerService.DEFAULT_TIMEOUT_MS): String
    suspend fun runtimeInfo(): Result<String>
}

/**
 * Executes Python in [PythonRunnerService] (`android:process=":python"`).
 *
 * Enforces a hard wall-clock deadline on top of Python's internal watchdog: if a script
 * hangs in native C code, gets cancelled by the user, or runs out of memory, only the
 * isolated `:python` process is killed while the main app continues uninterrupted.
 */
class OnDevicePythonExecutor(context: Context) : PythonExecutor {

    private val appContext = context.applicationContext
    private val mutex = Mutex()
    private val nextRequestId = AtomicInteger(1)
    private val pending = ConcurrentHashMap<Int, CompletableDeferred<Bundle>>()

    private val replyThread = HandlerThread("python-reply").apply { start() }
    private val replyMessenger = Messenger(
        Handler(replyThread.looper) { msg ->
            val deferred = pending.remove(msg.arg1)
            if (deferred != null) {
                val bundle = Bundle(msg.data)
                val pid = bundle.getInt(PythonRunnerService.KEY_PID, 0)
                if (pid > 0) remotePid = pid
                deferred.complete(bundle)
            }
            true
        },
    )

    @Volatile
    private var serviceMessenger: Messenger? = null

    @Volatile
    private var connection: ServiceConnection? = null

    @Volatile
    private var remotePid: Int = 0

    @Volatile
    private var warmedUp: Boolean = false

    override suspend fun execute(code: String, timeoutMs: Long): String = mutex.withLock {
        val hardLimit = if (warmedUp) timeoutMs + HARD_GRACE_MS else maxOf(timeoutMs + HARD_GRACE_MS, STARTUP_TIMEOUT_MS)
        val result = sendWithHardLimit(
            what = PythonRunnerService.WHAT_EXECUTE,
            payload = Bundle().apply {
                putString(PythonRunnerService.KEY_CODE, code)
                putLong(PythonRunnerService.KEY_TIMEOUT_MS, timeoutMs)
            },
            hardTimeoutMs = hardLimit,
            reportedTimeoutSec = (timeoutMs / 1_000L).coerceAtLeast(1L),
        )
        result.fold(
            onSuccess = { bundle ->
                warmedUp = true
                val error = bundle.getString(PythonRunnerService.KEY_ERROR)
                if (!error.isNullOrBlank()) {
                    "Python error: $error"
                } else {
                    bundle.getString(PythonRunnerService.KEY_OUTPUT).orEmpty().ifBlank { "(ran with no output)" }
                }
            },
            onFailure = { err -> err.message ?: "Python execution failed." },
        )
    }

    override suspend fun runtimeInfo(): Result<String> = mutex.withLock {
        sendWithHardLimit(
            what = PythonRunnerService.WHAT_VERSION,
            payload = Bundle(),
            hardTimeoutMs = STARTUP_TIMEOUT_MS,
            reportedTimeoutSec = STARTUP_TIMEOUT_MS / 1_000L,
        ).mapCatching { bundle ->
            warmedUp = true
            val error = bundle.getString(PythonRunnerService.KEY_ERROR)
            if (!error.isNullOrBlank()) error(error)
            val version = bundle.getString(PythonRunnerService.KEY_VERSION).orEmpty()
            "On-device CPython ${version.ifBlank { "ready" }}"
        }
    }

    private suspend fun sendWithHardLimit(
        what: Int,
        payload: Bundle,
        hardTimeoutMs: Long,
        reportedTimeoutSec: Long,
    ): Result<Bundle> {
        val remote = ensureConnected() ?: return Result.failure(
            IllegalStateException("Could not start the on-device Python service."),
        )
        val id = nextRequestId.getAndIncrement()
        val deferred = CompletableDeferred<Bundle>()
        pending[id] = deferred

        val msg = Message.obtain(null, what, id, 0).apply {
            data = payload
            replyTo = replyMessenger
        }

        try {
            remote.send(msg)
        } catch (t: Throwable) {
            pending.remove(id)
            resetConnection(killProcess = false)
            return Result.failure(IllegalStateException("Python service disconnected: ${t.message}"))
        }

        return try {
            val reply = withTimeoutOrNull(hardTimeoutMs) { deferred.await() }
            if (reply == null) {
                pending.remove(id)
                resetConnection(killProcess = true)
                Result.failure(IllegalStateException("Python execution timed out after ${reportedTimeoutSec}s."))
            } else {
                Result.success(reply)
            }
        } catch (e: CancellationException) {
            pending.remove(id)
            resetConnection(killProcess = true)
            throw e
        } catch (t: Throwable) {
            pending.remove(id)
            resetConnection(killProcess = false)
            Result.failure(t)
        }
    }

    private suspend fun ensureConnected(): Messenger? {
        serviceMessenger?.let { return it }

        val bound = CompletableDeferred<Messenger?>()
        val conn = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                if (connection !== this) return
                val m = service?.let(::Messenger)
                serviceMessenger = m
                bound.complete(m)
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                if (connection !== this) return
                resetConnection(killProcess = false)
                failAllPending("Python process exited unexpectedly (out of memory or crashed).")
            }

            override fun onBindingDied(name: ComponentName?) {
                if (connection !== this) return
                resetConnection(killProcess = false)
                failAllPending("Python process stopped unexpectedly.")
            }
        }
        connection = conn
        val intent = Intent(appContext, PythonRunnerService::class.java)
        val ok = runCatching {
            appContext.bindService(intent, conn, Context.BIND_AUTO_CREATE)
        }.getOrDefault(false)
        if (!ok) {
            connection = null
            return null
        }

        val messenger = try {
            withTimeoutOrNull(CONNECT_TIMEOUT_MS) { bound.await() }
        } catch (e: CancellationException) {
            resetConnection(killProcess = false)
            throw e
        }
        if (messenger == null) {
            resetConnection(killProcess = false)
            return null
        }

        // Handshake immediately so we always have the :python PID before running user code.
        if (remotePid == 0) {
            val id = nextRequestId.getAndIncrement()
            val ack = CompletableDeferred<Bundle>()
            pending[id] = ack
            try {
                val handshake = Message.obtain(null, PythonRunnerService.WHAT_HANDSHAKE, id, 0).apply {
                    replyTo = replyMessenger
                }
                messenger.send(handshake)
                withTimeoutOrNull(CONNECT_TIMEOUT_MS) { ack.await() }
            } catch (e: CancellationException) {
                pending.remove(id)
                resetConnection(killProcess = false)
                throw e
            } catch (_: Throwable) {
                // handled below via remotePid check
            } finally {
                pending.remove(id)
            }
            if (remotePid == 0) {
                resetConnection(killProcess = false)
                return null
            }
        }

        return messenger
    }

    private fun failAllPending(message: String) {
        val error = IllegalStateException(message)
        val keys = pending.keys.toList()
        for (key in keys) {
            pending.remove(key)?.completeExceptionally(error)
        }
    }

    private fun resetConnection(killProcess: Boolean) {
        val pid = remotePid
        val conn = connection
        serviceMessenger = null
        connection = null
        remotePid = 0
        if (conn != null) {
            runCatching { appContext.unbindService(conn) }
        }
        if (killProcess && pid > 0 && pid != Process.myPid()) {
            runCatching { Process.killProcess(pid) }
        }
    }

    private companion object {
        const val CONNECT_TIMEOUT_MS = 5_000L
        const val STARTUP_TIMEOUT_MS = 15_000L
        const val HARD_GRACE_MS = 2_000L
    }
}
