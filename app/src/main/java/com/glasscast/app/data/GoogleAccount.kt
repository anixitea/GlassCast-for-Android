package com.glasscast.app.data

import android.accounts.Account
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.glasscast.app.GlassCastApp
import com.glasscast.app.ui.tr
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.auth.api.identity.RevokeAccessRequest
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Sign in with Google, on. The Cloud project is published (in production, no
 * user cap: the one permission is non-sensitive), with its home page and
 * privacy policy at theglassmaker.github.io (site/ in this project). Off hides the
 * Settings card and stops every sync, for if that ever has to be undone; the
 * backup file is separate either way (docs/DEVELOPMENT.md, "Google sign-in
 * setup").
 */
const val GOOGLE_SIGN_IN = true

/** The signed-in Google account, as Settings shows it. */
data class AccountState(
    val signedIn: Boolean = false,
    val name: String = "",
    val email: String = "",
    val photoUrl: String = "",
    val lastSyncAt: Long = 0L,
    val syncing: Boolean = false,
    /** Google stopped handing out access (revoked, or the password changed): sign in again. */
    val needsSignIn: Boolean = false,
    /** The last sync's failure, for Settings; cleared by the next success. */
    val error: String? = null
)

/** The result of asking Google for access. */
sealed interface GoogleAuth {
    data class Granted(val token: String) : GoogleAuth
    /** Google needs to show the account picker or the consent screen first. */
    data class NeedsConsent(val intent: PendingIntent) : GoogleAuth
    data class Failed(val message: String) : GoogleAuth
}

/**
 * Sign in with Google: your library, progress and bookmarks follow your
 * Google account to every phone you sign in on.
 *
 * There's no GlassCast server. What's kept for an account is one file in
 * that account's own Google Drive, "GlassCast library.json" in My Drive.
 * It's one permission (`drive.file`), which only lets GlassCast open files
 * it made itself, and which Google classes as non-sensitive. The name,
 * email and photo shown in Settings come from the same permission.
 *
 * Until 2.0 the file lived in Drive's hidden app folder (`drive.appdata`).
 * Google's sign-in for TVs refuses that permission (its docs list it as
 * allowed; the device endpoint answers "Invalid device flow scope"), but
 * takes `drive.file`, and both clients are in one Cloud project, so the
 * phones and the TV now share the file in My Drive. A phone that finds no
 * file there brings the old one over once ([legacyLibrary]), silently,
 * with the hidden-folder access it was already given.
 *
 * Access goes through Play services' AuthorizationClient: the account picker
 * and consent once, then short-lived tokens on request, silently, in the app
 * or in the background. No password or refresh token is stored. The calls
 * are plain HTTPS.
 *
 * Syncing merges one library document (the backup document plus what
 * changed) with this phone's:
 *  - shows: the latest of following and unfollowing wins, by time, so an
 *    unfollow on one phone carries to the others ([recordFollow]);
 *  - played marks and places: whichever is further along;
 *  - bookmarks: the newest memo wins; one deleted anywhere is deleted
 *    everywhere ([recordBookmarkDeleted]);
 *  - folders (2.1): each show's, and each folder's cover, whichever device
 *    chose last; Heard before dismissals from every device;
 *  - covers chosen for shows (2.7.5): whichever device chose last. Each
 *    picture is a file of its own, in a folder beside the library
 *    ([syncCovers]);
 *  - settings and the queue: taken from the account once, on a phone's first
 *    sign-in, and kept per phone after that.
 * It runs on signing in, when the app opens or closes (SyncWorker), once a
 * day with the background job, and from Sync now.
 *
 * Needs an OAuth client in a Google Cloud project for the package and the
 * signing key's SHA-1 (docs/DEVELOPMENT.md, "Google sign-in setup").
 */
class GoogleAccount(private val app: GlassCastApp) {

    private val prefs = app.getSharedPreferences("glasscast_account", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val syncLock = Mutex()

    private val _state = MutableStateFlow(
        AccountState(
            signedIn = prefs.getBoolean(KEY_SIGNED_IN, false),
            name = prefs.getString(KEY_NAME, "").orEmpty(),
            email = prefs.getString(KEY_EMAIL, "").orEmpty(),
            photoUrl = prefs.getString(KEY_PHOTO, "").orEmpty(),
            lastSyncAt = prefs.getLong(KEY_LAST_SYNC, 0L),
            needsSignIn = prefs.getBoolean(KEY_NEEDS_SIGN_IN, false)
        )
    )
    val state: StateFlow<AccountState> = _state.asStateFlow()

    /** The TV's way in: a code typed on a phone (see TvSignIn). */
    val tv = TvSignIn(app, prefs)

    private val request = AuthorizationRequest.builder()
        .setRequestedScopes(listOf(Scope(SCOPE)))
        .build()

    /** The hidden app folder of 1.8 to 2.0, only to read the old library from. */
    private val legacyRequest = AuthorizationRequest.builder()
        .setRequestedScopes(listOf(Scope(LEGACY_SCOPE)))
        .build()

    // ---------------------------------------------------------------- access

    /** Asks for access. From an activity this can come back needing consent; from the background it never shows anything. */
    suspend fun authorize(context: Context): GoogleAuth = try {
        val result = Identity.getAuthorizationClient(context).authorize(request).await()
        val token = result.accessToken
        val pending = result.pendingIntent
        when {
            result.hasResolution() && pending != null -> GoogleAuth.NeedsConsent(pending)
            token != null -> GoogleAuth.Granted(token)
            else -> GoogleAuth.Failed(tr("Couldn't sign in with Google"))
        }
    } catch (e: ApiException) {
        GoogleAuth.Failed(describe(e))
    } catch (e: Exception) {
        GoogleAuth.Failed(tr("Couldn't sign in with Google"))
    }

    /** The answer from the account picker or consent screen. */
    fun resultFrom(context: Context, data: Intent?): GoogleAuth = try {
        val token = Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(data).accessToken
        if (token != null) GoogleAuth.Granted(token) else GoogleAuth.Failed(tr("Couldn't sign in with Google"))
    } catch (e: ApiException) {
        GoogleAuth.Failed(describe(e))
    }

    private fun describe(e: ApiException): String = when (e.statusCode) {
        // DEVELOPER_ERROR: no OAuth client for this package and signing key.
        10 -> tr("Google sign-in isn't set up for this build (code 10)")
        // CANCELED, or the picker closed.
        16, 12501 -> tr("Canceled")
        7 -> tr("No connection")
        // Google's own words after the code ("8: …"), which is what tells
        // one setup problem from another.
        else -> tr("Couldn't sign in with Google (code {0})", e.message?.trim()?.takeIf { it.isNotBlank() } ?: e.statusCode)
    }

    private class Unauthorized : Exception()
    private class NeedsSignIn : Exception()
    /** Google said no, with a message fit for Settings. */
    private class AuthFailed(message: String) : Exception(message)

    /**
     * Runs [block] with a token, silently. A token Google turns down is
     * cleared and asked for once more; if Google needs the person, the
     * account is marked as needing to sign in again.
     */
    private suspend fun <T> withToken(context: Context, block: suspend (String) -> T): T {
        // Signed in on a TV: tokens come from the kept refresh token instead.
        if (tv.signedIn) {
            repeat(2) { attempt ->
                val token = tv.token() ?: run {
                    setNeedsSignIn(true)
                    throw NeedsSignIn()
                }
                try {
                    return block(token)
                } catch (e: Unauthorized) {
                    tv.invalidate()
                    if (attempt == 1) throw e
                }
            }
        }
        repeat(2) { attempt ->
            when (val auth = authorize(context)) {
                is GoogleAuth.Granted -> try {
                    return block(auth.token)
                } catch (e: Unauthorized) {
                    runCatching {
                        Identity.getAuthorizationClient(context)
                            .clearToken(ClearTokenRequest.builder().setToken(auth.token).build())
                            .await()
                    }
                    if (attempt == 1) throw e
                }
                is GoogleAuth.NeedsConsent -> {
                    setNeedsSignIn(true)
                    throw NeedsSignIn()
                }
                is GoogleAuth.Failed -> throw AuthFailed(auth.message)
            }
        }
        error("unreachable")
    }

    // --------------------------------------------------------------- signing

    /** After access is granted: who it is, then the first sync. */
    suspend fun onSignedIn(token: String) {
        val user = runCatching {
            JSONObject(call("GET", "$API/about?fields=user(displayName,emailAddress,photoLink)", token).second)
                .optJSONObject("user")
        }.getOrNull()
        prefs.edit()
            .putBoolean(KEY_SIGNED_IN, true)
            .putString(KEY_NAME, user?.optString("displayName").orEmpty())
            .putString(KEY_EMAIL, user?.optString("emailAddress").orEmpty())
            .putString(KEY_PHOTO, user?.optString("photoLink").orEmpty())
            .putBoolean(KEY_NEEDS_SIGN_IN, false)
            .apply()
        _state.value = _state.value.copy(
            signedIn = true,
            name = user?.optString("displayName").orEmpty(),
            email = user?.optString("emailAddress").orEmpty(),
            photoUrl = user?.optString("photoLink").orEmpty(),
            needsSignIn = false,
            error = null
        )
        com.glasscast.app.background.BackgroundRefresh.apply(app, app.settings.backgroundRefreshWanted)
        // In the account's own scope: leaving Settings mustn't cut it short.
        syncNow()
    }

    /**
     * Signs out: Google forgets GlassCast's access, and the phone forgets the
     * account. The library stays on the phone; what's in the account stays
     * there for next time.
     */
    suspend fun signOut(context: Context) {
        val email = _state.value.email
        if (tv.signedIn) {
            tv.signOut()
        } else if (email.isNotBlank()) {
            // Each on its own: an account that never gave the old folder
            // mustn't stop the main permission being taken back.
            for (s in listOf(SCOPE, LEGACY_SCOPE)) {
                runCatching {
                    Identity.getAuthorizationClient(context).revokeAccess(
                        RevokeAccessRequest.builder()
                            .setAccount(Account(email, "com.google"))
                            .setScopes(listOf(Scope(s)))
                            .build()
                    ).await()
                }
            }
        }
        prefs.edit().clear().apply()
        _state.value = AccountState()
        com.glasscast.app.background.BackgroundRefresh.apply(app, app.settings.backgroundRefreshWanted)
    }

    private fun setNeedsSignIn(on: Boolean) {
        prefs.edit().putBoolean(KEY_NEEDS_SIGN_IN, on).apply()
        _state.value = _state.value.copy(needsSignIn = on)
    }

    // ------------------------------------------------------------- journal

    /** A show followed or unfollowed here, with when (FeedStore.onSubscriptionChanged). */
    fun recordFollow(feedUrl: String, followed: Boolean, at: Long = System.currentTimeMillis()) {
        val key = if (followed) KEY_FOLLOWED else KEY_REMOVED
        val map = readTimes(key)
        map[feedUrl] = at
        writeTimes(key, map)
    }

    /** A bookmark deleted here (BookmarkStore.onRemoved). */
    fun recordBookmarkDeleted(id: Long) {
        val ids = readIds()
        ids += id
        writeIds(ids)
    }

    private fun readTimes(key: String): MutableMap<String, Long> = runCatching {
        val o = JSONObject(prefs.getString(key, "{}") ?: "{}")
        o.keys().asSequence().associateWithTo(LinkedHashMap()) { o.getLong(it) }
    }.getOrDefault(LinkedHashMap())

    private fun writeTimes(key: String, map: Map<String, Long>) {
        // A few hundred shows' worth is plenty; the oldest go first.
        val kept = map.entries.sortedByDescending { it.value }.take(600)
        prefs.edit().putString(key, JSONObject().apply { kept.forEach { put(it.key, it.value) } }.toString()).apply()
    }

    private fun readIds(): MutableSet<Long> = runCatching {
        val a = JSONArray(prefs.getString(KEY_DELETED_BOOKMARKS, "[]"))
        (0 until a.length()).mapTo(LinkedHashSet()) { a.getLong(it) }
    }.getOrDefault(LinkedHashSet())

    private fun writeIds(ids: Set<Long>) {
        prefs.edit().putString(KEY_DELETED_BOOKMARKS, JSONArray(ids.toList().takeLast(1000)).toString()).apply()
    }

    // ----------------------------------------------------------------- sync

    /** Syncs in the background of the app (Sync now, signing in). */
    fun syncNow() {
        scope.launch { sync(app) }
    }

    /**
     * When the app opens or closes: a sync in a few seconds, through
     * WorkManager so it finishes even if the app is closed meanwhile. Not
     * more than once every two minutes.
     */
    fun syncSoon() {
        if (!GOOGLE_SIGN_IN) return
        val s = _state.value
        if (!s.signedIn || s.needsSignIn || s.syncing) return
        if (System.currentTimeMillis() - s.lastSyncAt < 2 * 60 * 1000L) return
        com.glasscast.app.background.SyncWorker.enqueue(app)
    }

    private var lastKeysAsk = 0L

    /**
     * Keys (2.6.5). [changed]: one was set or removed here, and goes to the
     * account now rather than after syncSoon's two-minute wait. Otherwise
     * this device is about to need one (the Transcript tab, the TV's
     * read-along) and has none: ask the account, at most every 20 seconds,
     * so a key pasted on another device turns up without pasting it here.
     */
    fun syncForKeys(changed: Boolean) {
        if (!GOOGLE_SIGN_IN) return
        val s = _state.value
        if (!s.signedIn || s.needsSignIn) return
        val now = System.currentTimeMillis()
        if (!changed && now - maxOf(lastKeysAsk, s.lastSyncAt) < 20_000L) return
        lastKeysAsk = now
        com.glasscast.app.background.SyncWorker.enqueue(app)
    }

    /** Something here is wanted on the other devices soon (a cover was chosen): syncs now, whatever syncSoon's wait. */
    fun syncChanged() {
        if (!GOOGLE_SIGN_IN) return
        val s = _state.value
        if (s.signedIn && !s.needsSignIn) com.glasscast.app.background.SyncWorker.enqueue(app)
    }

    /** The background job's: about once a day. */
    suspend fun syncIfDue() {
        if (!GOOGLE_SIGN_IN) return
        val s = _state.value
        if (!s.signedIn || s.needsSignIn) return
        if (System.currentTimeMillis() - s.lastSyncAt < DAY_MS - 2 * HOUR_MS) return
        sync(app)
    }

    /** One sync: fetch the account's library, merge it here, send the result back. True on success. */
    suspend fun sync(context: Context): Boolean {
        if (!GOOGLE_SIGN_IN || !_state.value.signedIn) return false
        return syncLock.withLock {
            _state.value = _state.value.copy(syncing = true)
            val result = runCatching {
                withToken(context) { token ->
                    app.feedStore.awaitLoaded()
                    val existing = listRemote(token)
                    val remote = existing.firstOrNull()?.let { download(token, it) }
                        ?: if (!tv.signedIn) legacyLibrary(context) else null
                    val firstTime = !prefs.getBoolean(KEY_SYNCED_ONCE, false)
                    val library = remote?.let { JSONObject(it) }
                    if (library != null) merge(library, firstTime)
                    syncCovers(token, library?.optJSONArray("showCovers"))
                    // Nothing worth sending from a phone with no library and no
                    // account copy yet: that would only be an empty document.
                    if (remote != null || app.feedStore.feeds.value.isNotEmpty()) {
                        upload(token, document(), existing)
                    }
                }
            }
            val now = System.currentTimeMillis()
            if (result.isSuccess) {
                prefs.edit().putLong(KEY_LAST_SYNC, now).putBoolean(KEY_SYNCED_ONCE, true).apply()
                _state.value = _state.value.copy(syncing = false, lastSyncAt = now, error = null, needsSignIn = false)
            } else {
                val e = result.exceptionOrNull()
                _state.value = _state.value.copy(
                    syncing = false,
                    error = when (e) {
                        is NeedsSignIn -> null
                        is AuthFailed -> e.message
                        // With what went wrong ("Drive 403", "Token 400"),
                        // so a failure on the TV can be told apart.
                        else -> tr("Couldn't sync") + (e?.message?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: "")
                    }
                )
            }
            result.isSuccess
        }
    }

    /**
     * This phone's library as the account document: the backup document, plus
     * unfollows and deletions, and (2.3) History and its listening time.
     */
    private suspend fun document(): String {
        val root = JSONObject(app.backup.build(pictures = false))
        root.put("kind", "library")
        val followed = readTimes(KEY_FOLLOWED)
        root.optJSONArray("shows")?.let { shows ->
            for (i in 0 until shows.length()) {
                val o = shows.optJSONObject(i) ?: continue
                o.put("followedAt", followed[o.optString("url")] ?: o.optLong("addedAt"))
            }
        }
        root.put("removed", JSONObject().apply { readTimes(KEY_REMOVED).forEach { (url, at) -> put(url, at) } })
        root.put("deletedBookmarks", JSONArray(readIds().toList()))
        root.put("history", app.history.syncedJson())
        root.put("stats", app.stats.syncedJson())
        // Transcription (2.5): the service chosen and the keys, so the
        // account's other devices (the TV too) can transcribe.
        root.put(
            "transcription",
            JSONObject()
                .put("service", app.settings.transcriptService.value?.name ?: JSONObject.NULL)
                .put("at", app.settings.transcriptServiceAt)
                .put("keys", app.secrets.syncedJson())
        )
        return root.toString()
    }

    private suspend fun merge(remote: JSONObject, firstTime: Boolean) {
        val store = app.feedStore

        // Settings and queue: once, on this phone's first sign-in.
        if (firstTime) remote.optJSONObject("settings")?.let { app.backup.applySettings(it) }

        // Shows: the latest of following and unfollowing, by time.
        val localFollowed = readTimes(KEY_FOLLOWED)
        val localRemoved = readTimes(KEY_REMOVED)
        val remoteRemoved = remote.optJSONObject("removed")
        val remoteShows = remote.optJSONArray("shows") ?: JSONArray()
        val remoteFollowed = HashMap<String, Pair<Long, String>>()
        for (i in 0 until remoteShows.length()) {
            val o = remoteShows.optJSONObject(i) ?: continue
            val url = o.optString("url").takeIf { it.isNotBlank() } ?: continue
            remoteFollowed[url] = (o.optLong("followedAt").takeIf { it > 0 } ?: o.optLong("addedAt")) to o.optString("title")
        }
        val here = store.feeds.value.associateBy { it.url }
        val urls = remoteFollowed.keys + here.keys +
            (remoteRemoved?.keys()?.asSequence()?.toSet() ?: emptySet()) + localRemoved.keys
        val toFollow = mutableListOf<OpmlEntry>()
        val toDrop = mutableListOf<Feed>()
        val followTimes = HashMap<String, Long>()
        val dropTimes = HashMap<String, Long>()
        for (url in urls) {
            val followedAt = maxOf(
                localFollowed[url] ?: here[url]?.addedAt ?: 0L,
                remoteFollowed[url]?.first ?: 0L
            )
            val removedAt = maxOf(localRemoved[url] ?: 0L, remoteRemoved?.optLong(url) ?: 0L)
            val want = followedAt > removedAt
            val feed = here[url]
            if (want && feed == null) {
                toFollow += OpmlEntry(title = remoteFollowed[url]?.second.orEmpty(), url = url)
                followTimes[url] = followedAt
            } else if (!want && feed != null) {
                toDrop += feed
                dropTimes[url] = removedAt
            }
        }
        if (toFollow.isNotEmpty()) {
            store.importOpml(toFollow)
            store.clearImportProgress()
        }
        toDrop.forEach { store.unsubscribe(it) }
        // The journal keeps the account's times, not the moment this phone
        // caught up, so an unfollow made elsewhere meanwhile still wins.
        followTimes.forEach { (url, at) -> recordFollow(url, true, at) }
        dropTimes.forEach { (url, at) -> recordFollow(url, false, at) }

        // Show dates, marks and places.
        val dates = (0 until remoteShows.length()).mapNotNull { i ->
            val o = remoteShows.optJSONObject(i) ?: return@mapNotNull null
            o.optString("url") to (o.optLong("addedAt") to o.optLong("lastPlayedAt"))
        }.toMap()
        store.restoreShowDates(dates)
        // Folders: whichever device chose last; covers the same way, by
        // folder; Heard before dismissals from every device.
        store.restoreFolders(app.backup.savedFolders(remoteShows))
        app.backup.restoreFolderExtras(remote, pictures = false)
        val eps = remote.optJSONArray("episodes") ?: JSONArray()
        val progress = HashMap<String, SavedProgress>(eps.length())
        for (i in 0 until eps.length()) {
            val o = eps.optJSONObject(i) ?: continue
            val guid = o.optString("guid").takeIf { it.isNotBlank() } ?: continue
            progress[guid] = SavedProgress(o.optLong("position"), o.optLong("duration"), o.optBoolean("played"))
        }
        store.applyProgress(progress)

        // Bookmarks.
        val deleted = readIds()
        remote.optJSONArray("deletedBookmarks")?.let { a -> for (i in 0 until a.length()) deleted += a.optLong(i) }
        writeIds(deleted)
        val marks = remote.optJSONArray("bookmarks") ?: JSONArray()
        app.bookmarks.mergeSynced(
            (0 until marks.length()).mapNotNull { i ->
                val o = marks.optJSONObject(i) ?: return@mapNotNull null
                Bookmark(
                    id = o.optLong("id"),
                    guid = o.optString("guid").takeIf { it.isNotBlank() } ?: return@mapNotNull null,
                    positionMs = o.optLong("position"),
                    memo = o.optString("memo"),
                    createdAt = o.optLong("created"),
                    editedAt = o.optLong("edited", o.optLong("created"))
                )
            },
            deleted
        )

        // History and listening time: every device's, on every sync. A file a
        // 2.2 phone wrote last has neither, and changes nothing here.
        app.history.mergeSynced(remote.optJSONObject("history"))
        app.stats.mergeSynced(remote.optJSONObject("stats"))

        // Transcription (2.5): keys and the service, whichever was set last.
        remote.optJSONObject("transcription")?.let { t ->
            app.secrets.mergeSynced(t.optJSONObject("keys"))
            val at = t.optLong("at")
            val name = t.optString("service").takeIf { !t.isNull("service") && it.isNotBlank() }
            val service = name?.let { runCatching { TranscriptService.valueOf(it) }.getOrNull() }
            // A device that never chose takes the account's choice however
            // old it is (2.6.5): one chosen before choices were timed went
            // with "at" 0 and was never taken, so the key came without it.
            val neverChose = app.settings.transcriptService.value == null && app.settings.transcriptServiceAt == 0L
            if (at > app.settings.transcriptServiceAt || (neverChose && service != null)) {
                app.settings.setTranscriptService(service, maxOf(at, 1L))
            }
        }
        // Still never chosen, with exactly one service's key here: that one.
        if (app.settings.transcriptService.value == null && app.settings.transcriptServiceAt == 0L) {
            TranscriptService.entries.singleOrNull { app.secrets.has(SecretStore.keyFor(it)) }
                ?.let { app.settings.setTranscriptService(it, 1L) }
        }

        if (firstTime) {
            val queue = remote.optJSONArray("queue") ?: JSONArray()
            app.player.loadQueue((0 until queue.length()).mapNotNull { store.episodeByGuid(queue.optString(it)) })
        }
        store.flushNow()
    }

    /**
     * The covers chosen for shows (ShowArt). The library says which picture is
     * whose; the pictures are files in a folder of their own, so a sync only
     * moves the ones that are new. Those go up before the library that names
     * them does. One nothing here names any more is taken out once it's a few
     * days old: a younger one can be another device's, whose library isn't up
     * yet. With no cover ever chosen it asks for nothing.
     */
    private suspend fun syncCovers(token: String, remote: JSONArray?) {
        val art = app.showArt
        if ((remote == null || remote.length() == 0) && art.refs().length() == 0) return
        // Drive only lists what GlassCast made itself, so every picture in it is one of these.
        val there = list(token, "drive", "mimeType = 'image/jpeg' and trashed = false", 1000).filter { it.name.startsWith(ShowArt.PREFIX) }
        val byName = there.associateBy { it.name }
        art.merge(remote) { name -> byName[name]?.let { bytes("GET", "$API/files/${it.id}?alt=media", token).second } }
        val here = art.pictures()
        val missing = here.filterKeys { it !in byName }
        if (missing.isNotEmpty()) {
            val folder = coversFolder(token)
            for ((name, file) in missing) {
                val metadata = JSONObject()
                    .put("name", name).put("mimeType", "image/jpeg").put("parents", JSONArray().put(folder))
                    .put("description", "A podcast cover you chose in GlassCast.")
                create(token, metadata, "image/jpeg", withContext(Dispatchers.IO) { file.readBytes() })
            }
        }
        val old = System.currentTimeMillis() - 3 * DAY_MS
        there.filter { it.name !in here && (it.name.removeSuffix(".jpg").substringAfterLast('-').toLongOrNull() ?: Long.MAX_VALUE) < old }
            .forEach { runCatching { call("DELETE", "$API/files/${it.id}", token) } }
    }

    /** The folder the covers are in, in My Drive. It's made the first time there's one to keep. */
    private suspend fun coversFolder(token: String): String {
        val folder = "application/vnd.google-apps.folder"
        list(token, "drive", "name = '$COVERS_FOLDER' and mimeType = '$folder' and trashed = false", 1).firstOrNull()?.let { return it.id }
        val metadata = JSONObject().put("name", COVERS_FOLDER).put("mimeType", folder)
            .put("description", "The podcast covers you chose in GlassCast, so your other phones and your TV have them too.")
        return JSONObject(call("POST", "$API/files?fields=id", token, metadata.toString().toByteArray()).second).optString("id")
    }

    // ------------------------------------------------------------------ REST

    private data class RemoteFile(val id: String, val modifiedTime: String, val name: String)

    /**
     * The account's library files, newest first (normally one). `drive.file`
     * only ever lists files GlassCast made, on any of the project's clients.
     */
    private suspend fun listRemote(token: String): List<RemoteFile> =
        list(token, "drive", "name = '$FILE_NAME' and trashed = false", 20)

    private suspend fun list(token: String, spaces: String, query: String, size: Int): List<RemoteFile> {
        val q = URLEncoder.encode(query, "UTF-8")
        val fields = URLEncoder.encode("files(id,name,modifiedTime)", "UTF-8")
        val (_, body) = call("GET", "$API/files?spaces=$spaces&q=$q&fields=$fields&orderBy=modifiedTime%20desc&pageSize=$size", token)
        val files = JSONObject(body).optJSONArray("files") ?: JSONArray()
        return (0 until files.length()).mapNotNull { i ->
            val f = files.optJSONObject(i) ?: return@mapNotNull null
            RemoteFile(f.optString("id"), f.optString("modifiedTime"), f.optString("name"))
        }
    }

    /**
     * The library 1.8 to 2.0 kept in the hidden app folder, for an account
     * with no file in My Drive yet. Never asks: access to that folder is only
     * there for someone who gave it to an earlier version, and someone who
     * didn't has nothing in it. Null when there's none or it can't be read.
     */
    private suspend fun legacyLibrary(context: Context): String? = runCatching {
        val result = Identity.getAuthorizationClient(context).authorize(legacyRequest).await()
        val token = result.accessToken?.takeIf { !result.hasResolution() } ?: return@runCatching null
        list(token, "appDataFolder", "name = '$LEGACY_FILE_NAME'", 1).firstOrNull()?.let { download(token, it) }
    }.getOrNull()

    private suspend fun download(token: String, file: RemoteFile): String =
        call("GET", "$API/files/${file.id}?alt=media", token).second

    /** Writes the new document, then removes the old ones, so there's never a moment with none. */
    private suspend fun upload(token: String, json: String, old: List<RemoteFile>) {
        // In My Drive, where someone may come across it, so it says what it is.
        val metadata = JSONObject().apply {
            put("name", FILE_NAME)
            put("mimeType", "application/json")
            put("description", "GlassCast keeps your shows, progress, bookmarks and history here so they follow you to your other phones and your TV.")
        }
        val newId = create(token, metadata, "application/json; charset=UTF-8", json.toByteArray())
        old.filter { it.id != newId }.forEach { f -> runCatching { call("DELETE", "$API/files/${f.id}", token) } }
    }

    /** Makes a file of [content], described by [metadata]. Returns its id. */
    private suspend fun create(token: String, metadata: JSONObject, type: String, content: ByteArray): String {
        val boundary = "glasscast" + UUID.randomUUID().toString().replace("-", "")
        val body = ByteArrayOutputStream().apply {
            fun line(s: String) = write((s + "\r\n").toByteArray())
            line("--$boundary")
            line("Content-Type: application/json; charset=UTF-8")
            line("")
            line(metadata.toString())
            line("--$boundary")
            line("Content-Type: $type")
            line("")
            write(content)
            write("\r\n".toByteArray())
            line("--$boundary--")
        }.toByteArray()
        val (_, created) = call(
            "POST", "$UPLOAD/files?uploadType=multipart&fields=id", token,
            body = body, contentType = "multipart/related; boundary=$boundary"
        )
        return JSONObject(created).optString("id")
    }

    /** One request. Returns the status and the body as text; throws on anything but 2xx. */
    private suspend fun call(
        method: String,
        url: String,
        token: String,
        body: ByteArray? = null,
        contentType: String? = null
    ): Pair<Int, String> = bytes(method, url, token, body, contentType).let { (code, it) -> code to String(it, Charsets.UTF_8) }

    /** The same, for a picture. */
    private suspend fun bytes(
        method: String,
        url: String,
        token: String,
        body: ByteArray? = null,
        contentType: String? = null
    ): Pair<Int, ByteArray> = withContext(Dispatchers.IO) {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", contentType ?: "application/json")
                setFixedLengthStreamingMode(body.size)
            }
        }
        try {
            if (body != null) conn.outputStream.use { it.write(body) }
            val code = conn.responseCode
            if (code == 401) throw Unauthorized()
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val got = stream?.use { it.readBytes() } ?: ByteArray(0)
            if (code !in 200..299) error("Drive $code")
            code to got
        } finally {
            conn.disconnect()
        }
    }

    private companion object {
        const val SCOPE = "https://www.googleapis.com/auth/drive.file"
        const val LEGACY_SCOPE = "https://www.googleapis.com/auth/drive.appdata"
        const val API = "https://www.googleapis.com/drive/v3"
        const val UPLOAD = "https://www.googleapis.com/upload/drive/v3"
        const val FILE_NAME = "GlassCast library.json"
        const val COVERS_FOLDER = "GlassCast covers"
        const val LEGACY_FILE_NAME = "glasscast-library.json"
        const val KEY_SIGNED_IN = "signed_in"
        const val KEY_NAME = "name"
        const val KEY_EMAIL = "email"
        const val KEY_PHOTO = "photo"
        const val KEY_LAST_SYNC = "last_sync"
        const val KEY_SYNCED_ONCE = "synced_once"
        const val KEY_NEEDS_SIGN_IN = "needs_sign_in"
        const val KEY_FOLLOWED = "followed"
        const val KEY_REMOVED = "removed"
        const val KEY_DELETED_BOOKMARKS = "deleted_bookmarks"
        const val HOUR_MS = 60 * 60 * 1000L
        const val DAY_MS = 24 * HOUR_MS
    }
}

/** A Play services Task as a suspend call. */
private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { cont.resume(it) }
    addOnFailureListener { cont.resumeWithException(it) }
    addOnCanceledListener { cont.cancel() }
}
