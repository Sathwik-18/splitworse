package com.splitworse.app

import android.app.Application
import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FirebaseFirestore
import com.splitworse.app.data.Backup
import com.splitworse.app.data.Keyring
import com.splitworse.app.data.Notifier
import com.splitworse.app.data.SyncWorker
import com.splitworse.app.domain.describe
import com.splitworse.app.data.OpLog
import com.splitworse.app.data.Profile
import com.splitworse.app.data.Repository
import com.splitworse.app.data.Sync
import com.splitworse.app.data.unb64
import kotlinx.coroutines.tasks.await
import java.io.File

/** Everything that exists while you're signed in and unlocked. */
class Session(val repo: Repository, val sync: Sync)

/**
 * Created once when the app starts. Decides which step you're on
 * (sign in → name → recovery passphrase → app) and holds the running session.
 */
class SplitworseApp : Application() {
    lateinit var profile: Profile
        private set
    lateinit var keyring: Keyring
        private set
    val auth: FirebaseAuth get() = FirebaseAuth.getInstance()
    val db: FirebaseFirestore get() = FirebaseFirestore.getInstance()
    val backup by lazy { Backup(db, keyring) }

    private val opsFile get() = File(filesDir, "ops.jsonl")

    @Volatile
    private var session: Session? = null
    val repo: Repository get() = session!!.repo
    val sync: Sync get() = session!!.sync

    override fun onCreate() {
        super.onCreate()
        profile = Profile(this)
        keyring = Keyring(File(filesDir, "keyring.bin"))
    }

    val uid: String? get() = auth.currentUser?.uid

    /** Which screen to show next. Starts the session once everything is ready. */
    fun nextRoute(): String {
        if (demo) return "groups"
        val uid = uid ?: return "signin"
        if (profile.name.isBlank()) return "onboarding"
        if (keyring.data?.uid != uid) return "recovery"
        startSession(uid)
        return "groups"
    }

    @Synchronized
    private fun startSession(uid: String) {
        if (session != null) return
        val keys = keyring.data!!
        OpLog.migratePlainIds(opsFile, profile.userId, uid) // Phase 1 data: "you" becomes your account
        val repo = Repository(OpLog(opsFile, keys.localKey.unb64()), uid, profile.deviceId)
        val sync = Sync(this, db, uid, keyring, backup, repo) { ops -> notifyAbout(repo, ops) }
        session = Session(repo, sync)
        sync.start()
        SyncWorker.schedule(this)
    }

    /**
     * Test builds only: a local demo with sample groups so every screen can be looked at
     * without signing in. Nothing is uploaded (sync is never started). Release builds can't enter it.
     */
    var demo = false
        private set

    @Synchronized
    fun startDemo() {
        if ((applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) == 0 || session != null) return
        demo = true
        if (profile.name.isBlank()) profile.name = "Sam"
        val repo = Repository(OpLog(File(filesDir, "demo-ops.jsonl"), ByteArray(32) { 7 }), "demo-me", profile.deviceId)
        session = Session(repo, Sync(this, db, "demo-me", keyring, backup, repo) { })
        if (repo.state.value.groups.isEmpty()) com.splitworse.app.data.DemoData.seed(repo)
    }

    /** True while the app is on screen (no notifications then; you can see the changes). */
    @Volatile
    var inForeground = false

    private fun notifyAbout(repo: Repository, ops: List<com.splitworse.app.data.Op>) {
        if (inForeground || ops.isEmpty()) return
        val state = repo.state.value
        Notifier.show(this, ops.mapNotNull { op -> state.groups[op.groupId]?.let { describe(op, it, repo.me) } })
    }

    /** Opens Google's account picker and signs in to Firebase with the chosen account. */
    suspend fun signInWithGoogle(activityContext: Context) {
        val option = GetSignInWithGoogleOption.Builder(getString(R.string.default_web_client_id)).build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        val credential = CredentialManager.create(activityContext).getCredential(activityContext, request).credential
        require(credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            "Unexpected sign-in result"
        }
        val google = GoogleIdTokenCredential.createFrom(credential.data)
        auth.signInWithCredential(GoogleAuthProvider.getCredential(google.idToken, null)).await()
        if (profile.name.isBlank()) profile.name = google.displayName.orEmpty()
    }

    /** Signs out and removes this phone's copy of everything. Data stays safe (encrypted) in the cloud. */
    suspend fun signOut() {
        session?.sync?.stop()
        session = null
        SyncWorker.cancel(this)
        auth.signOut()
        runCatching { CredentialManager.create(this).clearCredentialState(ClearCredentialStateRequest()) }
        keyring.wipe()
        opsFile.delete()
        File(filesDir, "pushed.txt").delete()
        getSharedPreferences("sync", MODE_PRIVATE).edit().clear().apply()
        runCatching { db.clearPersistence() } // only works while no listeners are open; best effort
    }
}

val Context.app: SplitworseApp get() = applicationContext as SplitworseApp
