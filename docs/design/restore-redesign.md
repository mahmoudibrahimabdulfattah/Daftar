# Restore redesign

Approved by the owner on 9 December 2026. Canvas: https://claude.ai/artifact/MeBHv82DMviviTZseLJxHs

## Problem

A new phone opened on "Create PIN" with no hint that a backup could be restored. Restore was reachable only through
"Forgot PIN?" on the lock screen, and Settings had no restore entry.

## Flows

- **Empty device:** Welcome asks "Have you used Daftar before?" with two cards: restore my data, or start a new
  notebook. Restore opens the source choice (Google, shown only when cloud backups are available, or a `.dftar` file),
  then the existing wizard. On an empty device the wizard says nothing is deleted and asks for one explicit confirmation.
- **Settings → Backup & restore → Restore data:** a sheet recommends saving a backup first. "Restore without saving"
  locks Daftar and opens the source choice on the lock screen. No current-PIN check: a locked device already reaches
  restore through "Forgot PIN?", so it would protect nothing (security review, 9 Dec 2026).
- **Forgot PIN?:** option cards: recovery key (when set up), restore from a backup, and a note on biometrics.
- **Google backups list:** each backup shows its date and a relative day. "Latest" appears only when every backup is
  dated and the newest is strictly newer than the next.

The Settings request to restore is memory-only and one-shot (`PendingRestoreRequest`). It never authorizes decryption
or the commit. The source choice and the lock that Settings causes never start the automatic biometric prompt.

## Glossary (Astra, 10 Dec 2026)

| Secret or action | Arabic | English |
| --- | --- | --- |
| App PIN | رمز دخول «دفتر» / رمز الدخول | Daftar PIN |
| Backup password | كلمة مرور النسخة | Backup password |
| Recovery key | مفتاح الاسترداد | Recovery key |
| Making a backup | حفظ نسخة احتياطية | Save a backup |
| Bringing one back | استعادة البيانات | Restore data |
| Cloud | النسخ الاحتياطية على Google | Backups on Google |

Avoid «كلمة سر», «تصدير», «استيراد» and «استرجاع» in new copy.
