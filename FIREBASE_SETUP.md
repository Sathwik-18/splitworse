# Firebase setup (one time, ~10 minutes)

Free Spark plan. No card needed. Use your own Google account.

## 1. Create the project
1. Open **console.firebase.google.com** → **Create a project**.
2. Name: `Splitworse` → Continue.
3. **Turn OFF Google Analytics** (we don't track anyone) → **Create project**.

## 2. Turn on Google sign-in
1. Left menu → **Build → Authentication** → **Get started**.
2. **Sign-in method** tab → **Google** → switch **Enable** on.
3. Pick your email as the support email → **Save**.

## 3. Register the Android app
(Do this *after* step 2, so the config file includes the sign-in settings.)
1. Project Overview (home icon, top left) → click the **Android** icon ("Add app").
2. Android package name: `com.splitworse.app`
3. App nickname: `Splitworse`
4. Debug signing certificate SHA-1:
   ```
   ED:CA:73:10:14:61:E7:B6:92:88:22:20:4C:97:11:0C:37:07:1E:B6
   ```
5. **Register app** → **Download google-services.json**.
6. Move that file into **`Desktop/splitworse/app/`** (next to `build.gradle.kts`, replacing the placeholder one there).
7. Skip the remaining "Add Firebase SDK" steps (already done) → **Continue to console**.

## 4. Create the database
1. Left menu → **Build → Firestore Database** → **Create database**.
2. Edition **Standard** if asked. Location: **asia-south1 (Mumbai)** → Next.
3. Choose **Start in production mode** → **Create**.
4. Open the **Rules** tab, delete everything in the editor, paste the whole contents of
   `Desktop/splitworse/firestore.rules`, then click **Publish**.

## 5. Tell Claude "Firebase done"
Claude then builds the APK with your config.

---
Notes
- Location can't be changed later; Mumbai is closest for India.
- When we make a release build (Phase 4), its SHA-1 also gets added in
  Project settings → Your apps → Add fingerprint.
