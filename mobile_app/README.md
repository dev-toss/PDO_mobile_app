# Gramaphone Chitradurga — Android app

For the complaint lifecycle, account management, database contracts and Tomcat deployment, start with the [project README](../README.md). This guide covers running and packaging the Flutter app.

## Run on a device

From this directory, with Flutter, the Android SDK and JDK 17 configured:

```powershell
flutter doctor
flutter pub get
flutter devices
flutter run -d <device-id>
```

If Flutter reports pending Android SDK licenses, run `flutter doctor --android-licenses`. In VS Code, select the phone and launch **PDO CRM (hot reload)**. Dart changes can hot reload; changes to Kotlin or Android configuration require a rebuild. Hosted HTML, servlet and SQL changes must be deployed to the server and verified in a freshly opened WebView.

Officer sign-in uses only the mobile number and password. The server reads the
stored account role and opens the matching dashboard automatically. PDO, AE and
JE open the PDO dashboard family; EO, AEE, AD-NREGA and AD-PR open the reviewer
dashboard family. CEO, EE, Deputy Secretary (DS), Project Director (PD) and
Chief Planning Officer (CPO) open the same monitoring dashboard on sign-in and
session restoration. EE monitors Rural Drinking Water only. DS, PD and CPO monitor
all other complaint categories district-wide. These four roles are read-only.
The server enforces category access; an APK that already routes the new roles
to the monitoring dashboard needs only the updated WAR for this scope change.

The officer sign-in password reset link follows the home-screen language selection.

On **New complaint**, the Android WebView displays selected photos in a responsive grid. Each preview shows the whole image and a **Remove** button, without a filename. Removing a photo also removes it from the upload. Each complaint allows four photos plus one voice note, up to 5 MB combined. Update both the hosted WAR and the APK; older APKs stop at four files total.

## Build and deliver the APKs

Run from this directory:

```powershell
flutter build apk --release
flutter build apk --debug
New-Item -ItemType Directory -Force ../Downloads | Out-Null
Copy-Item build/app/outputs/flutter-apk/app-release.apk ../Downloads/Gramaphone-Chitradurga-release.apk -Force
Copy-Item build/app/outputs/flutter-apk/app-debug.apk ../Downloads/Gramaphone-Chitradurga-debug.apk -Force
```

The package ID is `com.pdo.pdo_crm_mobile`. The current [Gradle configuration](android/app/build.gradle.kts) uses debug signing even for `--release`; configure the intended production signing key before distributing production builds. To update a compatible connected installation without clearing its data:

```powershell
adb devices
adb -s <device-id> install -r ../Downloads/Gramaphone-Chitradurga-release.apk
adb -s <device-id> shell am start -n com.pdo.pdo_crm_mobile/.MainActivity
```

Use the ADB serial shown by `adb devices`. If the installed APK has a different signature, do not uninstall it just to retry an update: uninstalling clears local data. Use an APK signed with the matching key for an in-place update.

## Configure the backend

[AppConfig](lib/app_config.dart) supplies HTTPS URLs under `/pdomobile`. Use `--dart-define=NAME=value` on `flutter run` or `flutter build apk` for another deployment. Keep auth and dashboards on the same HTTPS origin and application context so the WebView receives the correct session cookie.

| Build-time setting | Default path under `/pdomobile` |
| --- | --- |
| `CITIZEN_PORTAL_WEB_URL` | `/citizen.html` |
| `OFFICER_AUTH_URL` | `/officer-auth` |
| `PDO_DASHBOARD_WEB_URL` | `/pdodashboard.html` |
| `EO_DASHBOARD_WEB_URL` | `/eodashboard.html` |
| `CEO_DASHBOARD_WEB_URL` | `/ceodashboard.html` |

Officer credentials are verified on the server. The app checks its saved session before opening a dashboard, and logout returns to native officer sign-in. Do not put database or officer secrets in Dart definitions or the APK. Android backup is disabled for app data.
