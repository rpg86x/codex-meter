# Codex Meter for Android / voor Android

[Download the Android APK / Download de Android-APK](downloads/Codex-Meter-Android.apk)

## Nederlands

De Android-app is een **Sync-ontvanger** voor de bestaande Windows-app. Je ziet abonnementsruimte, extra credits, Luna Reserve indien aanwezig en live reset-aftellingen. NL/EN wisselt de volledige interface en de taalkeuze blijft bewaard. Een ontbrekend verbruik blijft onbekend; er worden geen quota verzonnen.

1. Installeer de APK op Android 8 of nieuwer. Android kan toestemming vragen aan de app waarmee je het bestand opent om deze APK te installeren.
2. Open Codex Meter op je Windows-pc en kies **Codex Meter Sync → Share from this PC / Delen vanaf deze pc**. Kies het netwerkadres dat je telefoon kan bereiken en kopieer de volledige koppelcode.
3. Open Codex Meter op je telefoon, plak de code en kies **Koppelen**. Houd de code privé.
4. Laat de Windows-pc en Codex Meter draaien. Beide apparaten moeten hetzelfde netwerk of een bestaand VPN kunnen bereiken. Een gast-wifinetwerk kan verbindingen tussen apparaten blokkeren. De bestaande Windows-firewallinstelling voor TCP 43127 blijft nodig.

De telefoon heeft geen Codex-aanmelding nodig. De app vernieuwt elke 30 seconden zolang hij zichtbaar is. Bij een onderbreking blijven de laatste gegevens met tijdstempel staan; na 65 seconden krijgen die het label verouderd. Bij opnieuw openen na procesbeëindiging worden gegevens opnieuw opgehaald. Er wordt geen gebruiksgeschiedenis opgeslagen. Gebruik **Verbinding vergeten** om de lokale koppeling te wissen. Roteer de broncode op Windows om oude koppelingen ongeldig te maken.

De Android-app is geen zelfstandige lokale Codex-client en gebruikt geen Windows `.exe`. Zonder draaiende Sync-bron kan hij geen nieuwe accountgegevens ophalen. Geen widget, achtergrondservice of Play Store-publicatie in deze versie.

## English

This Android app is a **Sync receiver** for the existing Windows app. It displays plan allowance, extra credits, Luna Reserve when present, and ticking reset countdowns. The NL/EN buttons translate the whole interface and save your choice.

Install the APK, enable **Share from this PC** in Windows Codex Meter Sync, then paste the full pairing code into the Android app and choose **Pair**. Both devices must be reachable over the same network or existing VPN. Keep the Windows PC and Codex Meter running. No Codex sign-in is needed on Android.

Refresh runs every 30 seconds while the app is visible. Failed reads retain the last snapshot with its original timestamp; snapshots older than 65 seconds are marked out of date. **Forget connection** removes the saved pairing. This version has no widget, background polling or standalone Codex account connection.

## Connection and storage

`SyncClient.java` implements the existing `sync.cjs` v1 envelope format with Android/Java platform AES-GCM. HTTP carries authenticated encrypted envelopes; the existing request ID, timestamp and direction-specific AAD conventions are preserved. No Codex credentials or RPC commands are transferred. Redirects are disabled, requests time out, and response size is capped at 256 KiB.

The saved pairing is encrypted with an Android Keystore AES key, excluded from backups, and cleared by Forget. Pairing input is masked, excluded from autofill/view state, and cleared after success. No secret values are logged. The screen uses Android's secure-window flag. The only requested permission is internet access. This is a personal project, not an official OpenAI app.

## Build on Windows

Install a JDK (11 or newer) and Android SDK platform/build-tools 34.0.0. No Gradle or npm dependency is required for the Android build.

```powershell
powershell -ExecutionPolicy Bypass -File android/build.ps1
# If your tools are elsewhere:
powershell -ExecutionPolicy Bypass -File android/build.ps1 -Sdk C:\Android\Sdk -Java C:\Java\jdk-17
```

Output: `android/build/Codex-Meter-Android.apk`. The script verifies the APK signature. It creates a local development signing key under `android/build`; **keep that key private and retain it for updates**. Keys and intermediate output are excluded from Git. A new key cannot update an app signed with the old key without uninstalling it. The checked-in download is the signed build installed for this version; its SHA-256 is beside it. There is no shared production signing key in this repository.

## Device checks

The test runner uses a synthetic loopback Sync source, never real Codex account data. Use a fresh Android app installation for tests; it refuses to overwrite an existing pairing. Tests require USB debugging and an authorized device. Stop any existing loopback test server first.

```powershell
node android/tests/mock-source.cjs
# In another terminal, with adb on PATH:
adb reverse tcp:43127 tcp:43127
powershell -ExecutionPolicy Bypass -File android/build.ps1 -Root "$PWD\android\tests" -Name MeterTests -ExtraClasspath "$PWD\android\build\classes.jar"
Copy-Item android/build/local-debug.keystore android/tests/build/local-debug.keystore
# Rebuild so the instrumentation uses the target app's signing key:
powershell -ExecutionPolicy Bypass -File android/build.ps1 -Root "$PWD\android\tests" -Name MeterTests -ExtraClasspath "$PWD\android\build\classes.jar"
adb install -r android/build/Codex-Meter-Android.apk
adb install -r android/tests/build/MeterTests.apk
adb shell am instrument -w nl.rpg86x.codexmeter.tests/.MeterTest
adb reverse --remove tcp:43127
adb uninstall nl.rpg86x.codexmeter.tests
```

Checks cover Android/Node protocol interoperability, pairing, quota/credit rendering, unknown Luna usage, both languages, manual refresh, saved connection reload and Forget. Also test real LAN pairing, offline/stale readings, source restart and firewall behavior on your own network. Those environmental checks cannot be replaced by the synthetic USB test.
