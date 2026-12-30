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

## Launcher icon

[Musical Notes (U+1F3B6)](https://github.com/twitter/twemoji/blob/bad3bceeafc901ace42a3dfe0421db6388daafb9/assets/svg/1f3b6.svg)
by [Twitter, Inc. and Twemoji contributors](https://github.com/twitter/twemoji),
licensed under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/).
The icon preserves the original paths and blue fill. The app scales and
positions them on the Mountain Dusk background, provides raster versions
for older launchers and lets Android tint the notes for themed icons.
The credit is also visible under **What’s new**.

## Gallery themes

Tap the left 40% of the artwork or caption for the previous theme. Tap the
rest for the next. Both directions wrap. The app saves the theme on the device
separately from the resolver URL. Switching themes does not send another
request or clear the current result. The last selection is applied before
the screen is shown, both from the launcher and for a shared track. Returning
to an older screen picks up changes from another instance.

The first six scenes follow the order on [desando.org](https://desando.org/).
The three Van Gogh paintings follow them and are shown uncropped.
The app shows each artist and source beneath the artwork title. Images are
bundled for offline use. Use only human-made art approved by the owner.
The links below identify the original sources, in display order:

- [Mountain Dusk](https://ansimuz.itch.io/mountain-dusk-parallax-background), Ansimuz (CC0).
- [Twilight Moon at Ryōgoku Bridge](https://www.metmuseum.org/art/collection/search/45294), Utagawa Hiroshige (The Met, public domain).
- [Warped City](https://ansimuz.itch.io/warped-city), Ansimuz (CC0).
- [Kajikazawa in Kai Province](https://www.metmuseum.org/art/collection/search/39800), Katsushika Hokusai (The Met, public domain).
- [Nocturne: The Thames at Battersea](https://www.metmuseum.org/art/collection/search/337702), James McNeill Whistler (The Met, public domain).
- [Heart of the Andes](https://www.metmuseum.org/art/collection/search/10481), Frederic Edwin Church (The Met, public domain).
- [Almond Blossom](https://www.vangoghmuseum.nl/en/collection/s0176V1962), Vincent van Gogh, 1890. Van Gogh Museum, Amsterdam (Vincent van Gogh Foundation). [Image via Wikimedia Commons](https://commons.wikimedia.org/wiki/File:Amandelbloesem_-_s0176V1962_-_Van_Gogh_Museum.jpg).
- [Wheat Field with Cypresses](https://www.metmuseum.org/art/collection/search/436535), Vincent van Gogh, 1889. The Metropolitan Museum of Art, New York ([Open Access, CC0](https://www.metmuseum.org/hubs/open-access)).
- [Starry Night over the Rhône](https://www.musee-orsay.fr/en/artworks/la-nuit-etoilee-78696), Vincent van Gogh, 1888. Musée d’Orsay, Paris. [Photograph by Paul Hermans via Wikimedia Commons](https://commons.wikimedia.org/wiki/File:Vincent_Van_Gogh_(1853-1890)_Sterrennacht_boven_de_Rh%C3%B4ne_-_Mus%C3%A9e_d%27Orsay_Parijs_22-8-2017_16-38-31.JPG).

Version 0.1.15 included an AI-generated Ivy image. It has been removed.
A saved Ivy selection falls back to Mountain Dusk. The website's portrait
is not bundled.

To check the layout, open the app with no share. Verify the artist and source
under each title, then try both sides of the frame at 39% and 41% of its width.
Check all light themes with large fonts and in landscape. With TalkBack, use
**Previous theme** and **Next theme**.
Reopen the app and share a track. Change themes during resolution and after
a match; confirm that only the original request runs and the share action
still contains the same URL. Repeat with a failed request and check **Try Again**.

## Backend URL configuration

Set a backend URL in the untracked root `local.properties` file:

```properties
resolverBaseUrl=http://<reachable-backend-host>:8000
```

The host can be a development machine or server as long as the Android device can reach it. Do not commit personal LAN or private-network addresses. A saved **Resolver settings** URL takes precedence over the build default. CI builds have no default. Save the trusted base URL once on the phone. Saving retries the current share. Use HTTPS or the numeric HTTP address of your trusted Tailscale resolver with Tailscale connected. The app checks the address range but cannot verify that the VPN is active.

## Signed releases and update checks

**Check for Updates** reads the latest version and notes from GitHub on demand.
It does not download an APK, request install permission or launch the installer.
The release workflow checks the signed APK's package, version, signature and
absence of the package-install permission. Keep the existing signing identity
for in-place updates, which preserve themes and resolver settings. Switching
from a debug signature requires a fresh install and resets local settings.

If Play Protect blocks an APK, stop the installation and keep protection on.
Review the exact build, its permissions and the release logs. If a false
positive is suspected, follow [Google's developer guidance](https://developers.google.com/android/play-protect/warning-dev-guidance)
and use the SHA-256 of the APK itself, not the signing certificate, for an appeal.

### Maintainer setup

On your own computer with Python 3.10+, JDK 17 keytool and authenticated GitHub CLI with repository administration access, run this once from the PR branch before merging.

```powershell
python scripts/setup_signing.py
```

On Windows, a fresh setup generates the password automatically. The script verifies a recovery copy of the key and password encrypted with Windows DPAPI at `%USERPROFILE%\.android\converter-release\converter.dpapi`. Keep that file private. It depends on the original Windows account and machine. It is not a portable backup. Rerun the command under that account if an upload fails or the secret is lost. Existing secrets are left unchanged.

On other platforms or for a pre-existing converter.p12, keep the original password and key separately. GitHub receives the bundle via standard input as the Actions secret ANDROID_SIGNING_BUNDLE. Protect repository write access and workflow edits. Loss of both the secret and usable recovery copy requires a new signing identity and a reinstall.

Pushes to main and manual CI runs on main publish version 0.1.N using CI run number N and version code N+1. Keep the workflow counter increasing. The test and build jobs must pass before signing. PRs use a disposable signing key. Before publication, CI opens the signed APK on a fresh Android 15 emulator, changes themes, restarts it and verifies a shared track with no resolver configured. Only the publishing job has write permission. If setup is late, dispatch CI on main after configuring the secret. Use a new workflow dispatch for a new version. Verify the first release on the device, then dispatch a second build to test in-place installation.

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
