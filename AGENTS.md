# Repository instructions

- Read [README.md](README.md) before changing the application. For Android-specific work, also read [mobile_app/README.md](mobile_app/README.md).
- Design citizen and officer views for the mobile app only. Keep administration (User Master, Village Mapping and SLA Master) browser-focused. Do not add separate desktop layouts for app screens.
- Keep the README current in the same change. For every app or codebase change, review the documentation and update any affected workflows, statuses, screen behavior, API or database contracts, configuration, or deployment steps. Do not add a changelog entry for a refactor that leaves documented behavior unchanged.
- Verify workflows against the hosted UI, backend Java and SQL procedure contracts. Distinguish the direct citizen workflow from compatibility paths and do not describe local code as deployed until verified.
- Do not put credentials or real citizen data in documentation or examples.
- After any application codebase change, rebuild the WAR and replace `dist/pdomobile.war` at the repository root.
- After any change that affects the Android APK, build both release and debug APKs and replace `Downloads/Gramaphone-Chitradurga-release.apk` and `Downloads/Gramaphone-Chitradurga-debug.apk` at the repository root.
