package com.splitworse.app.data

import android.content.Context
import android.os.Build
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

/**
 * What the Firebase document config/app says about the latest version. You edit that
 * document by hand in the Firebase console when you share a new APK (see RELEASE.md).
 */
data class UpdateInfo(
    val latestCode: Long,
    val latestName: String,
    val minCode: Long,
    val url: String,
    val notes: String,
) {
    fun isNewer(current: Long) = latestCode > current
    fun mustUpdate(current: Long) = minCode > current
}

object UpdateCheck {
    fun currentVersionCode(context: Context): Long {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        return if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()
    }

    /** null if the document doesn't exist or can't be read (offline): never blocks the app. */
    suspend fun fetch(db: FirebaseFirestore): UpdateInfo? = runCatching {
        val d = db.collection("config").document("app").get().await()
        if (!d.exists()) return null
        UpdateInfo(
            latestCode = d.getLong("latestVersionCode") ?: 0L,
            latestName = d.getString("latestVersionName").orEmpty(),
            minCode = d.getLong("minVersionCode") ?: 0L,
            url = d.getString("downloadUrl").orEmpty(),
            notes = d.getString("notes").orEmpty(),
        )
    }.getOrNull()
}
