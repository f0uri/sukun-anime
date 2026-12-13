# 1.22.0 verification: what holds, what does not, and the numbers

This branch (`verify/1.22-tests`) is based on `feat/base-title` at `aec5d92` ("the format
suffix is stripped before the word movie inside it", 22:53Z) and carries tests, probes and this
note. It touches no production file and it merges nothing.

CI on this branch, from the GitHub API at 22:58Z: runs #164, #165, #166 and #167 all failed, each
on the `test` job's "Run unit tests" step, and #168 was in flight on `aec5d92`. Four failures,
not two: #164 and #166 are 1-5 minutes (a compile or a first failure), #165 and #167 are ~9
minutes, which is what a suite that runs to the end of several failing classes looks like. Item 1
below is the one failure this branch can prove by construction, and `aec5d92` does not touch it.

## The numbers

Measured 2026-12-13 ~22:54 UTC from a machine outside his network, by
`scripts/probe/cold_listing.py` (a port of the shipped matching rule over the sources' own
HTTP). `cold` means nothing warm from a previous call.

| show | fastest answer | rows | snoanime | anime4up | shahiid | witanime* | blkom |
|---|---|---|---|---|---|---|---|
| Sousou no Frieren | anime4up 1.64s | 10 | 4.98s | 1.64s | 4.28s (no match) | 2.16s | unmeasurable |
| Tensei Goblin dakedo Shitsumon Aru? | witanime 0.50s | 10 | 11.34s | 1.80s | 3.61s (no match) | 0.50s | unmeasurable |
| Yowaki MAX Reijou | snoanime 8.49s | 11 | 8.49s | no match | 3.85s (no match) | no match | unmeasurable |
| One Piece | witanime 0.91s | 1180 | 4.43s | 2.01s (306 rows) | 4.04s (no match) | 0.91s | unmeasurable |
| Violet Evergarden | witanime 0.60s | 13 | 3.61s | no match | 4.13s (no match) | 0.60s | unmeasurable |

\* witanime is measured over plain HTTP. On his network it is behind Cloudflare and the app
reads it in the WebView, so its number is a floor, not the on-device cost.

Cold listing, worst of the five shows: **8.49s** on the first run and **3.55s** on a second run
ten minutes later (Yowaki, snoanime only, both times). The variance is snoanime's own catalogue:
1.19 MB, measured at 3.0-7.9s across the runs. The old serial walk
allowed one source 45s and asked witanime first, which is the 45-second spinner he reported.
The new walk costs the fastest source that answers, so the same five shows land between 0.5s
and 8.5s instead. The one show that is slow is slow because a single source carries it.

Two other measurements from the same run:

* **anime4up carries 306 of One Piece's 1200 episodes.** The rows are drawn as the source's
  truth (correct), and the shortfall line covers it, but a show opened there shows a quarter
  of its run.
* **shahiid's catalogue is films and ONAs.** 285 entries over 6 pages, none of them a TV
  series. It spends 3.3-4.5s of every cold listing and cannot answer for any of these five.

The akwam film path, by `scripts/probe/akwam_film.py`:

    sitemap movies-0.xml         200      0.99s    3350649B  10000 <loc>, all /movie/
    film page                    200      0.63s      93020B  3 /watch/ links, 3 on akwam, 0 foreign
    watch page                   200      2.50s      36402B  4 .mp4 addresses, best 1080p
    ranged GET of the media      206      0.94s       1024B  Content-Range bytes 0-1023/2842994861

The media address was `https://s302d6.dl365s.com/download/1797288950/6b1f2276f3ad2/....mp4`.
`1797288950` is 2026-12-14T22:55:50Z, exactly 24 hours after the request: **the film link is
signed and expires in a day.** Playback resolves it at tap time, so watching is fine; a stored
address is not. `DownloadRecord.url` stores it, so a download queued or resumed more than a day
later will get a 403. Nothing else in this path failed from outside his network, and the media
host (`dl365s.com`) already goes through `DohDns` in `AkwamHttp`.

## What a merge would touch

New files only:

    app/src/test/java/com/youssef/sukun/data/source/ShowMatchRulesTest.kt
    app/src/test/java/com/youssef/sukun/data/source/EpisodeListRaceTest.kt
    app/src/test/java/com/youssef/sukun/data/source/LiveListingProbeTest.kt   (skipped unless LIVE_PROBE=1)
    app/src/test/java/com/youssef/sukun/data/source/spec/SourceLinkSpec.kt    (test-only)
    app/src/test/java/com/youssef/sukun/data/source/spec/SourceLinkSpecTest.kt
    app/src/test/java/com/youssef/sukun/data/source/spec/PrefetchSpec.kt      (test-only)
    app/src/test/java/com/youssef/sukun/data/source/spec/PrefetchSpecTest.kt
    scripts/probe/appmatch.py
    scripts/probe/cold_listing.py
    scripts/probe/akwam_film.py
    scripts/probe/README.md
    docs/verification-1.22.0.md

No production file, no build file, no dependency. `spec/` is two pure objects that exist so the
index and prefetch rules can be tested before they are built; they ship in nothing, and when
the real types land the tests should point at those instead.

## What does not hold

Each of these is a rule that the code cannot keep as written, with the evidence.

1. **`StreamsBaseTitleTest` is red, and `aec5d92` does not fix it.** It asserts `baseOf("Vivy -Fluorite Eye's Song- :
   PILOT MOVIE") == "Vivy -Fluorite Eye's Song-"` (lines 21 and 46), but `baseOf` ends with
   `.trimEnd(':', '-', '–', '—', ' ')` (Streams.kt:257), so the colon and then the dash are
   both trimmed and the result has no trailing dash. Two assertions in that file should fail;
   the CI job gates the APK on the tests (`build.yml`), so check this before tagging.
   `ShowMatchRulesTest` asserts the behaviour that matters (the base name finds the series)
   without pinning the dash, so it does not depend on which side is fixed.
   `aec5d92` reorders the suffix alternation and adds a bare `pilot`; that changes nothing about
   the trailing dash, which `trimEnd` removes after the suffix is gone. The reorder is also a
   no-op for the other cases in the file: `the\s+movie` already preceded `movie`, which is what
   makes "Yuri!!! on Ice the Movie" cut to "Yuri!!! on Ice" instead of leaving "the".

2. **A source still gets 45 seconds.** `PER_SOURCE_MS = 45000L` (Streams.kt:27) is unchanged,
   so the parallel walk's worst case is still 50s (Streams.kt:121) when every source hangs.
   Parallelism fixed the common case; it did not bound the bad one. The study's 8-10s per
   source is not in this branch.

3. **The reason is dropped exactly when nothing answers.** `answer?.copy(declined = ...)`
   (Streams.kt:123) puts a decline on a listing that exists. When no source answers, the walk
   returns null and every decline is discarded, and the screen sets
   `_episodeNote.value = found?.declined?.let { ... }` (AnimeDetailsViewModel.kt:285), which is
   null. So "one real reason survives rather than a blank" is true only when something answered.

4. **A winner inherits a loser's decline.** The same line attaches `declines.firstOrNull()`,
   which is whichever thread happened to add first, to the winning listing. The note can name a
   source that lost the race, and it overwrites the `approximate` and `mismatch` notes set two
   lines earlier (AnimeDetailsViewModel.kt:277, 282 vs 285).

5. **A timeout leaves no decline at all.** `runCatching { walk(...) }` sits inside
   `withTimeoutOrNull` (Streams.kt:105-106) and swallows `CancellationException`, so a timed-out
   source returns null instead of recording `timeout`; the decline list only ever receives
   `source.lastDecline`, which is null when the source was interrupted rather than refused.

6. **Cancelling a loser stops the waiting, not the request.** The same `runCatching`
   (Streams.kt:106, 311) swallows the cancellation, and the blocking OkHttp read underneath
   cannot be interrupted anyway. `workers.forEach { it.cancel() }` (Streams.kt:122) returns the
   winner to the screen; every other source still finishes its read. With five sources and a
   45s ceiling that is the burst he asked to avoid, and it is why the prefetch gate matters.

7. **`EpisodeListCache.wins` lets a differently-spelled title displace a fuller list.**
   `wins(held, arriving)` is `!held.showTitle.equals(arriving.showTitle, ignoreCase = true) ||
   arriving.rows.size >= held.rows.size` (EpisodeListCache.kt:96-98). A 5-row capture titled
   "Sousou no Frieren (2023)" displaces a 28-row capture titled "Sousou no Frieren", which is
   the rule this branch's `SourceLinkSpec` forbids for links.

8. **The format-agreement rule cannot hold as stated.** `pick` has no concept of format; the
   suffix is cut only by `baseOf`, and only to add a name to the search. The base search
   deliberately crosses the format boundary, because that is what made Vivy's PILOT MOVIE list
   at all (and it is labelled `approximate`). Requiring the format to agree after stripping
   would undo that fix. Today: same format, exact match; different format, base rows marked
   approximate.

9. **"Pilot-ban" is not a suffix.** `baseOf`'s list is the movie/film/special/OVA/ONA/劇場版/
   パイロット版 family (Streams.kt:246-249). "HUNTER×HUNTER Pilot-ban", one of the four he
   reported, has no base to search and still resolves to nothing.

10. **One romanised letter is the show or no show.** AniList writes "Reijou", every Arabic
    source writes "Reijo"; the exact rule cannot match them, and Yowaki lists only because the
    screen also searches the card's own title (`titlesFor`). An AniList-only path loses it.

11. **witanime's fallback ignores the season.** `chooseShow` falls back to
    `minByOrNull { it.title.length }` over names that contain the searched one
    (WitanimeSource.kt:234-244). The base title wins because it is shorter, not because a rule
    said so, so a longer base title would hand back the sequel. Its candidates are the whole
    card text ("TV Sousou no Frieren 2023 9.2"), which `identity` reads as season 2 because of
    the trailing-number rule, which is why the fallback runs at all.

12. **The film link expires in 24 hours** (see the numbers above). Nothing in the film path
    failed from outside his network: sitemap, film page, watch page and a ranged GET all
    answered 200/206. What is left on his side of the wire is a signed link that has expired,
    which is the first candidate the study named.

## What this branch does not cover

* **1.23.0 and 1.24.0 are not in `feat/base-title`.** There is no `source_link` table, no
  `next_check_at`, no partial-row callback and no prefetch. `SourceLinkSpec` and `PrefetchSpec`
  are specifications for them, not verifications of them, and the partial-row callback has no
  test here at all because there is no code to test.
* **witanime and blkom cannot be measured off-device.** Their cost on his network is the one
  number this branch cannot produce; `LiveListingProbeTest` on his phone can.
