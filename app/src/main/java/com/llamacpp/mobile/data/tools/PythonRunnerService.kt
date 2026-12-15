package com.llamacpp.mobile.data.tools

import android.app.Service
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Message
import android.os.Messenger
import android.os.Process
import com.chaquo.python.PyObject
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Isolated `:python` service hosting the embedded CPython runtime via Chaquopy.
 *
 * Running in its own Android process guarantees that runaway scripts, native loops,
 * or memory spikes can be terminated cleanly without affecting the main chat app.
 */
class PythonRunnerService : Service() {

    private lateinit var ipcThread: HandlerThread
    private lateinit var messenger: Messenger
    private val worker: ExecutorService = Executors.newSingleThreadExecutor { r ->
        Thread(r, "python-exec").apply { isDaemon = true }
    }

    override fun onCreate() {
        super.onCreate()
        // Reclaim any scratch directories left behind if a previous :python run was SIGKILLed.
        worker.execute {
            runCatching { File(cacheDir, "python_sandbox").deleteRecursively() }
        }
        ipcThread = HandlerThread("python-ipc").apply { start() }
        val handler = object : Handler(ipcThread.looper) {
            override fun handleMessage(msg: Message) {
                val replyTo = msg.replyTo ?: return
                val requestId = msg.arg1
                when (msg.what) {
                    WHAT_HANDSHAKE -> reply(replyTo, WHAT_HANDSHAKE, requestId, Bundle().apply {
                        putInt(KEY_PID, Process.myPid())
                    })

                    WHAT_VERSION -> worker.execute {
                        val bundle = Bundle().apply { putInt(KEY_PID, Process.myPid()) }
                        runCatching {
                            val mod = runnerModule()
                            bundle.putString(KEY_VERSION, mod.callAttr("python_version").toString())
                        }.onFailure { err ->
                            bundle.putString(KEY_ERROR, err.message ?: err.javaClass.simpleName)
                        }
                        reply(replyTo, WHAT_VERSION, requestId, bundle)
                    }

                    WHAT_EXECUTE -> {
                        val code = msg.data.getString(KEY_CODE).orEmpty()
                        val timeoutMs = msg.data.getLong(KEY_TIMEOUT_MS, DEFAULT_TIMEOUT_MS)
                        worker.execute {
                            val bundle = Bundle().apply { putInt(KEY_PID, Process.myPid()) }
                            runCatching {
                                val mod = runnerModule()
                                val scratch = File(cacheDir, "python_sandbox").absolutePath
                                val output = mod.callAttr("execute", code, scratch, timeoutMs).toString()
                                val bounded = if (output.length > MAX_BINDER_CHARS) {
                                    output.take(MAX_BINDER_CHARS) + "\n... (output truncated)"
                                } else {
                                    output
                                }
                                bundle.putString(KEY_OUTPUT, bounded)
                            }.onFailure { err ->
                                bundle.putString(KEY_ERROR, (err.message ?: err.javaClass.simpleName).take(4_096))
                            }
                            reply(replyTo, WHAT_EXECUTE, requestId, bundle)
                        }
                    }
                }
            }
        }
        messenger = Messenger(handler)
    }

    override fun onBind(intent: Intent?): IBinder = messenger.binder

    override fun onDestroy() {
        worker.shutdownNow()
        ipcThread.quitSafely()
        super.onDestroy()
    }

    private fun runnerModule(): PyObject {
        if (!Python.isStarted()) {
            Python.start(AndroidPlatform(applicationContext))
        }
        return Python.getInstance().getModule("runner")
    }

    private fun reply(target: Messenger, what: Int, requestId: Int, data: Bundle) {
        runCatching {
            val response = Message.obtain(null, what, requestId, 0).apply { this.data = data }
            target.send(response)
        }
    }

    companion object {
        const val WHAT_HANDSHAKE = 1
        const val WHAT_EXECUTE = 2
        const val WHAT_VERSION = 3

        const val KEY_PID = "pid"
        const val KEY_CODE = "code"
        const val KEY_TIMEOUT_MS = "timeout_ms"
        const val KEY_OUTPUT = "output"
        const val KEY_VERSION = "version"
        const val KEY_ERROR = "error"

        const val DEFAULT_TIMEOUT_MS = 5_000L
        private const val MAX_BINDER_CHARS = 65_536
    }
}
