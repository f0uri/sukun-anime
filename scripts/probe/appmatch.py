"""A port of the app's own matching rules, so the probes apply the same rule the app does.

Every function here is a line-by-line port of Kotlin that is already shipped:

  Catalogue.normalised / Catalogue.season   app/src/main/java/com/youssef/sukun/data/source/Streams.kt
  Streams.identity / extraWords / seasonOf  app/src/main/java/com/youssef/sukun/data/source/Streams.kt
  Streams.pick / agreesWith                 app/src/main/java/com/youssef/sukun/data/source/Streams.kt
  Streams.baseOf / searchNames              app/src/main/java/com/youssef/sukun/data/source/Streams.kt

Why a port and not the real code: the real code lives in an Android module and half of it
runs inside a WebView, which a machine outside the phone cannot do. What can be checked
outside the phone is the HTTP the sources answer and the rule that turns their titles into a
match. This file is that rule. When the Kotlin changes, change this file in the same commit;
the probe's whole value is that it applies the shipped rule, not an approximation of it.
"""
import re

SEASON_WORDS = {
    "الاول": 1, "الأول": 1, "الحادي": 1,
    "الثاني": 2, "الثانيه": 2, "الثانية": 2,
    "الثالث": 3, "الثالثه": 3, "الثالثة": 3,
    "الرابع": 4, "الرابعه": 4, "الرابعة": 4,
    "الخامس": 5, "الخامسه": 5, "الخامسة": 5,
    "السادس": 6, "السابع": 7, "الثامن": 8, "التاسع": 9, "العاشر": 10,
}
LATIN_ORDINALS = {"first": 1, "second": 2, "third": 3, "fourth": 4, "fifth": 5, "sixth": 6}
ARABIC = re.compile(r"[\u0600-\u06FF]")
NOT_IDENTITY = re.compile(r"[^a-z0-9\u0600-\u06FF]+")


def normalised(value):
    """Catalogue.normalised: lowercase, no diacritics, no decorations, one Arabic form."""
    text = value.lower()
    text = text.replace("انمي", " ").replace("أنمي", " ")
    text = re.sub(r"الحلقة\s*\d+", "", text)
    text = NOT_IDENTITY.sub(" ", text)
    return " ".join(text.split())


def season_of(text):
    season = 0
    for match in re.finditer(r"(?:الموسم|الجزء|part|season)\s*([^\s]+)", text):
        token = match.group(1)
        value = SEASON_WORDS.get(token) or LATIN_ORDINALS.get(token)
        if value is None:
            try:
                value = int(token)
            except ValueError:
                value = 0
        season = max(season, value)
    for match in re.finditer(r"\b(\d+)(?:st|nd|rd|th)\s+season\b", text):
        season = max(season, int(match.group(1)))
    for word, value in LATIN_ORDINALS.items():
        if value > season and re.search(r"\b" + word + r"\s+season\b", text):
            season = value
    return 0 if season == 1 else season


def identity(raw):
    """Streams.identity: (base name words, season)."""
    text = raw.lower()
    text = text.replace("انمي", " ").replace("أنمي", " ").replace("جميع حلقات", " ")
    text = re.sub(r"الحلقة\s*\d+", " ", text)
    text = re.sub(r"حلقة\s*\d+", " ", text)
    for word in ["والاخيرة", "والأخيرة", "الاخيرة", "الأخيرة", "مترجمة", "مترجم",
                 "مدبلجة", "مدبلج", "اون لاين", "أون لاين", "اونلاين"]:
        text = text.replace(word, " ")
    season = season_of(text)
    text = re.sub(r"(?:الموسم|الجزء|part|season)\s*[^\s]+", " ", text)
    text = re.sub(r"\b\d+(?:st|nd|rd|th)\s+season\b", " ", text)
    text = re.sub(r"\b(first|second|third|fourth|fifth|sixth)\s+season\b", " ", text)
    base = normalised(text)
    if season == 0:
        tail = base.rsplit(" ", 1)[-1] if " " in base else ""
        if tail:
            try:
                number = int(tail)
                if 2 <= number <= 9:
                    season = number
                    base = base[: -len(tail) - 1].strip()
            except ValueError:
                pass
    return base, season


def extra_words(one, other):
    """Streams.extraWords: -1 when they are not the same name, else words added."""
    a = [w for w in one.split(" ") if w]
    b = [w for w in other.split(" ") if w]
    if not a or not b:
        return -1
    longer, shorter = (a, b) if len(a) >= len(b) else (b, a)
    start = -1
    for index in range(0, len(longer) - len(shorter) + 1):
        if longer[index:index + len(shorter)] == shorter:
            start = index
            break
    if start < 0:
        return -1
    added = [w for i, w in enumerate(longer) if i < start or i >= start + len(shorter)]
    if not added:
        return 0
    return len(added) if all(ARABIC.search(w) for w in added) else -1


def pick(catalogue, titles):
    """Streams.pick: the best candidate for any name, or None when nothing is certain."""
    wanted = [w for w in (identity(t) for t in titles) if w[0]]
    if not wanted:
        return None
    best, best_extra = None, 2 ** 31 - 1
    for candidate in catalogue:
        here = identity(candidate)
        if not here[0]:
            continue
        for want in wanted:
            if here[1] != want[1]:
                continue
            extra = extra_words(here[0], want[0])
            if extra < 0:
                continue
            if extra < best_extra:
                best, best_extra = candidate, extra
    return best


FORMAT_TAIL = re.compile(
    r"\s*(pilot\s+movie|the\s+movie|movie|film|pilot|special|ova|ona|gekijouban|劇場版|パイロット版|映像特典)\s*$",
    re.IGNORECASE,
)


def base_of(title):
    """Streams.baseOf: the show behind a decorated title, or "" when there is nothing to cut."""
    def strip(text):
        current = text.strip()
        changed = True
        while changed:
            nxt = FORMAT_TAIL.sub("", current).strip()
            changed = nxt != current
            current = nxt
        current = re.sub(r"\s*[\(\[].*?[\)\]]", " ", current)
        current = " ".join(current.split())
        return current.rstrip(":-–— ")

    candidates = [strip(title), strip(title.split(":")[0])]
    candidates = [c for c in candidates if c and c.lower() != title.strip().lower()]
    candidates = [c for c in candidates
                  if len([w for w in c.split(" ") if w]) >= 2 or len(c) >= 6]
    return max(candidates, key=len) if candidates else ""


def search_names(titles):
    """Streams.searchNames: every name we hold, plus the base of each decorated one."""
    out = []
    for title in titles:
        clean = title.strip()
        if clean and not any(clean.lower() == o.lower() for o in out):
            out.append(clean)
    for title in titles:
        base = base_of(title)
        if base and not any(base.lower() == o.lower() for o in out):
            out.append(base)
    return out


def agrees_with(row_title, titles):
    """Streams.agreesWith: whether a row's own title shares a name with the show."""
    here = normalised(row_title)
    if len(here) < 3:
        return False
    for title in titles:
        wanted = normalised(title)
        if len(wanted) >= 3 and (wanted in here or here in wanted):
            return True
    return False
