# Sukun Anime (سكون أنمي)

Watch anime and films on your phone. The catalogue sites load in a WebView, the episode is
resolved to a plain video URL, and ExoPlayer plays it.

## Security

What the app does:

- **HTTPS only.** Cleartext HTTP is refused and only the system trust store is trusted
  (`app/src/main/res/xml/network_security_config.xml`), so a user-installed CA cannot read
  its traffic.
- **One extra certificate, one host.** Akwam's media host serves its leaf certificate
  without the intermediate, so that intermediate ships in the APK. It is added to the trust
  store for that host's chain only (`data/net/AkwamHttp.kt`); every other host is validated
  against the system store alone.
- **A closed WebView.** JavaScript is on because the sites need it. There is no
  `addJavascriptInterface` anywhere, file access and universal file-URL access are off,
  mixed content is blocked, `window.open` is refused, and navigation off the site's own
  hosts is cancelled. A fixed list of ad hosts is answered with an empty response.
- **A checked updater.** The APK comes from this repository's GitHub releases over https.
  A download from any other host, or a file that is not this app's package signed with this
  app's key, is refused before an install prompt (`ui/settings/SettingsViewModel.kt`).
- **Nothing outside app storage.** The database, settings, cached catalogue, image cache,
  last crash trace and update APK all live in the app's private directories. No file is
  written to shared storage and no request body, URL or token is logged.
- **No accounts, no ad SDK.** There is no login and no advertising library, so the only
  thing on the device worth taking is the watch history.

What it does not do:

- No location, contacts, camera, microphone, SMS or storage permission. The manifest asks
  for internet, network state, notifications, exact alarms, boot completed, wake lock,
  foreground data sync, and "install unknown apps" for the updater.
- No certificate pinning. The media hosts and their CDNs rotate certificates, and a stale
  pin breaks playback instead of protecting it.
- No integrity check on the video or on the catalogue the sites serve: the app plays and
  shows what the site says.
- No analytics of its own. ML Kit translation runs on-device, but it downloads its model
  and reports usage telemetry to Google on first use.

The WebView shows third-party pages. Content those pages embed from a host that is not on
the ad list is loaded as the site intends it to be.
