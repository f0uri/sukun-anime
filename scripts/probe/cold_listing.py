#!/usr/bin/env python3
"""Cold episode listing, measured from outside the phone, per source and per show.

What this measures: for each of the five shows, and for each source, the wall time and the
row count of the same two steps the app's listing walk takes - the source's catalogue, the
match, the source's episode list - with nothing warm from a previous call. It then reports
the race the app actually runs: the cold list costs the fastest source that answers, not the
sum and not the slowest.

What this cannot measure: blkom (it answers a plain client 403, and the app reaches it only
through the browser clearance) and the on-device browser read for witanime. Those two are
reported as unmeasurable rather than silently counted as fast. witanime is measured over
plain HTTP, which is the floor of its cost, not the cost on a network where it is behind
Cloudflare.

It fails loudly, with exit 1, when a show resolves to something other than the show.

    python3 scripts/probe/cold_listing.py [--json out.json]
"""
import argparse
import json
import re
import sys
import time
import urllib.parse
import urllib.request

import appmatch

UA = ("Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) "
      "Chrome/126.0.0.0 Mobile Safari/537.36")
TIMEOUT = 45

# The names the app would hold for each show: AniList's romaji and English titles. The
# expected identity is the normalised title the right entry must have, so a source that
# answers with a sequel, a film or another show at all fails the row.
SHOWS = [
    {
        "label": "Sousou no Frieren",
        "names": ["Sousou no Frieren", "Frieren: Beyond Journey's End"],
        "expected": "sousou no frieren",
        "min_rows": 20,
    },
    {
        "label": "Tensei Goblin dakedo Shitsumon Aru?",
        "names": ["Tensei Goblin dakedo Shitsumon Aru?",
                  "So I'm a Goblin, What's the Question?"],
        "expected": "tensei goblin dakedo shitsumon aru",
        "min_rows": 8,
    },
    {
        "label": "Yowaki MAX Reijou",
        # AniList writes "Reijou"; every Arabic source writes "Reijo". The identity rule is
        # exact, so these are two different names and only the row's own spelling matches.
        # The app holds that spelling only because titlesFor() also carries the card's title.
        "names": ["Yowaki MAX Reijou Nano ni, Ratsuwan Konyakusha-sama no Kake ni Notte Shimatta",
                  "Yowaki MAX Reijo Nano ni, Ratsuwan Konyakusha-sama no Kake ni Notte Shimatta",
                  "Yowaki MAX Reijou"],
        "expected": "yowaki max reijou nano ni ratsuwan konyakusha sama no kake ni notte shimatta",
        "min_rows": 8,
    },
    {
        "label": "One Piece",
        "names": ["One Piece"],
        "expected": "one piece",
        "min_rows": 1000,
    },
    {
        "label": "Violet Evergarden",
        "names": ["Violet Evergarden"],
        "expected": "violet evergarden",
        "min_rows": 12,
    },
]


def fetch(url, timeout=TIMEOUT):
    request = urllib.request.Request(url, headers={"User-Agent": UA, "Accept": "*/*"})
    started = time.monotonic()
    with urllib.request.urlopen(request, timeout=timeout) as response:
        body = response.read()
        code = response.status
    return code, body, time.monotonic() - started


def text(url, timeout=TIMEOUT):
    code, body, seconds = fetch(url, timeout)
    return code, body.decode("utf-8", "replace"), seconds


FORMAT_WORDS = {"movie", "film", "special", "ova", "ona", "gekijouban"}


def same_identity(resolved, names):
    """The show, and not another show, another season or another format.

    Three things fail a row, and each of them is a real way a source answers with the wrong
    thing: the expected name is not in the resolved title at all (the Frieren-misfiling
    class), the resolved title names a different season (the Bleach الموسم 3 class), or it
    names a different format (the film standing in for the TV run, which is the class he
    reported tonight). A prefix or suffix of Arabic words is allowed, because that is how
    these sites write a title.
    """
    base, season = appmatch.identity(resolved)
    if season != 0:
        return False
    words = base.split()
    for name in names:
        wanted = appmatch.identity(name)[0].split()
        if not wanted or len(wanted) > len(words):
            continue
        if not any(words[i:i + len(wanted)] == wanted
                   for i in range(len(words) - len(wanted) + 1)):
            continue
        if ({w for w in words if w in FORMAT_WORDS}
                == {w for w in wanted if w in FORMAT_WORDS}):
            return True
    return False


# ---------------------------------------------------------------- snoanime

def snoanime(show):
    code, body, catalogue_seconds = text("https://snoanime.net/api/anime_proxy.php?action=list")
    entries = json.loads(body)
    titles = [e.get("title") or "" for e in entries]
    resolved = appmatch.pick(titles, show["names"])
    if resolved is None:
        return {"source": "snoanime", "resolved": None, "rows": 0,
                "catalogue_s": catalogue_seconds, "episodes_s": 0.0,
                "note": "no match in %d titles" % len(entries)}
    entry = next(e for e in entries if (e.get("title") or "") == resolved)
    code, body, episodes_seconds = text(
        "https://snoanime.net/api/anime_proxy.php?action=detail&id=%s&vr=2" % entry["id"])
    detail = json.loads(body)
    rows = detail.get("episodes") or []
    return {"source": "snoanime", "resolved": resolved, "rows": len(rows),
            "catalogue_s": catalogue_seconds, "episodes_s": episodes_seconds,
            "note": "id %s, %s" % (entry["id"], detail.get("title"))}


# ---------------------------------------------------------------- anime4up

A4UP_CLEAN = [
    (re.compile(r"الحلقة\s*\d+"), ""),
    (re.compile(r"مترجمة"), ""),
    (re.compile(r"اون لاين"), ""),
    (re.compile(r"أون لاين"), ""),
    (re.compile(r"\s+"), " "),
]


def a4up_title(raw):
    """Anime4upSource.cleanTitle."""
    for pattern, replacement in A4UP_CLEAN:
        raw = pattern.sub(replacement, raw)
    raw = raw.strip()
    for prefix in ("انمي ", "أنمي ", "انمي", "أنمي"):
        if raw.startswith(prefix):
            return raw[len(prefix):].strip()
    return raw


def anime4up(show):
    code, body, catalogue_seconds = text("https://anime4up.xyz/data/search_index.json")
    items = json.loads(body).get("items") or []
    shows = {}
    for item in items:
        title = a4up_title(item.get("title") or "")
        if not title or not item.get("id"):
            continue
        shows.setdefault(title, []).append(item)
    resolved = appmatch.pick(list(shows.keys()), show["names"])
    if resolved is None:
        return {"source": "anime4up", "resolved": None, "rows": 0,
                "catalogue_s": catalogue_seconds, "episodes_s": 0.0,
                "note": "no match in %d titles" % len(shows)}
    first = shows[resolved][0]
    code, body, episodes_seconds = text("https://anime4up.xyz/data/details/%s.json" % first["id"])
    try:
        detail = json.loads(body)
    except ValueError:
        detail = {}
    rows = [e for e in (detail.get("episodes") or [])
            if e.get("id") and int(e.get("number") or 0) > 0]
    return {"source": "anime4up", "resolved": resolved, "rows": len(rows),
            "catalogue_s": catalogue_seconds, "episodes_s": episodes_seconds,
            "note": "post %s, index %d entries" % (first["id"], len(items))}


# ---------------------------------------------------------------- shahiid

POSTER_BLOCK = re.compile(r'class="one-poster[^"]*"(.*?)(?=class="one-poster|$)', re.DOTALL)
BLOCK_LINK = re.compile(r'href="([^"]*/anime/[^"]+)"')
BLOCK_TITLE = re.compile(r"<h2[^>]*>(.*?)</h2>", re.DOTALL)
BLOCK_ALT = re.compile(r'alt="([^"]*)"')
EPISODE_LINK = re.compile(r'href="([^"]*/episodes/[^"]+)"')
TAGS = re.compile(r"<[^>]+>")


def shahiid(show, catalogue_cap=12, archive_cap=8):
    base = "https://shahiid-anime.net"
    catalogue = []
    pages = 0
    catalogue_seconds = 0.0
    for page in range(1, catalogue_cap + 1):
        url = base + ("/anime/" if page == 1 else "/anime/page/%d/" % page)
        try:
            code, body, seconds = text(url)
        except Exception:
            break
        catalogue_seconds += seconds
        if code != 200:
            break
        pages += 1
        found = 0
        for block in POSTER_BLOCK.findall(body):
            href = BLOCK_LINK.search(block)
            if href is None:
                continue
            slug = href.group(1).split("/anime/")[-1].strip("/")
            if not slug or "page" in slug:
                continue
            title = BLOCK_TITLE.search(block) or BLOCK_ALT.search(block)
            title = " ".join(TAGS.sub(" ", title.group(1)).split()) if title else ""
            if title:
                catalogue.append({"slug": slug, "title": title})
                found += 1
        if found == 0:
            break
    titles = [c["title"] for c in catalogue]
    resolved = appmatch.pick(titles, show["names"])
    if resolved is None:
        return {"source": "shahiid", "resolved": None, "rows": 0,
                "catalogue_s": catalogue_seconds, "episodes_s": 0.0,
                "note": "no match in %d titles over %d pages (its /anime/ listing is films and"
                        " ONAs, not TV series)" % (len(catalogue), pages)}
    slug = next(c["slug"] for c in catalogue if c["title"] == resolved)
    prefix = slug + "-ep-"
    rows = {}
    archive_pages = 0
    episodes_seconds = 0.0
    for page in range(1, archive_cap + 1):
        url = base + ("/episodes/" if page == 1 else "/episodes/page/%d/" % page)
        try:
            code, body, seconds = text(url)
        except Exception:
            break
        episodes_seconds += seconds
        if code != 200:
            break
        archive_pages += 1
        seen = 0
        for href in EPISODE_LINK.findall(body):
            episode_slug = href.split("/episodes/")[-1].strip("/")
            if not episode_slug.startswith(prefix):
                continue
            seen += 1
            number = re.search(r"-ep-(\d+)", episode_slug)
            if number:
                rows.setdefault(int(number.group(1)), href)
        if seen == 0 and page > 1:
            break
    return {"source": "shahiid", "resolved": resolved, "rows": len(rows),
            "catalogue_s": catalogue_seconds, "episodes_s": episodes_seconds,
            "note": "slug %s, %d catalogue pages, %d archive pages"
                    % (slug, pages, archive_pages)}


# ---------------------------------------------------------------- witanime

SHOW_ANCHOR = re.compile(r'href="([^"]*/anime/[^"]*)"[^>]*>(.*?)</a>', re.DOTALL)
WATCH_HREF = re.compile(r'href="([^"]*/watch/[^"]*)"')
WATCH_NUMBER = re.compile(r"/watch/[^/]+/(\d+)")


def witanime(show):
    host = "https://witanime.site"
    # slug -> (the card's own title, the text the app's parser reads off the card)
    candidates = {}
    catalogue_seconds = 0.0
    for name in show["names"]:
        url = host + "/search?q=" + urllib.parse.quote(name)
        try:
            code, body, seconds = text(url)
        except Exception:
            continue
        catalogue_seconds += seconds
        if code != 200:
            continue
        for href, inner in SHOW_ANCHOR.findall(body):
            slug = href.split("/anime/")[-1].split("/")[0].split("?")[0].strip()
            text_on_card = " ".join(TAGS.sub(" ", inner).split())
            alt = re.search(r'alt="([^"]+)"', inner)
            title = alt.group(1).strip() if alt else text_on_card
            if slug and title:
                candidates.setdefault(slug, (title, text_on_card))
        if candidates:
            break
    titles = [text_on_card for _, text_on_card in candidates.values()]
    # WitanimeSource.chooseShow: the identity rule first, then the shortest name that
    # literally contains a name we hold. The anchors on a search page wrap the whole card,
    # so their text is "TV Sousou no Frieren 2023 9.2" and only the second rule matches it.
    matched = appmatch.pick(titles, show["names"])
    if matched is None:
        wanted = [appmatch.normalised(n) for n in show["names"]
                  if len(appmatch.normalised(n)) > 3]
        containing = [t for t in titles
                      if any(w in appmatch.normalised(t) or appmatch.normalised(t) in w
                             for w in wanted)]
        matched = min(containing, key=len) if containing else None
    if matched is None:
        return {"source": "witanime", "resolved": None, "rows": 0,
                "catalogue_s": catalogue_seconds, "episodes_s": 0.0,
                "note": "no match in %d search results" % len(titles)}
    slug = next(s for s, (_, card) in candidates.items() if card == matched)
    resolved = candidates[slug][0]
    code, body, episodes_seconds = text(host + "/anime/" + slug)
    rows = set()
    for href in WATCH_HREF.findall(body):
        if "/watch/" not in href:
            continue
        number = WATCH_NUMBER.search(href)
        if number:
            rows.add(int(number.group(1)))
    return {"source": "witanime", "resolved": resolved, "rows": len(rows),
            "catalogue_s": catalogue_seconds, "episodes_s": episodes_seconds,
            "note": "slug %s (plain HTTP; on a Cloudflare network this goes through the browser)"
                    % slug}


# ---------------------------------------------------------------- blkom

def blkom(show):
    """blkom refuses a plain client with 403. The app reaches it through the browser
    clearance, which needs the device, so there is no number to report from here."""
    try:
        code, body, seconds = text("https://blkom.com/search?query="
                                   + urllib.parse.quote(show["names"][0]))
    except Exception as error:
        return {"source": "blkom", "resolved": None, "rows": 0, "catalogue_s": 0.0,
                "episodes_s": 0.0, "note": "unmeasurable: %s" % error}
    return {"source": "blkom", "resolved": None, "rows": 0, "catalogue_s": seconds,
            "episodes_s": 0.0,
            "note": "unmeasurable: plain client answered %d, the browser clearance is on-device"
                    % code}


SOURCES = [snoanime, anime4up, shahiid, witanime, blkom]


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--json", default="")
    args = parser.parse_args()

    failures = []
    report = []
    for show in SHOWS:
        rows = []
        for source in SOURCES:
            try:
                rows.append(source(show))
            except Exception as error:
                rows.append({"source": source.__name__, "resolved": None, "rows": 0,
                             "catalogue_s": 0.0, "episodes_s": 0.0,
                             "note": "error: %s" % error})
        for row in rows:
            row["total_s"] = row["catalogue_s"] + row["episodes_s"]
            row["expected"] = show["expected"]
            row["identity_ok"] = (None if row["resolved"] is None
                                  else same_identity(row["resolved"], show["names"]))
            row["rows_ok"] = row["rows"] >= show["min_rows"] if row["resolved"] else None
            if row["identity_ok"] is False:
                failures.append("%s: %s resolved to %r, which is not one of %r"
                                % (show["label"], row["source"], row["resolved"],
                                   show["names"]))
        answered = [r for r in rows if r["rows"] > 0]
        winner = min(answered, key=lambda r: r["total_s"]) if answered else None
        report.append({"show": show["label"], "sources": rows,
                       "cold_list_s": winner["total_s"] if winner else None,
                       "cold_list_source": winner["source"] if winner else None})

    for entry in report:
        print("")
        print("== %s" % entry["show"])
        for row in entry["sources"]:
            print("   %-9s %-7s rows=%-5s catalogue=%6.2fs episodes=%6.2fs total=%6.2fs  %s"
                  % (row["source"],
                     {True: "ok", False: "WRONG", None: "-"}[row["identity_ok"]],
                     row["rows"], row["catalogue_s"], row["episodes_s"], row["total_s"],
                     (row["resolved"] or "-")[:52]))
            if row["note"]:
                print("   %-9s   %s" % ("", row["note"]))
        print("   cold list = %s from %s"
              % ("%.2fs" % entry["cold_list_s"] if entry["cold_list_s"] else "nothing answered",
                 entry["cold_list_source"] or "-"))

    worst = max((e["cold_list_s"] or 0.0) for e in report)
    print("")
    print("cold listing, worst of the five shows: %.2fs (the old walk allowed one source 45s"
          " and asked them in series)" % worst)

    if args.json:
        with open(args.json, "w") as handle:
            json.dump(report, handle, ensure_ascii=False, indent=2)

    if failures:
        print("")
        for line in failures:
            print("WRONG SERIES: " + line)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
