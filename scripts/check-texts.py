#!/usr/bin/env python3
"""Fails when a screen contains visible text outside the string resources, or a resource breaks the vocabulary of docs/TEXT_AND_COPY_AUDIT.md.
Usage: python3 -I scripts/check-texts.py"""
import glob, os, re, sys
os.chdir(os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))


def literals(s):
    """Every Kotlin string literal as (position, text without templates), also those inside templates."""
    out, i = [], 0

    def string(i):
        j, text = i + 1, ""
        while s[j] != '"':
            if s[j] == "\\": text += s[j:j + 2]; j += 2; continue
            if s.startswith("${", j):
                depth, k = 1, j + 2
                while depth:
                    if s[k] == '"': k = string(k); continue
                    if s[k] == "'": k += 4 if s[k + 1] == "\\" else 3; continue
                    depth += (s[k] == "{") - (s[k] == "}"); k += 1
                text += "\0"; j = k; continue
            text += s[j]; j += 1
        out.append((i, text)); return j + 1

    while i < len(s):
        if s.startswith("//", i): i = s.find("\n", i); i = len(s) if i < 0 else i
        elif s.startswith("/*", i): i = s.index("*/", i) + 2
        elif s.startswith('"""', i): j = s.index('"""', i + 3); out.append((i, s[i + 3:j])); i = j + 3
        elif s[i] == "'": i += 8 if s.startswith("\\u", i + 1) else 4 if s[i + 1] == "\\" else 3
        elif s[i] == '"': i = string(i)
        else: i += 1
    return out


# Names, keys and patterns that nobody reads on a screen.
SKIP = re.compile(r'(testTag\(|key = |ofPattern\(|error\(|Regex\(|Suppress(Lint)?\(|item\(|startsWith\(|contains\(|role == )$')
KNOWN = {"YouTube", "Speaker", "d MMMM", "d MMMM yyyy", "No Navigator", "En", "Sonivo", "Liked Audio",  # the last one is the name in old databases
         "AudioEffects", "$what not available", "Nothing to resume"}  # log
files = [f for p in ("core/ui", "feature/*", "app", "service/*") for f in glob.glob(p + "/src/main/kotlin/**/*.kt", recursive=True) if not f.endswith(("Theme.kt", "Navigation.kt", "YouTube.kt", "YouTubePlayer.kt", "ImageCache.kt"))] + ["app/src/main/kotlin/com/sonivo/audio/SonivoNavigation.kt"]
bad = []
for f in files:
    s = open(f, encoding="utf-8").read()
    for at, t in literals(s):
        words = re.sub(r"\$\w+", "", t.replace("\0", "")).strip(" ·#%/:")
        if t in KNOWN or not re.search(r"[A-Za-z]{2}", words) or not (words[:1].isupper() or " " in words) or SKIP.search(s[max(0, at - 24):at]): continue
        bad.append(f"{f}:{s.count(chr(10), 0, at) + 1}: visible text outside the resources: {t[:60]!r}")
# One word per thing; British spelling; sentence case.
RULES = [(r"\b[Cc]atalogs?\b", "catalogue"), (r"\blicenses?\b", "licence"), (r"\b[Ee]qualizer\b", "equaliser"), (r"\b[Nn]ormalize\b", "normalise"), (r"Liked Audio|Downloaded Audio|Your Library|Saved Videos|Audio Sources", "Liked, Downloads, Library, Saved videos, Audio sources"), (r"Try Again|\bRetry\b", "Try again"), (r"\bfavou?rites?\b", "Liked"), (r" & (?!Hilt)", "and"), (r"TODO|FIXME|[Ll]orem", "a real text")]
for f in sorted(set(glob.glob("*/*/src/*/res/values/*.xml") + glob.glob("*/src/*/res/values/*.xml"))):
    for _, name, inner in re.findall(r'<(string|plurals|string-array)\s[^>]*?name="(\w+)"[^>]*>(.*?)</\1>', open(f, encoding="utf-8").read(), re.S):
        text = re.sub(r"<[^>]+>", " ", inner)
        for pattern, want in RULES:
            if re.search(pattern, text.replace("&amp;", "&")): bad.append(f"{f}: {name}: {text[:60]!r}, use: {want}")
print("\n".join(sorted(set(bad))) or f"ok, {len(set(files))} files, texts only in resources, one vocabulary")
sys.exit(bool(bad))
