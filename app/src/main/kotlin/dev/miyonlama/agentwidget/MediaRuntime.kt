package dev.miyonlama.agentwidget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.database.ContentObserver
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.coroutineScope
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

object MediaRuntime {
    private val epoch = UUID.randomUUID().toString()
    private val state = MutableStateFlow(MediaFrame(MediaSnapshot(epoch, null, MediaStatus.CONNECTING)))
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val handler by lazy { Handler(Looper.getMainLooper()) }
    private var connected = false
    private var observingAccess = false
    private val accessObserver by lazy {
        object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean) { appContext?.let(::resync) }
        }
    }
    private var manager: MediaSessionManager? = null
    private var appContext: Context? = null
    private val ids = mutableMapOf<MediaSession.Token, String>()
    private val controllers = mutableMapOf<MediaSession.Token, MediaController>()
    private var previousId: String? = null
    private var generation = 0L
    private var encoding: Job? = null
    private var liveIds: Set<Int> = emptySet()
    private val renderScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val scheduler = MediaRefreshScheduler(renderScope) { id, frame, filesChanged, current ->
        appContext?.let { WidgetPublisher.update(it, id, frame, filesChanged, current) }
    }

    init {
        scope.launch {
            state.subscriptionCount.collect { appContext?.let(::resync) }
        }
    }
    private val callback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) { appContext?.let(::resync) }
        override fun onPlaybackStateChanged(state: PlaybackState?) { appContext?.let { resync(it, false) } }
        override fun onSessionDestroyed() { appContext?.let(::resync) }
    }
    private val sessionsChanged = MediaSessionManager.OnActiveSessionsChangedListener { appContext?.let(::resync) }

    fun hasAccess(context: Context): Boolean {
        val component = ComponentName(context, MediaListenerService::class.java)
        return Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
            ?.split(':')?.any { ComponentName.unflattenFromString(it) == component } == true
    }

    fun current(context: Context): MediaFrame {
        return if (!hasAccess(context)) MediaFrame(MediaSnapshot(epoch, null, MediaStatus.PERMISSION_REQUIRED)) else state.value
    }

    fun frames(context: Context): StateFlow<MediaFrame> {
        resync(context)
        return state.asStateFlow()
    }

    fun resync(context: Context) {
        resync(context, true)
    }

    private fun resync(context: Context, artworkChanged: Boolean) {
        val app = context.applicationContext
        scope.launch { appContext = app; reconcile(app); refresh(app, artworkChanged) }
    }

    private fun reconcile(context: Context) {
        val installed = AppWidgetManager.getInstance(context)
            .getAppWidgetIds(ComponentName(context, AgentWidgetProvider::class.java))
        val base = WidgetConfig.filesDir(context)
        val fresh = installed.filter { id ->
            runCatching { MediaFields.enabled(WidgetConfig.readData(WidgetInstances.readRoot(base, id))) }.getOrDefault(false)
        }.toSet()
        (liveIds - fresh).forEach { removeWidget(context, it) }
        val added = fresh - liveIds
        liveIds = fresh
        val observeAccess = liveIds.isNotEmpty() || state.subscriptionCount.value > 0
        if (observeAccess != observingAccess) {
            if (observeAccess) context.contentResolver.registerContentObserver(
                Settings.Secure.getUriFor("enabled_notification_listeners"), false, accessObserver)
            else context.contentResolver.unregisterContentObserver(accessObserver)
            observingAccess = observeAccess
        }
        added.forEach { scheduler.request(it, state.value) }
    }

    internal suspend fun refreshWidgets(context: Context, ids: IntArray, filesChanged: Boolean = true) {
        withContext(Dispatchers.Main.immediate) {
            appContext = context.applicationContext
            reconcile(appContext!!)
            refresh(appContext!!)
            ids.forEach { scheduler.request(it, state.value, filesChanged) }
        }
        withTimeoutOrNull(9_000) { coroutineScope { ids.forEach { id -> launch { scheduler.awaitIdle(id) } } } }
    }

    internal fun invalidateRender(widgetId: Int) { scheduler.remove(widgetId) }

    internal fun renderCheckpoint(widgetId: Int): () -> Boolean = scheduler.checkpoint(widgetId)

    internal fun removeWidget(context: Context, widgetId: Int) {
        scheduler.remove(widgetId)
        liveIds = liveIds - widgetId
        MediaActionStore(File(context.filesDir, "media-actions")).invalidate(widgetId)
        MediaArtworkStore.clear(WidgetPublisher.artworkDirectory(context, widgetId))
        File(context.filesDir, "media-runtime/$widgetId").deleteRecursively()
    }

    private fun publish(frame: MediaFrame) {
        if (state.value.snapshot == frame.snapshot) return
        state.value = frame
        liveIds.forEach { scheduler.request(it, frame) }
    }

    internal fun listenerConnected(context: Context) {
        scope.launch {
            appContext = context.applicationContext
            connected = true
            reconcile(appContext!!)
            refresh(appContext!!)
        }
    }

    internal fun listenerDisconnected(context: Context) {
        scope.launch {
            connected = false
            unregister()
            publishEmpty(if (hasAccess(context)) MediaStatus.CONNECTING else MediaStatus.PERMISSION_REQUIRED)
        }
    }

    private fun unregister() {
        manager?.let { runCatching { it.removeOnActiveSessionsChangedListener(sessionsChanged) } }
        manager = null
        controllers.values.forEach { runCatching { it.unregisterCallback(callback) } }
        controllers.clear()
        ids.clear()
        previousId = null
    }

    private fun publishEmpty(status: MediaStatus) {
        generation++
        encoding?.cancel()
        publish(MediaFrame(MediaSnapshot(epoch, null, status)))
    }

    private fun active(context: Context): List<MediaController>? {
        if (!hasAccess(context)) { unregister(); publishEmpty(MediaStatus.PERMISSION_REQUIRED); return null }
        if (!connected) { publishEmpty(MediaStatus.CONNECTING); return null }
        return try {
            val service = context.getSystemService(MediaSessionManager::class.java)
            if (manager == null) {
                service.addOnActiveSessionsChangedListener(sessionsChanged, ComponentName(context, MediaListenerService::class.java), handler)
                manager = service
            }
            service.getActiveSessions(ComponentName(context, MediaListenerService::class.java)).also { fresh ->
                val tokens = fresh.map { it.sessionToken }.toSet()
                (controllers.keys - tokens).forEach { token ->
                    controllers.remove(token)?.unregisterCallback(callback)
                    ids.remove(token)
                }
                fresh.forEach { controller ->
                    val token = controller.sessionToken
                    ids.getOrPut(token) { UUID.randomUUID().toString() }
                    if (token !in controllers) {
                        controllers[token] = controller
                        controller.registerCallback(callback, handler)
                    }
                }
            }
        } catch (_: SecurityException) {
            unregister()
            publishEmpty(if (hasAccess(context)) MediaStatus.UNAVAILABLE else MediaStatus.PERMISSION_REQUIRED)
            null
        } catch (_: RuntimeException) {
            unregister(); publishEmpty(MediaStatus.UNAVAILABLE); null
        }
    }

    private fun choose(fresh: List<MediaController>): MediaController? {
        val id = MediaSelection.choose(fresh.map { SessionCandidate(ids.getValue(it.sessionToken), kind(it.playbackState)) }, previousId)
        previousId = id
        return fresh.firstOrNull { ids[it.sessionToken] == id }
    }

    private fun refresh(context: Context, artworkChanged: Boolean = true) {
        try {
            if (liveIds.isEmpty() && state.subscriptionCount.value == 0) {
                generation++
                encoding?.cancel()
                unregister()
                return
            }
            val fresh = active(context) ?: return
            val controller = choose(fresh)
            if (controller == null) { publishEmpty(MediaStatus.EMPTY); return }
            val selected = snapshot(context, controller)
            val previous = state.value
            if (!artworkChanged && encoding?.isActive != true && previous.snapshot.sessionId == selected.sessionId) {
                publish(MediaFrame(selected.copy(artworkKey = previous.snapshot.artworkKey), previous.artwork))
                return
            }
            val metadata = controller.metadata
            val bitmap = listOf(MediaMetadata.METADATA_KEY_ART, MediaMetadata.METADATA_KEY_ALBUM_ART,
                MediaMetadata.METADATA_KEY_DISPLAY_ICON).firstNotNullOfOrNull { key -> runCatching { metadata?.getBitmap(key) }.getOrNull() }
            val ticket = ++generation
            encoding?.cancel()
            encoding = scope.launch {
                val image = withContext(Dispatchers.Default) { bitmap?.let { runCatching { MediaArtworkStore.encode(it) }.getOrNull() } }
                if (ticket == generation && connected && hasAccess(context)) {
                    val frame = MediaFrame(selected.copy(artworkKey = image?.key), image)
                    publish(frame)
                }
            }
        } catch (_: RuntimeException) { publishEmpty(if (hasAccess(context)) MediaStatus.UNAVAILABLE else MediaStatus.PERMISSION_REQUIRED) }
    }

    private fun snapshot(context: Context, controller: MediaController): MediaSnapshot {
        val playback = controller.playbackState
        val metadata = controller.metadata
        fun text(vararg keys: String): String = keys.firstNotNullOfOrNull { metadata?.getText(it)?.toString()?.takeIf(String::isNotBlank) }?.take(4096) ?: ""
        val status = when (kind(playback)) {
            SessionKind.PLAYING -> MediaStatus.PLAYING
            SessionKind.PAUSED -> MediaStatus.PAUSED
            else -> MediaStatus.CONNECTING
        }
        val supported = playback?.actions ?: 0L
        val actions = buildSet {
            if (status == MediaStatus.PAUSED && supported and (PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PLAY_PAUSE) != 0L) add(MediaAction.PLAY)
            if (status == MediaStatus.PLAYING && supported and (PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE) != 0L) add(MediaAction.PAUSE)
            if (status != MediaStatus.CONNECTING) {
                if (supported and PlaybackState.ACTION_SKIP_TO_PREVIOUS != 0L) add(MediaAction.PREVIOUS)
                if (supported and PlaybackState.ACTION_SKIP_TO_NEXT != 0L) add(MediaAction.NEXT)
            }
        }
        val label = runCatching {
            val info = context.packageManager.getApplicationInfo(controller.packageName, 0)
            context.packageManager.getApplicationLabel(info).toString().take(256)
        }.getOrDefault(controller.packageName)
        return MediaSnapshot(epoch, ids.getValue(controller.sessionToken), status,
            text(MediaMetadata.METADATA_KEY_TITLE, MediaMetadata.METADATA_KEY_DISPLAY_TITLE),
            text(MediaMetadata.METADATA_KEY_ARTIST, MediaMetadata.METADATA_KEY_ALBUM_ARTIST, MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE),
            label, controller.packageName, actions = actions, canOpen = controller.sessionActivity?.isActivity == true)
    }

    private fun kind(state: PlaybackState?): SessionKind = when (state?.state) {
        PlaybackState.STATE_PLAYING -> SessionKind.PLAYING
        PlaybackState.STATE_PAUSED -> SessionKind.PAUSED
        PlaybackState.STATE_BUFFERING -> SessionKind.BUFFERING
        PlaybackState.STATE_CONNECTING -> SessionKind.CONNECTING
        PlaybackState.STATE_STOPPED -> SessionKind.STOPPED
        else -> SessionKind.OTHER
    }

    suspend fun perform(context: Context, expectedEpoch: String, expectedSessionId: String, action: MediaAction): Boolean =
        withContext(Dispatchers.Main.immediate) {
            if (expectedEpoch != epoch) return@withContext false
            try {
                val controller = choose(active(context) ?: return@withContext false) ?: return@withContext false
                val current = snapshot(context, controller)
                if (current.sessionId != expectedSessionId || action !in current.actions) return@withContext false
                when (action) {
                    MediaAction.PREVIOUS -> controller.transportControls.skipToPrevious()
                    MediaAction.PLAY -> controller.transportControls.play()
                    MediaAction.PAUSE -> controller.transportControls.pause()
                    MediaAction.NEXT -> controller.transportControls.skipToNext()
                    else -> return@withContext false
                }
                resync(context)
                true
            } catch (_: RuntimeException) { resync(context); false }
        }

    fun openPlayer(context: Context, sessionId: String): PendingIntent? {
        check(Looper.myLooper() == Looper.getMainLooper()) { "Player intents must be resolved on the main thread" }
        return try {
            val controller = choose(active(context) ?: return null) ?: return null
            if (ids[controller.sessionToken] != sessionId) null else controller.sessionActivity?.takeIf { it.isActivity }
        } catch (_: RuntimeException) { null }
    }
}
