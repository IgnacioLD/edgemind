package com.nico.assistant.data.tool

import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.view.KeyEvent
import com.nico.assistant.R
import com.nico.assistant.data.local.AppLanguage
import com.nico.assistant.data.system.AssistantNotificationListener
import dagger.hilt.android.qualifiers.ApplicationContext
import com.nico.assistant.data.local.ToolPreferences
import timber.log.Timber
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

// Media control through the standard MediaSession plumbing. Seeing other apps' sessions needs
// notification-listener access; without it Nico can still send media keys but cannot confirm
// anything, and says so instead of claiming success.
@Singleton
class MusicTools @Inject constructor(
    @ApplicationContext private val context: Context,
    private val lang: AppLanguage,
    private val songs: SongRecognizer,
    private val prefs: ToolPreferences,
) {
    fun playMusic(query: String): String {
        val pm = context.packageManager
        val intent = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH)
            .putExtra(SearchManager.QUERY, query)
            .putExtra(MediaStore.EXTRA_MEDIA_FOCUS, ANY_FOCUS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val handlers = pm.queryIntentActivities(intent, 0).map { it.activityInfo.packageName }
        // Pin one app. With two music apps and no default the system would show a chooser the user
        // has to tap, which defeats a voice command. Known players first: both honour
        // play-from-search from any caller (Spotify does not), and without the list the first
        // handler is often a video app (Play Movies, VLC, YouTube).
        val target = PREFERRED.firstOrNull { it in handlers } ?: handlers.firstOrNull()
            ?: return lang.text(R.string.tool_music_no_app)
        context.startActivity(intent.setPackage(target))
        val app = pm.getApplicationLabel(pm.getApplicationInfo(target, 0)).toString()

        if (!AssistantNotificationListener.isEnabled(context)) return lang.text(R.string.tool_music_opened, app, query)
        val extras = Bundle().apply { putString(MediaStore.EXTRA_MEDIA_FOCUS, ANY_FOCUS) }
        var asked = false
        val deadline = System.currentTimeMillis() + PLAY_TIMEOUT_MS
        // Runs on the turn's IO thread, so polling is fine: wait for the app's session, ask it to
        // play the search, then nudge with a plain play() for apps that ignore playFromSearch.
        while (System.currentTimeMillis() < deadline) {
            val session = sessions().firstOrNull { it.packageName == target }
            if (session?.playbackState?.state == PlaybackState.STATE_PLAYING) {
                return lang.text(R.string.tool_music_playing, query)
            }
            if (session != null) {
                if (!asked) session.transportControls.playFromSearch(query, extras) else session.transportControls.play()
                asked = true
            }
            Thread.sleep(POLL_MS)
        }
        Timber.w("playMusic: $target never reached PLAYING")
        return lang.text(R.string.tool_music_opened, app, query)
    }

    // Shows results instead of playing: the user picks. Metrolist and YouTube Music both open this
    // link; with neither installed it lands in the browser.
    fun searchMusic(query: String): String {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://music.youtube.com/search?q=" + Uri.encode(query)))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val handlers = context.packageManager.queryIntentActivities(intent, 0).map { it.activityInfo.packageName }
        PREFERRED.firstOrNull { it in handlers }?.let(intent::setPackage)
        return try {
            context.startActivity(intent)
            lang.text(R.string.tool_search_showing, query)
        } catch (e: ActivityNotFoundException) {
            lang.text(R.string.tool_music_no_app)
        }
    }

    fun pauseMusic(): String {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (!am.isMusicActive) return lang.text(R.string.tool_music_nothing)
        sendKey(KeyEvent.KEYCODE_MEDIA_PAUSE)
        return lang.text(R.string.tool_music_paused)
    }

    fun resumeMusic(): String = transport(KeyEvent.KEYCODE_MEDIA_PLAY, R.string.tool_music_resumed)

    fun nextTrack(): String = transport(KeyEvent.KEYCODE_MEDIA_NEXT, R.string.tool_music_next)

    fun previousTrack(): String = transport(KeyEvent.KEYCODE_MEDIA_PREVIOUS, R.string.tool_music_previous)

    // What the phone is playing, from its media session; otherwise, when allowed, what is playing
    // around it, recognised through the microphone.
    fun nowPlaying(): String {
        if (prefs.songRecognition.value) {
            val playing = if (AssistantNotificationListener.isEnabled(context)) {
                sessions().firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            } else {
                null
            }
            val title = playing?.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
            val artist = playing?.metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty()
            return when {
                title.isNotEmpty() && artist.isNotEmpty() -> lang.text(R.string.tool_now_playing, title, artist)
                title.isNotEmpty() -> "$title."
                else -> recognizeAround()
            }
        }
        if (!AssistantNotificationListener.isEnabled(context)) return lang.text(R.string.perm_notifications)
        val active = sessions().let { all ->
            all.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: all.firstOrNull()
        } ?: return lang.text(R.string.tool_music_nothing)
        val title = active.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
        val artist = active.metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty()
        return when {
            title.isEmpty() -> lang.text(R.string.tool_music_nothing)
            artist.isEmpty() -> "$title."
            else -> lang.text(R.string.tool_now_playing, title, artist)
        }
    }

    private fun recognizeAround(): String {
        if (!songs.hasMicPermission()) return lang.text(R.string.perm_microphone)
        return try {
            val song = songs.listenAndRecognize() ?: return lang.text(R.string.tool_song_unknown)
            if (song.artist.isEmpty()) "${song.title}." else lang.text(R.string.tool_now_playing, song.title, song.artist)
        } catch (e: IOException) {
            Timber.w(e, "Song recognition failed")
            lang.text(R.string.tool_web_offline)
        }
    }

    // With session access we know whether any player exists; without it we send the key and trust it.
    private fun transport(keyCode: Int, reply: Int): String {
        if (AssistantNotificationListener.isEnabled(context) && sessions().isEmpty()) {
            return lang.text(R.string.tool_music_nothing)
        }
        sendKey(keyCode)
        return lang.text(reply)
    }

    private fun sessions(): List<MediaController> = try {
        (context.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager)
            .getActiveSessions(ComponentName(context, AssistantNotificationListener::class.java))
    } catch (e: SecurityException) {
        emptyList()
    }

    private fun sendKey(keyCode: Int) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
    }

    private companion object {
        val PREFERRED = listOf("com.metrolist.music", "com.maxmpz.audioplayer") // Metrolist, Poweramp
        const val ANY_FOCUS = "vnd.android.cursor.item/*"
        const val PLAY_TIMEOUT_MS = 6_000L
        const val POLL_MS = 500L
    }
}
