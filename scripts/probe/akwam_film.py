#!/usr/bin/env python3
"""The akwam film path, end to end, from outside the phone.

Four steps, each reported with its status code, its size and its wall time:

  1. the sitemap            https://akwam.ss/sitemap/movies-0.xml
  2. a film's own page      the first /movie/ entry the sitemap lists
  3. the watch page         the first /watch/ link the film page carries, anchored to akwam
  4. the media file         a ranged GET (bytes 0-1023) of the best .mp4 the watch page names

Two things it also checks, because both are ways this path has failed before:

  * the film page may carry a youtube.com/watch trailer, which the old selector
    ("a[href*='/watch/']", first match) took as the player. The probe lists every /watch/
    link it found and says whether the anchored pick had to skip one.
  * a signed mp4 carries an expiry in its query string. If it does, storing the address
    instead of resolving it at tap time is a bug waiting for the expiry to pass, so the
    probe reports the address's query keys.

It fails loudly, with exit 1, when a step does not answer with the status it must.

    python3 scripts/probe/akwam_film.py [--json out.json]
"""
import argparse
import json
import re
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

UA = ("Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) "
      "Chrome/126.0.0.0 Mobile Safari/537.36")
BASE = "https://akwam.ss"
SITEMAP = BASE + "/sitemap/movies-0.xml"
TIMEOUT = 40
LOC = re.compile(r"<loc>([^<]+)</loc>")
WATCH_ANY = re.compile(r'href="([^"]*/watch/[^"]*)"')
MP4 = re.compile(r"""(https?://[^"'\s\\]+\.mp4[^"'\s\\]*)""")


def get(url, headers=None, timeout=TIMEOUT):
    # akwam's sitemap lists addresses with Arabic in the path; a request line is ASCII, so
    # the path is percent-encoded the way a browser sends it.
    url = urllib.parse.quote(url, safe=":/?&=#%+@!$'()*,;~[]")
    merged = {"User-Agent": UA, "Accept": "*/*"}
    merged.update(headers or {})
    request = urllib.request.Request(url, headers=merged)
    started = time.monotonic()
    try:
        with urllib.request.urlopen(request, timeout=timeout) as response:
            body = response.read()
            return {"url": url, "status": response.status, "bytes": len(body),
                    "seconds": time.monotonic() - started, "body": body,
                    "final_url": response.geturl(),
                    "content_range": response.headers.get("Content-Range", ""),
                    "content_type": response.headers.get("Content-Type", "")}
    except urllib.error.HTTPError as error:
        body = error.read() if hasattr(error, "read") else b""
        return {"url": url, "status": error.code, "bytes": len(body),
                "seconds": time.monotonic() - started, "body": body,
                "final_url": url, "content_range": "", "content_type": ""}


def decode(body):
    return body.decode("utf-8", "replace")


def resolution_of(url):
    name = url.rsplit("/", 1)[-1]
    match = re.search(r"(2160|1080|720|480|360)p", name) or re.search(r"(2160|1080|720|480|360)", name)
    return int(match.group(1)) if match else 0


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--json", default="")
    args = parser.parse_args()

    steps = []
    failures = []

    sitemap = get(SITEMAP)
    entries = LOC.findall(decode(sitemap["body"]))
    films = [url for url in entries if "/movie/" in url]
    steps.append({"step": "sitemap movies-0.xml", "status": sitemap["status"],
                  "bytes": sitemap["bytes"], "seconds": sitemap["seconds"],
                  "detail": "%d <loc>, %d of them /movie/" % (len(entries), len(films))})
    if sitemap["status"] != 200 or not films:
        failures.append("sitemap answered %d with %d films" % (sitemap["status"], len(films)))
        print_steps(steps)
        report(failures, steps, args.json)
        return 1

    film_url = films[0]
    film = get(film_url)
    film_html = decode(film["body"])
    watch_links = WATCH_ANY.findall(film_html)
    anchored = [link for link in watch_links if link.startswith(BASE)]
    foreign = [link for link in watch_links if not link.startswith(BASE)]
    steps.append({"step": "film page", "status": film["status"], "bytes": film["bytes"],
                  "seconds": film["seconds"], "url": film_url,
                  "detail": "%d /watch/ links, %d anchored to akwam, %d foreign: %s"
                            % (len(watch_links), len(anchored), len(foreign),
                               ", ".join(sorted({re.sub(r'^https?://([^/]+).*', r'\1', link)
                                                 for link in foreign})) or "none")})
    if film["status"] != 200:
        failures.append("film page answered %d" % film["status"])
    if not anchored:
        failures.append("the film page carries no /watch/ link on akwam itself")

    watch_url = anchored[0] if anchored else ""
    watch = get(watch_url) if watch_url else {"status": 0, "bytes": 0, "seconds": 0.0,
                                             "body": b"", "content_type": "", "url": ""}
    watch_html = decode(watch["body"])
    media = list(dict.fromkeys(MP4.findall(watch_html)))
    best = max(media, key=resolution_of) if media else ""
    query_keys = sorted(set(re.findall(r"[?&]([A-Za-z_]+)=", best)))
    steps.append({"step": "watch page", "status": watch["status"], "bytes": watch["bytes"],
                  "seconds": watch["seconds"], "url": watch_url,
                  "detail": "%d .mp4 addresses, best %sp%s"
                            % (len(media), resolution_of(best),
                               ", query keys " + ",".join(query_keys) if query_keys else "")})
    if watch["status"] != 200:
        failures.append("watch page answered %d" % watch["status"])
    if not best:
        failures.append("the watch page names no .mp4")

    if best:
        ranged = get(best, {"Range": "bytes=0-1023"})
        steps.append({"step": "ranged GET of the media file", "status": ranged["status"],
                      "bytes": ranged["bytes"], "seconds": ranged["seconds"], "url": best,
                      "detail": "Content-Range %r, Content-Type %r"
                                % (ranged["content_range"], ranged["content_type"])})
        if ranged["status"] not in (200, 206):
            failures.append("the media file answered %d to a ranged GET" % ranged["status"])
        if ranged["status"] == 206 and ranged["bytes"] > 1024:
            failures.append("a 206 answer carried %d bytes, more than the 1024 asked for"
                            % ranged["bytes"])

    print_steps(steps)
    report(failures, steps, args.json)
    return 1 if failures else 0


def print_steps(steps):
    for step in steps:
        print("%-28s %3s  %8.2fs  %9sB  %s"
              % (step["step"], step["status"], step["seconds"], step["bytes"], step["detail"]))
        if step.get("url"):
            print("%-28s      %s" % ("", step["url"]))


def report(failures, steps, path):
    if path:
        with open(path, "w") as handle:
            json.dump({"steps": [{k: v for k, v in step.items() if k != "body"}
                                 for step in steps], "failures": failures},
                      handle, indent=2)
    if failures:
        print("")
        for line in failures:
            print("FAILED: " + line)


if __name__ == "__main__":
    sys.exit(main())
