# Probes

Two scripts and one JVM test that measure the app's listing and film paths from outside the
phone. They are for the person building the release, not for the app: nothing here ships.

## `cold_listing.py`

For each of the five shows he reported on, and for each source, the wall time and the row
count of the two steps the listing walk takes (the source's catalogue, the match, the source's
episode list), cold, plus the race the app actually runs: the cold list costs the fastest
source that answers.

    python3 scripts/probe/cold_listing.py [--json out.json]

Exits 1 when a show resolves to another show, another season or another format. `appmatch.py`
is a line-by-line port of the shipped rule (`Streams.identity/pick/baseOf/searchNames`,
`Catalogue.normalised`); when the Kotlin changes, change the port in the same commit, because
the probe's value is that it applies the shipped rule and not an approximation of it.

What it cannot measure, and says so in the output:

* **blkom** answers a plain client 403. The app reaches it through the browser clearance,
  which needs the device.
* **witanime** is measured over plain HTTP. On his network it sits behind Cloudflare and the
  app reads it in the WebView, so the number here is a floor, not the on-device cost.
* **shahiid**'s catalogue is measured, and it is films and ONAs: it cannot answer for a TV
  series at all, which is itself the finding.

## `akwam_film.py`

The film path end to end: the sitemap, a film's page, the anchored `/watch/` link, the media
address, and a ranged GET of it. It reports every step's status, size and wall time, lists the
`/watch/` links it found (so a youtube.com trailer is visible), and reports the query keys of
the media address (so a signed, expiring link is visible).

    python3 scripts/probe/akwam_film.py [--json out.json]

## `LiveListingProbeTest`

`app/src/test/java/com/youssef/sukun/data/source/LiveListingProbeTest.kt` runs the same five
shows through `Streams.episodeList` itself, which is the only probe that measures the app's own
walk. It is skipped unless `LIVE_PROBE=1`, because it needs the network:

    LIVE_PROBE=1 ./gradlew testReleaseUnitTest --tests '*LiveListingProbeTest*'

It reports witanime and blkom as absent, not as slow: without a `Context` their `showFor`
returns null at once, so their cost can only be measured on a device.
