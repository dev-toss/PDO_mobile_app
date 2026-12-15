# Karnataka PDO CRM mobile app

Android-only Flutter app. Citizens can register a complaint and check its
status in the live citizen portal. Officer sign-in is native to the APK; after
sign-in, the existing officer dashboard opens in a full-screen WebView.

Browser citizen complaints go first to the mapped Nodal Officer for PDO assignment.
If the direct-routing migration was previously applied, run
[`citizen_restore_nodal_routing.sql`](../db/citizen_restore_nodal_routing.sql)
after it. Fresh installations only need the intake and account migrations.

For the Android mobile citizen flow, apply
[`pdo_evidence_audit_migration.sql`](../db/pdo_evidence_audit_migration.sql)
before [`citizen_direct_routing_migration.sql`](../db/citizen_direct_routing_migration.sql).
PDOs save the before photo while the ticket remains in progress, then later
submit the after photo and remarks to send the ticket directly to EO.

The citizen portal supports phone-number/password accounts. Applying
`../db/citizen_accounts_migration.sql` is required before deploying the updated
citizen servlet. Signed-in citizens can view complaints linked to their account.
Older complaints are not automatically linked by phone number. Phone ownership and
password recovery are not verified while SMS OTP is disabled. Use Secure
session cookies on the HTTPS server.

## Run

```powershell
flutter pub get
flutter run
```

For live Flutter UI changes on the connected phone, open this workspace in VS
Code, select the phone from the device picker, then press **F5** and choose
**PDO CRM (hot reload)**. Saving Dart files applies hot reload to the running
debug app; no repeated APK build or install is needed. Hot reload applies to
Dart changes. Native Android changes still require a rebuild, and changes to
the hosted CRM HTML should be deployed to the web server and reloaded in the
WebView.

Citizen and dashboard pages open at their configured URLs without appending a
username or user ID. To change a URL, use `--dart-define` with
`CITIZEN_PORTAL_WEB_URL`,
`NODAL_DASHBOARD_WEB_URL`, `CEO_DASHBOARD_WEB_URL`, `EO_DASHBOARD_WEB_URL`,
or `PDO_DASHBOARD_WEB_URL`. The
Android WebView supports file selection for CRM upload forms. All portals default
to `https://vbot.samparkccs.in:8553/pdocrm/`. Overrides must also use HTTPS.

Officer sign-in uses `asterisk.tbl_users`. The dashboard role mapping is
Nodal=35, PDO=36, EO=37, and CEO=38. The existing CRM encryption password is
read from `officer.auth.password` in local `src/java/db.properties`; that
file is git-ignored and packaged as protected `WEB-INF/classes/db.properties`
in the WAR. Keep it out of source control and the APK. The APK stores the
server session cookie so officer sign-in survives app restarts; logout clears
it, and Android backup is disabled so reinstall/clear-data removes it. Browser
dashboards remain directly accessible as before; authenticated APK sessions
are role-checked by the server.

For the showcase accounts only, `../db/showcase_officer_mobile.sql` fills a
blank `u_mobile` with the shared demo number `9520669947`. Do not use that
shared number for client production accounts; replace it with each officer's
matching CRM mobile number so dashboard queues remain correctly scoped.

The showcase officer seed script is `../db/provision_showcase_officers.sql`.
It creates Nodal, PDO, and EO accounts from enabled village-master phone
mappings, cloning the existing per-role demo password ciphertext. It also
changes the four named demo accounts to use their mobile as login ID. The
CEO's account comes from the existing demo row because CEO is not in the GP
master. This shared-password script is for showcase data only; production
accounts require individually provisioned passwords.

## Android setup

Accept Android SDK licenses if Flutter reports they are pending:

```powershell
flutter doctor --android-licenses
```
