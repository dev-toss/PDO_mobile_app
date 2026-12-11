# Karnataka PDO CRM mobile app

Android-only Flutter app. Citizens can register a complaint and check its
status in the live citizen portal. Officer dashboards open in a full-screen
WebView.

Citizen complaints go first to the mapped Nodal Officer for PDO assignment.
If the direct-routing migration was previously applied, run
[`citizen_restore_nodal_routing.sql`](../db/citizen_restore_nodal_routing.sql)
after it. Fresh installations only need the intake and account migrations.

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

CRM and dashboard pages open at their configured URLs without appending a
username or user ID. To change a URL, use `--dart-define` with
`CITIZEN_PORTAL_WEB_URL`,
`NODAL_DASHBOARD_WEB_URL`, `CEO_DASHBOARD_WEB_URL`, `EO_DASHBOARD_WEB_URL`,
or `PDO_DASHBOARD_WEB_URL`. The
Android WebView supports file selection for CRM upload forms. All portals default
to `https://vbot.samparkccs.in:8553/pdocrm/`. Overrides must also use HTTPS.

## Android setup

Accept Android SDK licenses if Flutter reports they are pending:

```powershell
flutter doctor --android-licenses
```
