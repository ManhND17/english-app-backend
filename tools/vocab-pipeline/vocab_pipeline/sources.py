"""Download and parse the open datasets: CEFR-J / Octanove word lists, ipa-dict and Kaikki (Wiktionary)."""

from __future__ import annotations

import csv
import json
import re
import time
import urllib.error
import urllib.parse
import urllib.request
from dataclasses import dataclass, field
from pathlib import Path

CEFRJ_URL = ("https://raw.githubusercontent.com/openlanguageprofiles/olp-en-cefrj/master/"
             "cefrj-vocabulary-profile-1.5.csv")
OCTANOVE_URL = ("https://raw.githubusercontent.com/openlanguageprofiles/olp-en-cefrj/master/"
                "octanove-vocabulary-profile-c1c2-1.0.csv")
IPA_DICT_URL = "https://raw.githubusercontent.com/open-dict-data/ipa-dict/master/data/en_US.txt"
KAIKKI_WORD_URL = "https://kaikki.org/dictionary/English/meaning/{first}/{prefix}/{word}.jsonl"

USER_AGENT = "vocab-pipeline/1.0 (educational English learning app)"
LEVELS = ["A1", "A2", "B1", "B2", "C1", "C2"]
ALLOWED_WORD_CHARS = set(" '-.")

# CEFR-J part-of-speech names -> Wiktionary (wiktextract) "pos" values.
POS_TO_WIKTIONARY = {
    "noun": {"noun"}, "verb": {"verb"}, "adjective": {"adj"}, "adverb": {"adv"}, "preposition": {"prep"},
    "pronoun": {"pron"}, "determiner": {"det", "article"}, "conjunction": {"conj"}, "interjection": {"intj"},
    "number": {"num"},
}


def wiktionary_pos(pos: str) -> set[str]:
    if pos in POS_TO_WIKTIONARY:
        return POS_TO_WIKTIONARY[pos]
    return {"verb"} if "verb" in pos else set()


@dataclass
class WordEntry:
    headword: str
    level: str
    source: str
    pos: list[str] = field(default_factory=list)


def download(url: str, target: Path) -> Path:
    if target.exists() and target.stat().st_size > 0:
        return target
    target.parent.mkdir(parents=True, exist_ok=True)
    request = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
    with urllib.request.urlopen(request, timeout=60) as response:
        target.write_bytes(response.read())
    return target


def is_valid_word(word: str) -> bool:
    return bool(word) and word[0].isalpha() and all(ch.isalpha() or ch in ALLOWED_WORD_CHARS for ch in word)


def load_word_list(path: Path, source: str, words: dict[str, WordEntry] | None = None) -> dict[str, WordEntry]:
    """Merges rows of a CEFR-J style CSV by headword: lowest level wins, parts of speech are collected."""
    words = {} if words is None else words
    with path.open(encoding="utf-8", newline="") as handle:
        for row in csv.DictReader(handle):
            headword = row["headword"].split("/")[0].strip()
            level = row["CEFR"].strip().upper()[:2]
            pos = row["pos"].strip()
            if not is_valid_word(headword) or level not in LEVELS:
                continue
            key = headword.lower()
            entry = words.get(key)
            if entry is None:
                words[key] = WordEntry(headword, level, source, [pos] if pos else [])
                continue
            if LEVELS.index(level) < LEVELS.index(entry.level):
                entry.level, entry.source = level, source
            if pos and pos not in entry.pos:
                entry.pos.append(pos)
    return words


def load_ipa(path: Path) -> dict[str, list[str]]:
    """ipa-dict lines look like `abandon\t/əˈbændən/` or `record\t/ˈɹɛkɝd/, /ɹɪˈkɔɹd/`."""
    ipa: dict[str, list[str]] = {}
    with path.open(encoding="utf-8") as handle:
        for line in handle:
            if "\t" not in line:
                continue
            word, values = line.rstrip("\n").split("\t", 1)
            variants = [value.strip() for value in values.split(",") if value.strip()]
            if variants:
                ipa.setdefault(word.strip().lower(), variants)
    return ipa


def kaikki_url(word: str) -> str:
    quoted = urllib.parse.quote(word, safe="")
    return KAIKKI_WORD_URL.format(first=urllib.parse.quote(word[0], safe=""),
                                  prefix=urllib.parse.quote(word[:2], safe=""), word=quoted)


def fetch_kaikki(word: str, cache_dir: Path, delay_seconds: float = 0.3) -> list[dict]:
    """Wiktionary entries of an English word, cached on disk; a word Kaikki does not know yields an empty list."""
    cache_dir.mkdir(parents=True, exist_ok=True)
    cache_file = cache_dir / (urllib.parse.quote(word, safe="") + ".json")
    if cache_file.exists():
        return json.loads(cache_file.read_text(encoding="utf-8"))
    request = urllib.request.Request(kaikki_url(word), headers={"User-Agent": USER_AGENT})
    entries: list[dict] = []
    try:
        with urllib.request.urlopen(request, timeout=30) as response:
            for line in response.read().decode("utf-8").splitlines():
                if line.strip():
                    entries.append(json.loads(line))
    except urllib.error.HTTPError as error:
        if error.code != 404:
            raise
    time.sleep(delay_seconds)
    cache_file.write_text(json.dumps(entries, ensure_ascii=False), encoding="utf-8")
    return entries


UNSUITABLE_SENSE_TAGS = {"slang", "informal", "colloquial", "vulgar", "derogatory", "offensive", "obsolete", "archaic",
                         "dated", "rare", "dialectal", "proscribed", "figuratively", "humorous", "ironic"}
LETTER_NAME_SENSE = re.compile(r"\bletter\b", re.IGNORECASE)
MAX_EXAMPLE_WORDS = 14


def is_suitable_example(text: str, word: str) -> bool:
    """A full sentence a beginner can read: not a fragment, not too long, containing the word itself."""
    return (15 <= len(text) <= 140 and len(text.split()) <= MAX_EXAMPLE_WORDS and text[-1] in ".!?"
            and word.lower() in text.lower())


def parse_kaikki(entries: list[dict], word: str, pos: list[str],
                 max_translations: int = 3, max_examples: int = 2) -> tuple[list[str], list[str]]:
    """Vietnamese translations and short example sentences, preferring entries of the CEFR-J parts of speech."""
    wanted = set().union(*(wiktionary_pos(p) for p in pos))
    matching = [entry for entry in entries if entry.get("pos") in wanted] if wanted else []
    selected = matching or entries

    translations: list[str] = []
    examples: list[str] = []
    lowered = word.lower()
    for entry in selected:
        candidates = list(entry.get("translations") or [])
        for sense in entry.get("senses") or []:
            candidates.extend(sense.get("translations") or [])
            if UNSUITABLE_SENSE_TAGS & set(sense.get("tags") or []):
                continue
            for example in sense.get("examples") or []:
                text = (example.get("text") or "").strip()
                # Dated literary quotations (type "quotation" or with a "ref") read badly in a beginner app.
                if example.get("type") != "example" or example.get("ref") or "\n" in text:
                    continue
                if is_suitable_example(text, lowered) and text not in examples:
                    examples.append(text)
        for translation in candidates:
            value = (translation.get("word") or "").strip()
            # "bê" and "bờ" translate the name of the letter B, not the word "bee".
            if LETTER_NAME_SENSE.search(translation.get("sense") or ""):
                continue
            if translation.get("code") == "vi" and value and value not in translations:
                translations.append(value)
    return translations[:max_translations], examples[:max_examples]


def load_topics(path: Path) -> list[dict]:
    """Accepts the raw response of GET /api/v1/topic (ApiResponse<PageResponse>) or a plain list of topics."""
    data = json.loads(path.read_text(encoding="utf-8"))
    if isinstance(data, dict):
        data = data.get("data", data)
    if isinstance(data, dict):
        data = data.get("content", [])
    topics = [topic for topic in data if isinstance(topic, dict) and "id" in topic and "nameEn" in topic]
    if not topics:
        raise ValueError(f"No topic with id and nameEn in {path}")
    return topics
