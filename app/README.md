# Android App

Kotlin Android share-target client for turning a shared Spotify track into a YouTube Music link through the backend resolver.

## Current behavior

- Registers as a `text/plain` `ACTION_SEND` share target.
- Extracts Spotify track IDs from `open.spotify.com/track/...` URLs.
- Posts extracted track IDs to the configured backend `/resolve` endpoint.
- Retries once after transient transport failures such as socket timeouts or temporary host-resolution failures.
- Displays the returned YouTube Music URL and confidence score.
- Opens Android's share sheet with the matched YouTube Music URL.
- Leaves sharing disabled when the input is invalid, the backend is not configured, or resolution fails.
- Does not contain API credentials.

## Backend URL configuration

Set a backend URL in the untracked root `local.properties` file:

```properties
resolverBaseUrl=http://<reachable-backend-host>:8000
```

The host can be a development machine or server as long as the Android device can reach it. Do not commit personal LAN or private-network addresses. A saved **Resolver settings** URL takes precedence over the build default. CI builds have no default. Save the trusted base URL once on the phone. Saving retries the current share. HTTP is supported by debug builds only.

## Update an existing debug installation from ENVY

After both CI jobs pass on main, connect one authorized phone by USB or paired wireless ADB. From the repository root run:

```powershell
python scripts/update_phone.py
```

Requirements include Python 3.10+, authenticated GitHub CLI, Java 17 on PATH, Android SDK platform-tools and build-tools, and the original standard Android debug keystore under your Windows profile. Set ANDROID_HOME for a nonstandard SDK location. Use `--serial DEVICE` to select one phone.

The helper downloads the APK for current main, signs it again with the local debug key, verifies the signature and uses adb install -r. The key stays on ENVY. Only run this for main commits you trust. A signing mismatch or downgrade should stop installation. Keep the installed app and locate the original key if that happens.

The public converter-debug artifact has a temporary CI signature. Do not install it directly. Main pushes and manual CI runs on main retain it for 14 days. If expired, dispatch CI on main again. Version codes follow CI run numbers. Local builds default to code 1, so use a new workflow run for subsequent updates.

## Build and test

Requirements: JDK 17 and an Android SDK with API 35 available.

From the repository root on Windows PowerShell:

```powershell
.\gradlew.bat test
.\gradlew.bat assembleDebug
```

## Manual flow

1. Start the backend from the repository root:

```powershell
python -m uvicorn backend.app.main:app --host 0.0.0.0 --port 8000
```

2. Set `resolverBaseUrl=http://<reachable-backend-host>:8000` in `local.properties`.
3. Build and install the debug APK on an Android device.
4. In Spotify, share a track.
5. Select `Spotify to YouTube Music` from the Android share sheet.
6. Confirm the app displays the extracted track ID and then a matched YouTube Music URL and confidence score.
7. Tap `Share YouTube Music Link`.
8. Confirm Android opens the share sheet with the matched YouTube Music URL.

Expected URL extraction examples:

```text
https://open.spotify.com/track/123abc -> 123abc
https://open.spotify.com/track/123abc?si=test -> 123abc
```

If the backend has no candidates for a track, it returns a no-match error rather than a fabricated URL, and the Android client leaves the share action disabled.

## Recovering from a failure

The first connection has 5 seconds to open. After a transport failure the app waits
1 second and allows 10 seconds for the second connection. Read timeouts remain
5 seconds per request.

1. With the resolver offline, share a valid track. After failure, verify that
   **Try Again** replaces the share button.
2. Verify that the conversion error remains visible while the app checks
   `GET /health` once in the background. The check sends no track ID.
   Try Again works immediately. An HTTP 200 with `{"status":"ok"}` confirms
   the resolver responds, even if an upstream music service failed.
3. Restore connectivity and tap **Try Again**. The button
   disappears during the request. A further failure brings it back. A match
   enables sharing for the original track without another Spotify share.
4. Share invalid text and confirm that no retry or health check is offered.

### Automatically update one connected phone

On ENVY, run `adb devices` and copy the authorized phone's serial. In PowerShell:

```powershell
python scripts/update_phone.py --watch --serial YOUR_SERIAL
```

Leave that window running. Every 30 seconds the helper checks for a successful
build of current main. It signs and installs newer versions automatically on
that serial, including after reconnecting. Use only while you trust changes to
main. Press Ctrl+C to stop. Installation can interrupt an active conversion.
Keep the original signing key. On a signature error stop the watcher and check
the key before continuing. The helper requires an existing installation.

Open **What’s new** for the installed version and five recent commit subjects.
The phone does not poll GitHub or request notification permission.
