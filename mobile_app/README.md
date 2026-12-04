# Karnataka PDO CRM mobile app

Android-only Flutter app. The citizen journey is a local UI demo; the landing
page can also open the agent CRM page in a full-screen WebView.

## Citizen demo

- Choose English or Kannada, then start with a 10-digit mobile number and
  demo OTP `123456`.
- If that mobile number has not completed Aadhaar verification in the current
  demo session, the flow asks for Aadhaar consent and a made-up 12-digit number,
  followed by the same demo OTP. After that, the same number can log in with
  mobile OTP only. Use **Log out** to try the returning-citizen flow.
- Create and track a sample complaint. Category, Taluka, Gram Panchayat,
  routing, and sample tickets are fictional demo data.
- Photo capture, audio recording, identity checks, SMS, and complaint
  submission are simulated. No live service is contacted; the demo's
  Aadhaar-verification lookup is in memory and clears when the app restarts.
- Never enter a real Aadhaar number in this demo.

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

The app has full-screen WebView entries for the agent portal, agent dashboard,
Nodal Officer dashboard, and CEO dashboard. They open
`http://192.168.1.252:8080/pdocrm/agent.html?username=9520669947` and
`http://192.168.1.252:8080/pdocrm/agentdashboard.html?username=9520669947` and
`http://192.168.1.252:8080/pdocrm/index.html?username=9520669947` and
`http://192.168.1.252:8080/pdocrm/ceodashboard.html?username=9520669947` by
default. The `username` parameter is the configured ID used by all four pages.
Override the ID or URLs for a build with:

```powershell
flutter run --dart-define=AGENT_ID=your-agent-id
```

To change the URLs, use `--dart-define=AGENT_WEB_URL=...`,
`--dart-define=AGENT_DASHBOARD_WEB_URL=...`, and
`--dart-define=NODAL_DASHBOARD_WEB_URL=...`,
`--dart-define=CEO_DASHBOARD_WEB_URL=...`. The Android app permits cleartext
traffic only to `192.168.1.252` for these LAN-hosted pages. Use HTTPS for other
hosts. Do not put credentials or access tokens in the URL; authentication
should be provided by the CRM's secure sign-in flow.

## Android setup

Accept Android SDK licenses if Flutter reports they are pending:

```powershell
flutter doctor --android-licenses
```
