# Split app — v1 spec

Working name: **Split** (rename any time). Android only, shared as an APK with friends.

---

## 1. Goals

- Same core job as Splitwise: track who paid what on trips and in groups, and who owes whom.
- **No limits, no ads, no tracking.**
- **Private:** everything is end-to-end encrypted. Firebase only stores scrambled data.
- **Local-first:** the phone holds the real data and works fully offline. Firebase is just a mailbox between phones.
- **Free to run:** Firebase Spark plan, no card, no server code.

## 2. Decisions so far

| Area | Decision |
|---|---|
| Platform | Android only (Android 9+), sideloaded APK |
| Backend | Firebase **Spark** (free): Auth + Firestore. No Cloud Functions |
| Sign-in | Google account |
| Privacy | End-to-end encrypted, one key per group |
| Currency | ₹ INR only (amount stored with a currency code so v2 can add more) |
| Groups | Any size or type (trip, home, couple, other). Built for 2–20 people |
| Notifications | Live while the app is open; background check every ~15 min with a local notification. No server push |
| UI | Familiar Splitwise-style **layout and flow**, with our own colours, icons, logo and name |
| Builder | You have no Android experience: I write the code and explain each part; you run it and test it on your phone |

## 3. Tech stack

| Layer | Choice | Why |
|---|---|---|
| Language | Kotlin | Standard for Android |
| UI | Jetpack Compose + Material 3 | Modern, less code. Splitwise uses it too |
| Navigation | Navigation Compose | Official, simple |
| App wiring | Hilt | Standard dependency injection |
| Local database | Room + SQLCipher (encrypted SQLite) | Real data store on the phone, encrypted at rest |
| Background work | WorkManager | Sync + 15-min background check |
| Sign-in | Firebase Auth + Credential Manager (Google) | One-tap Google sign-in |
| Sync mailbox | Cloud Firestore | Live listeners, offline cache, free tier |
| Encryption | Google Tink (AES-256-GCM) | Proven, hard to misuse |
| Passphrase key | Argon2id (`argon2kt`) | Turns the recovery passphrase into a key and makes guessing slow |
| Key storage on phone | Android Keystore | Hardware-backed |
| Charts | Vico | Compose-native, free |
| Serialization | kotlinx.serialization | Encodes the change records |
| QR codes | ZXing (generate) + ML Kit barcode (scan) | For group invites |

Left out on purpose (Splitwise has these): ads, analytics/AWS, Crashlytics, Remote Config, Plaid/banking, cards/wallets, OCR.

## 4. Features

### v1
**Account**
- Google sign-in
- Profile: name, photo (from Google), **UPI ID** (optional, for settle-up)
- Recovery passphrase setup (see §7)
- Sign out

**Groups**
- Create a group: name, type (Trip / Home / Couple / Other), optional trip dates
- Invite by **link** (WhatsApp etc.) or **QR code**
- **Placeholder members:** add "Ravi" before Ravi has the app; Ravi claims that spot when he joins
- Leave group; remove member (only when their balance is 0); rename; delete group (soft delete, can restore)
- Group-level option "simplify debts" (on by default)

**Friends (1-to-1)**
- Expenses with one person outside a group. Under the hood this is a hidden 2-person group, so it reuses everything

**Expenses**
- Description, amount (₹), date, category, notes
- **Paid by:** one person or several (with amounts)
- **Split:** equally (pick who's included), exact amounts, percentages, shares (2:1:1), adjustments (+/− on top of equal)
- Edit, delete, **restore deleted**
- Live check while typing: "₹50 left to assign"

**Balances and settling**
- Per group: who owes whom (simplified)
- Per friend: across all groups
- Home: total "you owe / you are owed"
- **Settle up:** record a payment (cash/UPI/other). The "Pay via UPI" button opens GPay/PhonePe/Paytm with the amount and the person's UPI ID filled in (`upi://pay`). Free, no payment API
- "Show the math": tap a balance to see which expenses make it up

**Social**
- **Comments** on each expense
- **Activity feed:** who added, edited, deleted or settled what, and when
- Notifications (local): "Ravi added Dinner ₹1,200 in Goa Trip"

**Insights**
- **Charts:** spending by category, by person, over time (per group and overall)
- **Search** across all expenses (done on the phone)
- **Export** a group to CSV

**App**
- Works fully offline; syncs when back online
- Light/dark theme
- "New version available" check (see §11)

### v2 (later)
- Multiple currencies + conversion
- Recurring expenses (rent etc.)
- Shared kitty / pool
- Receipt scanning + itemization
- Biometric app lock
- Instant push notifications (needs the Blaze plan)
- Budgets per trip, "close trip" summary

## 5. Screens

Bottom tabs, like Splitwise:

1. **Groups** (home): total balance banner at the top; list of groups showing "you owe ₹X / you're owed ₹Y / settled up"; floating "+" to add an expense
2. **Friends:** list of people with net balance per person
3. **Activity:** feed of everything across groups
4. **Account:** profile, UPI ID, recovery passphrase, theme, export, about/version

Other screens:
- **Sign-in:** Google button
- **Recovery setup / restore:** set a passphrase, or enter it on a new phone
- **Group detail:** balances strip, expenses list grouped by month, buttons for Settle up / Balances / Charts / Invite
- **Group settings:** name, type, dates, members, simplify-debts switch, leave/delete
- **Invite:** QR code + "Share link" button
- **Join:** opened from a link or QR scan: "Join Goa Trip?" plus "Are you one of these placeholders?"
- **Add / edit expense:** amount, description, category, date; "Paid by ___ and split ___" row opens the next two screens
- **Paid-by picker:** single or multiple payers
- **Split picker:** tabs for Equal / Exact / % / Shares / Adjust
- **Expense detail:** breakdown per person, comments thread, edit/delete
- **Settle up:** pick who pays whom, amount, method; "Pay via UPI" button
- **Balances:** full who-owes-whom list for the group, with "show the math"
- **Charts:** category donut, per-person bars, timeline
- **Search**

Visual identity (our own): pick a primary colour that isn't Splitwise green (e.g. indigo or deep teal), green/red only for owe/owed, rounded cards, our own icon set (Material Symbols) and logo. I'll mock up 3–4 screens before building.

## 6. Data model

### Money rules
- Store all amounts as **whole paise** (`Long`): ₹12.50 = `1250`. Never use decimals for money.
- When a split doesn't divide evenly (₹100 ÷ 3 = 3333 + 3333 + 3334 paise), the leftover paise go to members in a fixed order (sorted by member ID), so every phone gets exactly the same result.

### Change records ("ops")
Every change is an immutable record. Phones only ever add records, never edit them. Balances are computed from the records.

```
Op {
  id: UUID
  groupId
  type: CreateGroup | UpdateGroup | AddMember | AddPlaceholder | ClaimPlaceholder |
        RemoveMember | AddExpense | EditExpense | DeleteExpense | RestoreExpense |
        AddPayment | DeletePayment | AddComment | DeleteComment | UpdateProfile
  author: memberId
  clock: hybrid logical clock (time + counter + deviceId) → total order
  body: type-specific fields
}
```
- Editing an expense = a new `EditExpense` op. The latest clock wins per expense, and the feed shows the history.
- Delete = a `DeleteExpense` op (soft delete), so restore is just another op.

### On the phone (Room, encrypted)
- `ops`: every record, decrypted
- Tables built from the ops for fast screens: `groups`, `members`, `expenses`, `expense_shares`, `payments`, `comments`
- `group_keys`: group key versions, locked by the Keystore
- `sync_state`: last synced position per group
- `outbox`: ops created offline, waiting to upload

### In Firestore (only scrambled data plus the minimum metadata)
```
users/{uid}
  recoverySalt, wrappedGroupKeys: { groupId: ciphertext }   ← locked by the passphrase key

groups/{groupId}
  createdBy, createdAt, keyVersion
  members/{uid}        { joinedAt, inviteId }               ← only "uid X is in group Y"
  invites/{inviteId}   { createdBy, expiresAt }             ← no key here
  ops/{opId}           { cipher, nonce, keyVersion, authorUid, serverTime }
```

### Security rules (outline)
- Read anything in `groups/{g}` only if `members/{yourUid}` exists.
- Create an op only as yourself (`authorUid == auth.uid`), only if you're a member. **Ops can never be edited or deleted.**
- Join: you may create `members/{yourUid}` only if the `inviteId` you present exists under that group and hasn't expired.
- `users/{uid}` is readable and writable only by that same user.

## 7. Encryption and key flows

**Create a group:** the phone makes a random 256-bit group key (version 1), keeps it in the Keystore, and adds it to your passphrase-locked backup in `users/{uid}`.

**Invite:** the phone creates `invites/{inviteId}` with a 7-day expiry, then builds
`https://<our-domain>/join/{groupId}/{inviteId}#k=<groupKey>` (also shown as a QR code).
The part after `#` is **never sent to any server**: browsers and Android keep it on the phone.

**Join:** the friend opens the link → signs in with Google → their phone writes `members/{uid}` with the inviteId → reads the key from the `#` part → downloads and decrypts all ops → offers "Are you placeholder 'Ravi'?" → saves the key to their own backup.

**Recovery passphrase** (instead of the 6-digit PIN I mentioned before):
A 6-digit PIN has only a million combinations. Anyone with access to the Firestore data, including the project owner, could try them all offline in hours. So v1 uses either:
- a **passphrase** (at least 4 words or 12 characters), or
- a generated **recovery code** like `RAVEN-7Q2M-LOTUS-9XKD` that you save in Google Password Manager or as a screenshot.
Argon2id turns it into a key, which locks your group keys in `users/{uid}`.

**New phone:** sign in with Google → enter the passphrase → all group keys unlock → full history downloads.
**Forgot the passphrase:** set a new one and ask any friend in each group to re-invite you. You get everything back.

**Remove a member:** a new key (version n+1) is made and shared with the remaining members via their key backups and a key-update op encrypted with the old key. New ops use the new key. The removed person keeps what they had already seen.

**Firebase can see:** which accounts are in which group, how many changes and when. **It cannot see:** names of expenses, amounts, comments, balances, placeholder names, UPI IDs.

## 8. Sync

1. New op → saved in the local DB right away (the screen updates instantly) → encrypted → put in `outbox`.
2. Outbox uploads when online (WorkManager retries with backoff).
3. **App open:** a Firestore live listener on `groups/{g}/ops` for each group, so others' changes arrive in about a second.
4. **App closed:** WorkManager runs every ~15 min: fetch ops newer than the last sync, decrypt, update the DB, show local notifications for others' changes.
5. Applying an op is idempotent (same op twice = no change), and ordering uses the hybrid clock, so phones always end up identical.
6. Xiaomi/Oppo/Vivo: a one-time prompt to set Battery → "No restrictions" so step 4 runs.

## 9. Balances and simplify debts

- For each member: **net = total paid − total owed share + payments sent − payments received**, in paise. All nets add up to 0.
- **Simplify debts** (greedy): repeatedly match the person who owes the most with the person owed the most, transfer the smaller amount, repeat. That gives at most n−1 payments.
- With simplify off: show the raw pairwise balances.
- "Show the math" lists each expense or payment that contributes to a pair's balance.

## 10. Notifications

- Local notifications only, built on the phone after decrypting, so the text stays private.
- Example: "Ravi added *Dinner* ₹1,200 · Goa Trip", "Asha commented on *Cab*", "Ravi paid you ₹500".
- Grouped per group; tapping opens that expense.
- No notifications for your own changes.

## 11. Distribution and updates

- **Release signing key:** created once and **backed up in 2 places**. If it's lost, friends must uninstall and reinstall the app (their data comes back via the passphrase, but it's annoying).
- **Sharing:** **Firebase App Distribution** (free on Spark). Friends get an email invite, install, and get notified of new builds. Or simply send the APK over WhatsApp.
- **In-app check:** the app reads a small `config/app` doc (`latestVersion`, `downloadUrl`, `minVersion`) and shows "Update available". If `minVersion` is higher than the installed version, it blocks use until updated, so out-of-date phones never write ops in an old format.
- Friends need to allow "Install unknown apps" once for the app they install from (WhatsApp / Files / App Tester).

## 12. Build phases

Each phase ends with something you can try on your phone.

| Phase | What gets built | You can… |
|---|---|---|
| **0. Setup** | Android Studio, a new project, run "Hello" on your phone | See your first app running |
| **1. Core on one phone** | Groups, members, placeholders, add/edit/delete expense with all split types, balances, simplify, settle up. Local DB only | Track a whole trip on your own phone |
| **2. Accounts + encryption + sync** | Google sign-in, group keys, op log, Firestore, invite link/QR, join, recovery passphrase | Add a friend and see each other's expenses live |
| **3. Social** | Comments, activity feed, background check + notifications, restore deleted, remove member + new key | Use it for real with friends |
| **4. Polish + release** | Charts, search, CSV export, UPI pay button, update check, app icon, dark mode, signed release, App Distribution | Share v1 with the group |

Phase 1 is deliberately offline-only. It gets all the money logic right and tested before adding encryption and syncing.

## 13. What you need to do (setup)

1. Install **Android Studio** (free, ~3 GB download, ~10 GB with SDK). Your Mac has plenty of space.
2. Create a **Firebase project** (free, Spark) with your Google account. I'll walk you through each click.
3. Register the app in Firebase and add your debug key's SHA-1 fingerprint (needed for Google sign-in). I'll give you the exact command.
4. Keep your phone's USB debugging on. **Swap the USB cable**: the current one drops large transfers, and installing the app from Android Studio needs a stable link. Wi-Fi debugging also works.

## 14. Risks and open points

- **Passphrase friction:** people forget them. Mitigated by "friends can re-invite you".
- **Background limits on Chinese-brand phones** delay notifications. Mitigated by the battery prompt.
- **Old app versions writing old op formats.** Mitigated by a format version on every op plus `minVersion` blocking.
- **Firestore security rules** are the only server-side protection, so they get their own tests (Firebase Emulator) in phase 2.
- **Name and logo:** to decide; must not use "Splitwise" or anything that looks like their logo.
