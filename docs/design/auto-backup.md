# Automatic encrypted cloud backup (design lead spec, approved by the owner 20 Oct 2026)

**Approve option A: opt-in automatic encrypted backups, initially on Android.** Keep all three manual slots and add one dedicated automatic slot. Prepare backups only while the vault is unlocked; after locking, upload only ciphertext already prepared.

The specification below is based on the repository implementation. No application changes or tests were performed.

**1. Cryptography and local storage**

Store a **password-derived encryption key**, sealed by a dedicated hardware-backed key. Do not retain the password or a permanent v2 payload key.

On enablement:

1. Accept and confirm a backup password using the existing minimum-12-character policy.
2. Generate a random 16-byte salt.
3. Derive a 32-byte key with the existing Argon2id v1.3 parameters: 64 MiB memory, three passes, one lane.
4. Seal this record using a dedicated, generation-scoped `auto-backup.v1` platform protector:

   ```text
   record version
   purpose = automatic backup
   Firebase UID
   vault generation + vaultId + dekId
   enrollment ID
   KDF identifiers and parameters
   salt
   derived key
   ```

5. Verify the seal/unseal round trip before committing the record atomically.
6. Clear password bytes and temporary key material.

The Android protector must use the existing `AndroidKeystoreProtector` implementation with **RequireHardware**: StrongBox preferred, hardware-backed TEE accepted, software and unknown levels refused in release. Use a separate alias from the PIN envelope and biometric keys, allowing automatic-backup credentials to be erased independently.

Store the sealed record in private, no-backup storage. Never include it, enrollment state, or queued-upload metadata in a `.dftar` payload. The feature-facing API must require a current unlocked vault session before unsealing the derived key.

The derived key is effectively a backup-decryption credential. Keep its lifetime in memory bounded to preparation, and clear it on completion, cancellation, lock and account changes. It must never become an alternative forgot-PIN unlock mechanism.

**Container compatibility**

Keep the binary v1/v2 layouts and existing restore readers unchanged:

| Vault state | Automatic export |
|---|---|
| No recovery key | v1: encrypt the payload with the cached derived key; generate a fresh 24-byte payload nonce. |
| Recovery key present | v2: generate a fresh random 32-byte backup key, fresh payload nonce and fresh wrapping nonce. Wrap the backup key under the cached derived key and seal it to the current recovery public key. |

Preserve the existing associated-data boundaries exactly: v1’s 68-byte header; v2’s 64-byte prefix for password wrapping and complete 221-byte header for payload encryption.

**The salt is reused within one automatic-backup enrollment.** This is an intentional exception to the current “fresh salt per export” writer policy, not a format change. A cached Argon2id result cannot support a new arbitrary salt while remaining decryptable with the original password. Manual exports retain fresh salts.

Generate a new salt and derived key whenever automatic backup is re-enabled or its password changes. Never change the salt while retaining the old derived key. Libsodium documents the derivation inputs required to reproduce a key and supports random nonces for XChaCha20-Poly1305. [Password derivation](https://doc.libsodium.org/password_hashing/default_phf), [XChaCha20-Poly1305](https://doc.libsodium.org/secret-key_cryptography/aead/chacha20-poly1305/xchacha20-poly1305_construction).

Salt reuse means captured backups from the same enrollment share one password-guessing target; compromise of the cached derived key exposes that enrollment’s captured backups. Hardware sealing protects the stored credential, but does not provide forward secrecy.

**Recovery lookup must fail closed.** The current binding in [BackupModule.kt](shared/src/commonMain/kotlin/com/mk/daftar/di/BackupModule.kt) converts a failed recovery-public-key read into `null`. Replace that with a typed result: confirmed absence permits v1; a read/unseal failure stops preparation. Never silently omit recovery protection.

**Credential and account transitions**

| Event | Required behavior |
|---|---|
| Normal PIN change | Continue automatic backup. The DEK, vault identity and dedicated protector remain unchanged. Do not bind enrollment to the PIN envelope’s changing revision. |
| Same-device PIN recovery | Retain enrollment; resume only after successful recovery and an unlocked session. |
| Recovery-key creation or rotation | Invalidate queued files prepared under the previous recovery state; prepare a new snapshot with the current public key. Existing cloud/manual files retain their original recovery requirements until replaced. |
| Biometric enrollment, removal or invalidation | No change to the automatic-backup credential. Its protector must not depend on biometric enrollment. Existing vault-unlock behavior still applies. |
| Hardware key missing or invalidated | Stop automatic backup and require setup again after legitimate vault access. Never silently generate a replacement to open an existing sealed record. |
| Explicit sign-out or account switch | Disable locally, invalidate outstanding work, erase the sealed credential and queued files. Keep uploaded backups. Signing in again does not re-enable it. |
| Cloud-account deletion | Stop automatic work first. Delete all four cloud slots atomically with the deleting marker, then finish existing account deletion. Failure must not restart uploads. |
| Restore replacing the vault, reset or new installation | Automatic backup starts off. Erase the previous generation’s enrollment and queue. Never upload a newly created empty vault over an existing automatic copy. |
| Automatic-backup password change | Verify the current app PIN, accept and confirm the new password, create a new salt/key enrollment, discard unsent old-enrollment files, and schedule a replacement immediately. Previous files still require their original password or recovery key. |

Call the action **“Change automatic backup password”**. There is no existing global password that can retroactively change every manual backup.

An upload already submitted may finish during disabling or sign-out. Serialize operations and reject stale callbacks, but do not claim coroutine cancellation retracts a server commit.

**2. Preparation, upload and retry policy**

**Platform scope:** automatic creation on Android in this phase. Desktop gains listing, download and deletion support for the automatic slot; its uploads remain manual. iOS cloud availability remains unchanged.

**Scheduling:** use an application-owned coordinator and a durable encrypted queue. **No WorkManager, foreground service, alarms or new permissions in this phase.** Background upload is best effort; interrupted work resumes when Daftar next runs. This limitation must appear during enablement.

Separate preparation from transmission:

- After a successful committed edit, immediately request preparation on a background dispatcher. Coalesce overlapping requests into the latest snapshot.
- Prepare only while the vault is open. Never wait five minutes before preparing the ciphertext.
- Upload after **five minutes without another relevant edit**.
- On backgrounding, attempt an immediate upload of the latest completed staged file, subject to rate limits.
- Cover and lock immediately using the existing lifecycle path. Do not delay database closure or retain a plaintext snapshot to finish preparation.
- If locking interrupts preparation, leave changes pending and rebuild after the next unlock.
- An already completed encrypted file may upload while the vault is locked. The uploader must have no capability to read the database or unseal the cached key.

Relevant changes include additions, edits and deletions of assets, investments, notes, zakat records, manual prices and backed-up preferences. Recovery-key changes also invalidate the prepared file. Draft typing, navigation, biometric settings, screen masking and automatic price-cache refreshes do not independently trigger uploads.

Use durable change tracking:

- Increment a backup-content revision in the same database transaction as a relevant mutation.
- Track backed-up preferences with a separate committed revision.
- Capture those revisions with their snapshot reads.
- Persist the revisions represented by each staged and confirmed backup.
- A successful upload clears only the changes included in that snapshot. Later edits remain pending.
- On unlock, compare revisions and recover missed work after crashes. Do not rely solely on in-memory events.

The existing snapshot reader provides a database transaction plus a separate committed preferences read; preserve that distinction rather than claiming a single transaction across both stores.

**Queue rules**

Keep at most one immutable in-flight file and one latest pending replacement, both encrypted and stored atomically in no-backup storage. Metadata contains UID, vault/enrollment identity, source revisions, snapshot time, backup ID, ciphertext digest and retry state—never record contents.

At process start:

- Reconcile a previously uncertain upload.
- Retry an eligible staged file only for its original signed-in UID and current enrollment.
- Wait for unlock if a new snapshot is required.
- Do not upload merely because the app opened when no relevant changes exist.

Delete files after acknowledged success, supersession, disabling, sign-out or vault replacement. Clean abandoned temporary files on startup.

**Network, battery and limits**

- Allow Wi-Fi and mobile data; each complete file is capped at 768 KiB.
- No charging requirement. Defer automatic background attempts during battery saver or below 15% battery when unplugged.
- Minimum **five minutes between automatic upload dispatches**. Backgrounding bypasses the edit debounce, not this interval.
- Maximum **12 automatic uploads or possibly committed uploads per rolling 24 hours**, plus at most **24 network attempts** in that period.
- Persist budgets per installation and UID across process restarts, toggling and sign-out. Re-enabling must not reset them.
- The existing explicit manual-upload flow remains available.

These are client safeguards, not a project-wide quota guarantee. Each normal upload currently writes the slot and control document: at least two document writes. Firestore’s free quotas are shared, including 20,000 writes/day, 50,000 reads/day, 1 GiB storage and 10 GiB/month outbound transfer. [Firestore pricing](https://firebase.google.com/docs/firestore/pricing).

The automatic transaction must read only control plus `auto`; do not invoke the three-manual-slot planner or reload every ciphertext after each automatic upload. Monitor bandwidth as well as write counts during testing.

**Failures**

- Offline: retain the latest pending state; retry on connectivity return while the process runs, or next launch.
- Transient failure: retry after 1, 5, 15 and then 60 minutes, with up to 20% added jitter; respect the five-minute dispatch floor.
- Shared quota exhausted: pause for at least 24 hours; retain pending changes.
- Authentication refusal: pause until explicit sign-in.
- Oversize: reject the **complete `.dftar` file above 786,432 bytes**, before any replacement write. Keep the previous cloud copy. Offer encrypted local export; retry preparation after content changes.
- Corrupt or unavailable recovery/key material: pause; never downgrade encryption.
- Unknown commit: reconcile using the same backup ID and bytes before sending anything newer. Never mark it successful merely because the request was dispatched.

If edits arrive during upload, show the successful upload time **and** that newer changes remain pending.

**3. Slots, rules and concurrent devices**

**Increase retention deliberately to four fixed slots:**

```text
users/{uid}/backups/0       manual
users/{uid}/backups/1       manual
users/{uid}/backups/2       manual
users/{uid}/backups/auto    automatic
```

This preserves every existing manual backup. Automatic uploads replace only `auto`; manual uploads continue rotating only `0`, `1`, `2`. Maximum ciphertext storage becomes 3 MiB per account before overhead.

Introduce a typed slot identifier instead of changing `SLOT_COUNT` to four and accidentally feeding automatic backups into `CloudSlotPlanner`.

In [firestore.rules](docs/firebase/firestore.rules):

- Allow exactly `0`, `1`, `2`, `auto`; deny every other path.
- Retain owner checks, exact field allowlists, byte bounds, server timestamps and atomic control-revision checks.
- Keep cloud document `formatVersion = 1`. It describes the Firestore layout, not the inner `.dftar` container version.
- Require that all four slots are absent after an account transitions to `deleting`.
- Update account deletion and administrative cleanup to include `auto`.

That deletion condition makes an old client’s three-slot deletion fail atomically when an automatic copy exists, instead of leaving an orphan while claiming completion. Old manual uploads can continue safely.

**One automatic writer per account, with conflict detection.** Do not silently alternate backups from divergent devices:

- Persist the last acknowledged automatic backup ID locally.
- Every automatic write transaction compares the current `auto.backupId` with that expected ID.
- An unexpected replacement or deletion pauses automatic backup.
- Enabling on another installation requires explicit confirmation before replacing the existing automatic copy.
- The former installation then detects the changed ID and stops.
- No new device identifier needs to be uploaded.

Use the same comparison for queued retries, including after long offline periods. Account revision changes caused by manual backups must not themselves count as an automatic-writer conflict.

Restore lists all four backups by descending server `createdAt`, with a deterministic tie-breaker and unknown timestamps last. Label the automatic row **“Automatic backup”**, manual rows **“Manual backup”**. Display **upload time** accurately; after decrypting, the restore preview can additionally show the authenticated snapshot time.

**4. Screen behavior and copy**

Keep the existing cloud screen, theme, components and spacing. Place the automatic-backup switch immediately below the signed-in account information, followed by its status, then the manual-upload action and saved-backup list. Use ordinary olive/ink styling; brass remains reserved for gold.

Show the switch only in Android’s unlocked `SETTINGS` mode with cloud services available. It is off by default.

**First enablement**

1. Require sign-in and a successful listing.
2. Explain automatic uploads, device credential storage, mobile-data use and interruption behavior.
3. Ask for the backup password and confirmation. Explain that this password applies to future automatic backups; it need not match older manual files.
4. If `auto` already exists, show its upload date and require explicit replacement confirmation. Offer restore before replacement.
5. Seal and verify the credential, then prepare and request the first upload immediately.
6. The switch can become enabled with **“First backup pending”**. Show success only after server acknowledgement.

Suggested explanatory copy:

**English**

> After you turn this on, Daftar uploads an encrypted backup about five minutes after your last saved change, or when you leave the app. Uploads may use mobile data. Your device securely stores a key derived from your backup password. Keep the password: you will need it to restore on another device. If Android stops Daftar, pending uploads resume when you open it again.

**Arabic**

> بعد التفعيل، يرفع «دفتر» نسخة مشفّرة بعد نحو خمس دقائق من آخر تغيير محفوظ، أو عند مغادرة التطبيق. قد يستخدم الرفع بيانات الهاتف. يحتفظ جهازك بأمان بمفتاح مشتق من كلمة مرور النسخ الاحتياطي. احتفظ بكلمة المرور، فستحتاج إليها للاستعادة على جهاز آخر. إذا أوقف أندرويد التطبيق، يُستأنف رفع النسخ المعلّقة عند فتحه مجددًا.

The timing explanation has a secondary line: **“Connection, battery and usage limits may delay uploads.”** / **«قد يتأخر الرفع بسبب الاتصال أو البطارية أو حدود الاستخدام.»**

Use these strings:

| Purpose | English | Arabic |
|---|---|---|
| Switch | Automatic encrypted backup | النسخ الاحتياطي المشفّر تلقائيًا |
| Scope note | From this device | من هذا الجهاز |
| Enable action | Enable automatic backup | تفعيل النسخ التلقائي |
| First pending | First automatic backup pending | أول نسخة تلقائية قيد الانتظار |
| Saved | Last automatic backup: %1$s | آخر نسخة تلقائية: ⁦%1$s⁩ |
| Dirty | Changes waiting to be backed up | تغييرات بانتظار النسخ الاحتياطي |
| Preparing | Preparing encrypted backup… | جارٍ تجهيز نسخة مشفّرة… |
| Uploading | Uploading encrypted backup… | جارٍ رفع نسخة مشفّرة… |
| Offline | Waiting for a connection | بانتظار الاتصال بالإنترنت |
| Needs unlock | Unlock Daftar to prepare your latest changes | افتح قفل «دفتر» لتجهيز آخر تغييراتك |
| Failure | Automatic backup failed. Your records are still on this device. | تعذّر النسخ التلقائي. ما زالت سجلاتك محفوظة على هذا الجهاز. |
| Daily limit | Automatic backup limit reached. Changes remain pending. | تم بلوغ حد النسخ التلقائي. التغييرات ما زالت قيد الانتظار. |
| Oversize | Backup exceeds the cloud size limit. Export an encrypted file. | تتجاوز النسخة حد الحجم السحابي. صدّر ملفًا مشفّرًا. |
| Other writer | Automatic backup changed on another device. Review before continuing. | تغيّرت النسخة التلقائية من جهاز آخر. راجعها قبل المتابعة. |
| Off | Automatic backup is off | النسخ التلقائي متوقف |

Keep the last successful time visible alongside pending/error states. Never replace it with a vague “Protected” or “Up to date” badge while revisions remain pending. Status changes must be accessible without exposing financial content.

**Disabling:** switch off immediately; erase the sealed credential and unsent queue. Keep the cloud copy.

Confirmation message after disabling:

- EN: “Automatic backup is off. Your last uploaded copy is still available.”
- AR: «النسخ التلقائي متوقف. ما زالت آخر نسخة مرفوعة متاحة.»

Deleting that copy is a separate destructive action. If automatic backup is enabled locally, its delete confirmation must also turn it off, preventing immediate recreation.

Update retention copy:

- EN: “Keeps three manual backups and one automatic backup. A new manual backup replaces the oldest manual copy.”
- AR: «نحتفظ بثلاث نسخ يدوية ونسخة تلقائية واحدة. النسخة اليدوية الجديدة تستبدل أقدم نسخة يدوية.»

**Forgot-PIN cloud restore:** retain the current restore-only mode. Show the same newest-first list and automatic label, without switches or upload actions. Never use the cached automatic-backup key to bypass password entry.

Replace the current password-only guidance:

- EN: “Choose a backup to restore. Signing in gives access to the encrypted file. Open it with its backup password, or the recovery key if that backup supports it. Changes made after the backup are not included.”
- AR: «اختر نسخة لاستعادتها. يتيح تسجيل الدخول الوصول إلى الملف المشفّر. افتحه بكلمة مرور النسخة، أو بمفتاح الاسترداد إذا كانت النسخة تدعمه. التغييرات التي أُجريت بعد النسخة غير مشمولة.»

After successful restore, automatic backup remains off until explicitly enabled on that installation.

**5. Footer, privacy and store copy**

Replace both `settings_footer` and `about_local` with:

- **EN:** “Records encrypted on device · optional encrypted cloud backups”
- **AR:** «سجلاتك مشفّرة على جهازك · نسخ سحابية مشفّرة باختيارك»

Remove `cloud_manual_note`’s “Uploads are manual only.” wording.

For `privacy.html`, update both languages and the publication date:

- Preserve the statement excluding records and staging from Android/iCloud OS backups.
- Replace “never synced automatically to any server” with the exact optional-backup behavior.
- Change the Firestore recipient condition from manual uploads only to manual uploads or enabled automatic backup.
- Change retention from three copies to three manual plus one automatic.
- Describe the locally stored hardware-sealed derived key, its deletion on disable/sign-out, and retention of the last uploaded copy.
- State that automatic backup is Android-only in this release and does not merge records between devices.

Suggested policy addition:

**English**

> Automatic encrypted backup is optional and off by default. On Android, enabling it allows Daftar to upload encrypted snapshots after saved changes. The device stores a key derived from your backup password, sealed by hardware-backed key storage. The password and decryption keys are never sent to Firebase. Turning the feature off or signing out removes this stored credential and pending uploads; the last uploaded backup remains until you delete it. Backups do not merge changes between devices, and pending uploads may resume when the app is next opened.

**Arabic**

> النسخ الاحتياطي المشفّر التلقائي اختياري ومتوقف افتراضيًا. عند تفعيله على أندرويد، يمكن لـ«دفتر» رفع نسخ مشفّرة بعد حفظ التغييرات. يحتفظ الجهاز بمفتاح مشتق من كلمة مرور النسخ الاحتياطي، محمي بمخزن مفاتيح مدعوم بعتاد الجهاز. لا تُرسل كلمة المرور أو مفاتيح فك التشفير إلى Firebase. يؤدي إيقاف الميزة أو تسجيل الخروج إلى حذف المفتاح المحفوظ وعمليات الرفع المعلّقة؛ وتبقى آخر نسخة مرفوعة حتى تحذفها. لا تدمج النسخ الاحتياطية التغييرات بين الأجهزة، وقد يُستأنف الرفع المعلّق عند فتح التطبيق مجددًا.

Replace the backup paragraph in each full store description:

**English**

> Export an encrypted .dftar file, or choose encrypted cloud backups with Google sign-in. Upload backups yourself, or enable automatic backup after saved changes. Backups use a separate password of at least 12 characters and are encrypted on your device before upload. Automatic backup is off by default and does not merge changes between devices. No account is needed to use your notebook on your device.

**Arabic**

> صدّر نسخة مشفّرة بصيغة ⁦.dftar⁩، أو اختر النسخ السحابية المشفّرة عبر حساب ⁦Google⁩. ارفع النسخ بنفسك، أو فعّل النسخ التلقائي بعد حفظ التغييرات. تستخدم النسخ كلمة مرور مستقلة لا تقل عن ⁦12⁩ حرفًا، وتُشفّر على جهازك قبل الرفع. النسخ التلقائي متوقف افتراضيًا ولا يدمج التغييرات بين الأجهزة. لا تحتاج إلى حساب لاستخدام الدفتر على جهازك.

**Data safety:** no new data categories are expected from this specification. Financial records and notes remain covered by Play’s end-to-end encryption exemption when intermediaries cannot decrypt them. Existing authentication, analytics, diagnostics and identifier declarations remain applicable; the exemption does not cover those merely because backup contents are encrypted. Update the rationale in `docs/store/play-console.md` and verify it against the shipped behavior. [Google Play Data safety guidance](https://support.google.com/googleplay/android-developer/answer/10787469?hl=en).

**6. Implementation and acceptance requirements**

Assign responsibilities as follows:

- `core:security`: sealed automatic-backup credential, hardware policy, scope validation and erasure.
- `core:backup`: internal encoder accepting the cached derivation; unchanged public manual-export behavior and restore formats.
- `core:data` / database / datastore: durable mutation and preferences revisions.
- `core:domain`: automatic-backup state and commands; typed cloud slots.
- `core:cloud`: queue, upload serialization, budgets, reconciliation and automatic-slot compare-and-set.
- `shared`: application-lifetime coordinator and lock/account/generation integration.
- `feature:cloud`: enablement, status and management UI through domain contracts.
- Firebase rules/tests, privacy, listing, runbook and relevant design documentation: revised behavior and limits.

Required tests:

1. Existing v1/v2 fixtures and manual exports remain compatible; automatic files open with unchanged password readers.
2. Reused enrollment salt with fresh nonces; fresh v2 content keys; wrong passwords, tampering and RNG failures.
3. Recovery creation/rotation, old-key behavior and recovery lookup failure without downgrade.
4. Hardware refusal, sealed-record corruption, UID/vault mismatches, credential erasure and PIN/biometric transitions.
5. Every relevant committed mutation—including deletions—becomes dirty; drafts and remote-price refreshes do not.
6. Five-minute debounce, background dispatch, startup recovery, battery/network constraints, persistent caps and retry timing.
7. Lock during snapshot, encryption and staging: immediate cover/lock, no late plaintext publication or fresh locked export.
8. Edits during upload remain pending; process death recovers the queue; uncertainty never causes stale overwrite.
9. Sign-out, account switching, disabling, password change, deletion and restore racing with an upload.
10. Two-device conflict/takeover and queued uploads returning after another device replaced or deleted `auto`.
11. Exact 786,432-byte boundary; oversized output leaves the previous cloud copy intact.
12. Rules: cross-UID denial, four allowed slots, fifth-slot denial, exact schema, atomic revisions, deleting state, legacy deletion failure and full four-slot deletion.
13. Arabic/English, light/dark, RTL timestamps, large text, TalkBack, pending/error states and restore-only restrictions.

Run the complete `AGENTS.md` PR verification matrix, Firebase emulator rules tests and required Android device tests for security, Room and lifecycle changes. Inspect the release manifest and any changed serialization/JNI/R8 behavior.

On a real Android device, verify hardware-backed sealing, biometric changes, rapid save-and-background, offline/reconnect, process death, force-stop/relaunch, reboot/relaunch and reinstall/cloud restore using synthetic data. Specifically reproduce the owner’s case: make edits after a manual backup, receive a confirmed automatic upload, reinstall, and recover those later edits.

Exercise desktop listing/deletion/restore of `auto`, run the desktop UI checks, and verify shared UI behavior on the required iOS simulator.

**7. Final Google Play titles**

Counts include spaces and punctuation; do not add quotation marks or invisible direction markers to these fields.

| Listing | Final title | Characters |
|---|---|---:|
| Arabic default | **دفتر Daftar: أصولك وزكاتك** | **25/30** |
| English | **Daftar: Wealth & Zakat** | **22/30** |

Three reasons:

1. The Arabic default includes both **دفتر** and **Daftar**, covering both brand spellings.
2. Assets/wealth and zakat explain the product and distinguish it from generic notebook apps.
3. Both are concise, relevant and within Play’s 30-character limit, without keyword stuffing. [Google Play metadata policy](https://support.google.com/googleplay/android-developer/answer/9898842?hl=en-GB).

## Amendments (owner decision 10 Dec 2026, design lead review)

**Approve always-on Android backup and conditional passwordless recovery. Do not promise “Gmail alone always restores everything.”** Block Store supports same-phone reinstall when Google Backup is enabled and supported new-device restore flows; credentials can still be missing. [Google’s guide](https://developer.android.com/identity/block-store)

Reviewed the requested sources and both branch commits. No files changed.
**A — Amend automatic backup**
Cloud enrollment remains optional; once enrolled, automatic backup has **no switch**. Signing out stops it. Before sign-in, disclose automatic uploads, mobile-data use and credential escrow. After sign-in, list existing backups first: offer restore before creating anything that could overwrite them. Otherwise, require one confirmed password of at least 12 characters and current-PIN authorization. Cancellation leaves setup incomplete. Existing signed-in users receive this setup prompt.
Start immediately after credential enrollment or completed restore. Resume automatically thereafter; password entry is required again after credential loss or explicit sign-out. Preserve three manual slots plus `auto`, conflict detection, and explicit takeover between devices. Deleting `auto` must also disconnect backup to prevent recreation.
“Always” means every committed change becomes durably pending until reflected in the latest acknowledged snapshot; snapshots coalesce changes, without preserving every intermediate state. Prepare immediately while unlocked. Upload after five quiet minutes, with a maximum five-minute debounce wait during continuous editing and a five-minute dispatch floor. Remove the 12-upload daily cutoff; retain bounded exponential retries and visible quota delays.
Each upload currently requires at least two writes. Spark’s project-wide 20,000 writes/day, 50,000 reads/day, 1 GiB storage and 10 GiB/month egress cannot guarantee unlimited freshness. Keep the 768 KiB cap; avoid rereading all ciphertext slots. [Firestore quotas](https://firebase.google.com/docs/firestore/quotas)
**Add WorkManager now**, using unique, network-constrained work that uploads only staged ciphertext. Without it, process death postpones transmission until reopening. Neither approach can prepare while locked, defeat force-stop, or guarantee immediate execution offline/in Doze. Preserve immediate locking; show “unlock required” when preparation was interrupted. Review merged permissions and amend AGENTS.md accordingly. [WorkManager](https://developer.android.com/develop/background-work/background-tasks/persistent)
**B — Block Store**
Store a versioned record containing the **32-byte Argon2id-derived backup key**, salt, actual KDF parameters, Firebase project/UID, source vault ID and enrollment ID. Use `daftar.auto.v1.<hash(project|UID|vaultId|enrollmentId)>`. Never store the password, PIN, database key or recovery private key. An additional random wrapper stored alongside its wrapped key adds no protection.
Keep the local hardware-sealed credential and frozen v1/v2 containers. Preserve master’s newer low-memory KDF support when integrating the branch’s encoder and fail-closed recovery lookup. Add a narrowly scoped derived-key restore API.
Require `isEndToEndEncryptionAvailable()==true` before writing with `shouldBackupToCloud=true`. False/error means password-based automatic backup continues, but no escrow secret is written. Recheck on resume/write; remove escrow when unavailable. **Release requires verified fail-closed behavior after screen-lock removal, including while Daftar is stopped.** A successful `storeBytes` confirms local storage, not completed cloud backup.
Keep key-name plus payload ≤1,024 bytes: Google’s guide says 4 KB, but the reference says 1,024; both allow 16 entries. [API reference](https://developers.google.com/android/reference/com/google/android/gms/auth/blockstore/BlockstoreClient)
Write after enrollment; verify local readback. On password change, PIN-authorize, generate new salt/key/enrollment, stage new escrow, then replace `auto`; retain crash-recovery state until acknowledgement and retire the old entry. Cloud escrow propagation is asynchronous: stale escrow must fall back to the password.
Sign-out/account switch cancels work, erases local credentials/queue and calls `deleteBytes`; uploaded backups remain. Account deletion additionally atomically deletes all four slots with the deleting marker before deleting Auth. Retry cleanup failures; never promise immediate remote erasure or revocation of copied keys.
Fresh install: authenticate Firebase, retrieve matching entries, validate UID/project and enrollment salt/KDF against the downloaded header, then authenticate/decrypt the latest automatic backup. Missing/mismatched credentials invoke password/recovery-key fallback; never silently restore an older copy as “latest.” Import into a new hardware-protected vault with a new PIN, then reseal/rebind enrollment. Never unlock an existing vault through escrow.
Accept this **explicit AGENTS.md exception**: Google holds E2E-encrypted credential escrow under Android’s screen-lock recovery model; Firebase receives no plaintext decryption credential. Compromise of that recovery path or a restored device can expose backups. Database/OS-backup exclusions remain.
**C — Required copy**
Update both policy languages/date, store listing, Play Data safety rationale, `settings_footer`, `about_local`, `cloud_manual_note` and restore guidance. Disclose retention, Android-only escrow, fallback, delays, and no cross-device merging. Remove “keys never leave your device” and unconditional password-required claims.
| English | العربية |
|---|---|
| Sign in and set up automatic backup | سجّل الدخول وأعدّ النسخ التلقائي |
| Set backup password | عيّن كلمة مرور النسخ الاحتياطي |
| Automatic backup is on while signed in | النسخ التلقائي مفعّل أثناء تسجيل الدخول |
| Last uploaded: %1$s · Changes pending | آخر رفع: ⁦%1$s⁩ · تغييرات معلّقة |
| Google stores an end-to-end encrypted recovery credential protected by your screen lock. Keep your backup password. | تحفظ ⁦Google⁩ بيانات استعادة مشفّرة من طرف إلى طرف ويحميها قفل الشاشة. احتفظ بكلمة مرور النسخ الاحتياطي. |
| Quick restore unavailable. Enter your backup password. | الاستعادة السريعة غير متاحة. أدخل كلمة مرور النسخ الاحتياطي. |
| Sign out to stop automatic backup. Uploaded copies remain. | سجّل الخروج لإيقاف النسخ التلقائي. تبقى النسخ المرفوعة. |
**D — Acceptance**
Run the complete existing matrix plus rules/device tests: revision tracking, deletion, upload races, quota, lock interruption, UID mismatch, rotation, stale escrow, hardware refusal and fallback.
On real Play-distributed phones, use synthetic records: save/edit/delete, background immediately, reconnect after offline, kill/reboot/force-stop. Independently download/decrypt `auto` and compare contents/revisions—not merely timestamps. Verify Google Backup completion, then test same-phone reinstall and a reset second phone restored during setup using the old screen lock. Confirm passwordless recovery of those latest edits, new-PIN creation, and unchanged database-backup exclusions.

## Built (10 Dec 2026)

What shipped in the automatic backup PR, and where it differs from the text above.

- Scope: Android uploads only. Desktop lists, downloads and deletes the `auto` slot (four REST slots) and uploads
  manually. iOS is unchanged. Block Store escrow is not built; the credential sits behind `AutoBackupCredentials` so it
  can be added later.
- Schedule: quiet time and maximum wait are both five minutes, so the maximum wait governs. The upload is due five
  minutes after the first pending change. The dispatch floor is also five minutes. A retry time stands alone and is not
  stretched by the floor. A deliberate take-over skips the floor. The first backup and an unreconciled in-flight file
  keep it.
- Retries: 1, 5, 15 then 60 minutes, with up to 20% jitter (integer percent, because common code bans `Double`). A quota
  refusal pauses for 24 hours. There is no daily cutoff.
- Empty vault: a file built from a vault with no records never replaces an existing automatic copy, even after the
  "replace" choice. It pauses as "another device".
- Pending changes: Room invalidation of eleven tables plus the backed-up preferences. Price-cache refreshes do not count.
  To close the window between a data commit and the persisted counter, each prepared file records a keyed digest of the
  vault content, the acknowledged upload keeps it, and every unlock compares the vault with it. A difference with nothing
  pending is counted as a change. The digest is keyed with the enrollment key, so it is not a bare hash of the records.
- Seams added: `SessionLeases` (the key lease stays inside the session engine), `VaultReplacementHook` (a restore erases
  the queue and credential), and a PIN argument on `AutoBackupCredentials.enroll` so a biometric session enrolls after a
  PIN check that counts toward the backoff.
- `AutomaticBackupEncoder` is an interface; `CodecAutomaticBackupEncoder` is the production implementation.
  `keyLeaseForTests()` in `core:security` exists for tests that only pass a lease on.
- Restore: a cloud restore opened with a password offers it to the engine after the commit. The first PIN unlock enrolls
  with it and marks a take-over. A recovery-key restore, a picked file, a failed commit and a biometric unlock never
  enroll. The offer is dropped after 15 minutes.
- Manifest: WorkManager's `RECEIVE_BOOT_COMPLETED`, `FOREGROUND_SERVICE` and `SystemForegroundService` are removed. The
  merged permissions stay `INTERNET`, `USE_BIOMETRIC`, `USE_FINGERPRINT`, `ACCESS_NETWORK_STATE` and `WAKE_LOCK`.
- Rules: `isSlot` allows `0`, `1`, `2` and `auto`, with the same size cap and revision rule. Not deployed.
- Tests: `AutomaticBackupEngineTest`, `CloudBackupServiceAutomaticTest`, `AutomaticBackupWorkDeviceTest`,
  `AutoBackupSetupViewModelTest`, and the hand-off cases in `RestoreViewModelTest`.
