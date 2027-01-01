package com.llamacpp.mobile.di

import android.content.Context
import android.net.Uri
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import androidx.room.withTransaction
import com.llamacpp.mobile.data.local.AndroidKeystoreCipher
import com.llamacpp.mobile.data.local.AppDatabase
import com.llamacpp.mobile.data.remote.GenerationService
import com.llamacpp.mobile.data.remote.LlamaApi
import com.llamacpp.mobile.data.remote.LocalNetworkErrorInterceptor
import com.llamacpp.mobile.data.repo.ChatRepository
import com.llamacpp.mobile.data.repo.ServerRepository
import com.llamacpp.mobile.data.repo.SettingsRepository
import com.llamacpp.mobile.data.tools.CalculatorTool
import com.llamacpp.mobile.data.tools.DateTimeTool
import com.llamacpp.mobile.data.tools.FetchUrlTool
import com.llamacpp.mobile.data.tools.FileTool
import com.llamacpp.mobile.data.tools.OnDevicePythonExecutor
import com.llamacpp.mobile.data.tools.PythonTool
import com.llamacpp.mobile.data.tools.ToolRegistry
import com.llamacpp.mobile.data.tools.WebSearchTool
import com.llamacpp.mobile.data.tools.WeatherTool
import com.llamacpp.mobile.data.tools.WikipediaTool
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/** Content shared into LocalChat via Android's `ACTION_SEND` share sheet. */
data class SharedPayload(
    val text: String? = null,
    val imageUri: Uri? = null,
)

/** Manual dependency container (no DI framework). */
class AppContainer(context: Context) {

    val appContext: Context = context.applicationContext

    /** Process-scoped coroutine scope for flushing debounced writes cleanly. */
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _sharedPayload = MutableStateFlow<SharedPayload?>(null)
    val sharedPayload: StateFlow<SharedPayload?> = _sharedPayload.asStateFlow()

    fun offerSharedPayload(payload: SharedPayload) {
        _sharedPayload.value = payload
    }

    fun consumeSharedPayload() {
        _sharedPayload.value = null
    }

    @Volatile
    private var stopGenerationCallback: (() -> Unit)? = null

    fun setGenerationActive(active: Boolean, status: String = "Generating response…", onStop: (() -> Unit)? = null) {
        stopGenerationCallback = if (active) onStop else null
        if (active) {
            GenerationService.start(appContext, status)
        } else {
            GenerationService.stop(appContext)
        }
    }

    fun requestStopGeneration() {
        stopGenerationCallback?.invoke()
    }

    val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
        encodeDefaults = true
        coerceInputValues = true
    }

    private val localNetworkErrors = LocalNetworkErrorInterceptor(appContext)

    /** Shared base client so all sub-clients reuse one connection pool and dispatcher. */
    private val baseClient: OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(localNetworkErrors)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    /** No read timeout: generations may stream for minutes. */
    private val streamClient: OkHttpClient = baseClient.newBuilder()
        .readTimeout(0, TimeUnit.SECONDS)
        .build()

    val api: LlamaApi = LlamaApi(baseClient, streamClient, json)

    private val serverDataStore = PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        produceFile = { appContext.preferencesDataStoreFile("servers") },
    )

    private val settingsDataStore = PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        produceFile = { appContext.preferencesDataStoreFile("settings") },
    )

    val serverRepository = ServerRepository(serverDataStore, json, AndroidKeystoreCipher())
    val settingsRepository = SettingsRepository(settingsDataStore, json)

    private val toolClient = baseClient.newBuilder()
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    val webSearchTool = WebSearchTool(toolClient, json) {
        try {
            settingsRepository.searxngUrl.first()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Throwable) {
            ""
        }
    }
    val fetchUrlTool = FetchUrlTool(toolClient)
    val pythonTool = PythonTool(OnDevicePythonExecutor(appContext))

    val toolRegistry = ToolRegistry(
        listOf(
            webSearchTool,
            fetchUrlTool,
            WeatherTool(toolClient, json),
            WikipediaTool(toolClient, json),
            DateTimeTool(),
            CalculatorTool(),
            FileTool(appContext),
            pythonTool,
        ),
    )

    private val database = Room.databaseBuilder(
        appContext,
        AppDatabase::class.java,
        "llama-chat.db",
    )
        .addMigrations(*AppDatabase.MIGRATIONS)
        .build()

    val chatRepository = ChatRepository(
        database.chatDao(),
        json,
        transactionRunner = { block -> database.withTransaction { block() } },
    )
}
