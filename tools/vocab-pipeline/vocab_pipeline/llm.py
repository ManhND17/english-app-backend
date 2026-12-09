"""Gemini call that fills the gaps the open datasets leave: topic, missing meaning, examples and translations."""

from __future__ import annotations

import hashlib
import json
import os
import re
import time
import urllib.error
import urllib.request
from pathlib import Path

from .enrich import Record

DEFAULT_API_URL = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash:generateContent"

INSTRUCTIONS = """You prepare entries for an English learning app for Vietnamese learners.
For every word in WORDS, return one JSON object in the output array, in the same order, with:
- "word": the word, unchanged.
- "topicId": the id from TOPICS whose theme fits the word best (an integer from the list, never invent one).
- "topicConfidence": a number from 0 to 1, how well that topic fits.
Fill the following ONLY when the word lists it in "needs":
- "ipa" (needs "ipa"): General American IPA between slashes, e.g. "/əˈbændən/".
- "definitionVi" (needs "definitionVi"): a short Vietnamese meaning for the given part of speech, at most 12 words,
  several senses separated by "; ".
- "examples" (needs "examples"): 1 or 2 natural sentences at the word's CEFR level that contain the word itself,
  each {"sentence": English, "translationVi": Vietnamese translation}.
- "translations" (needs "translations"): Vietnamese translations of the given "examples", in the same order.
Return only the JSON array."""


THROTTLE_CODES = {429, 503}
THROTTLE_ATTEMPTS = 6
FIRST_THROTTLE_WAIT_SECONDS = 30
MAX_THROTTLE_WAIT_SECONDS = 600
RETRY_DELAY_PATTERN = re.compile(r'"retryDelay"\s*:\s*"([\d.]+)s"')


def throttle_wait(error: urllib.error.HTTPError, throttles: int) -> float:
    """Seconds to wait: Google's own hint (Retry-After header or retryDelay in the body) if given, else a backoff."""
    header = error.headers.get("Retry-After") if error.headers else None
    if header and header.replace(".", "", 1).isdigit():
        return float(header) + 1
    try:
        match = RETRY_DELAY_PATTERN.search(error.read().decode("utf-8", errors="replace"))
    except OSError:
        match = None
    if match:
        return float(match.group(1)) + 1
    return float(FIRST_THROTTLE_WAIT_SECONDS * 2 ** (throttles - 1))


def word_request(record: Record) -> dict:
    """What a model (or a person) has to fill in for one word."""
    request = {
        "word": record.word,
        "partOfSpeech": record.part_of_speech,
        "cefrLevel": record.cefr_level,
        "needs": sorted(record.needs()),
    }
    if record.examples:
        request["examples"] = [example["sentence"] for example in record.examples]
    if record.definition_vi:
        request["definitionVi"] = record.definition_vi
    return request


class GeminiClient:
    def __init__(self, cache_dir: Path, api_key: str | None = None, api_url: str | None = None,
                 delay_seconds: float = 1.0):
        self.sleep = time.sleep
        self.api_key = api_key or os.environ.get("GEMINI_API_KEY")
        if not self.api_key:
            raise RuntimeError("GEMINI_API_KEY is not set (or run with --no-llm)")
        self.api_url = api_url or os.environ.get("GEMINI_API_URL", DEFAULT_API_URL)
        self.cache_dir = cache_dir
        self.delay_seconds = delay_seconds
        cache_dir.mkdir(parents=True, exist_ok=True)

    def complete(self, records: list[Record], topics: list[dict]) -> dict[str, dict]:
        """Answers keyed by lower-case word. Responses are cached, so a rerun does not pay for the same batch twice."""
        payload = {
            "TOPICS": [{"id": topic["id"], "name": topic["nameEn"]} for topic in topics],
            "WORDS": [self._word_request(record) for record in records],
        }
        prompt = INSTRUCTIONS + "\n\n" + json.dumps(payload, ensure_ascii=False)
        cache_file = self.cache_dir / (hashlib.sha256(prompt.encode("utf-8")).hexdigest() + ".json")
        if cache_file.exists():
            answers = json.loads(cache_file.read_text(encoding="utf-8"))
        else:
            answers = self._call(prompt)
            cache_file.write_text(json.dumps(answers, ensure_ascii=False), encoding="utf-8")
            time.sleep(self.delay_seconds)
        return {str(answer.get("word", "")).lower(): answer for answer in answers if isinstance(answer, dict)}

    @staticmethod
    def _word_request(record: Record) -> dict:
        return word_request(record)

    def _call(self, prompt: str, attempts: int = 3) -> list:
        body = json.dumps({
            "contents": [{"parts": [{"text": prompt}]}],
            "generationConfig": {"responseMimeType": "application/json", "temperature": 0.2},
        }).encode("utf-8")
        failures = throttles = 0
        while True:
            request = urllib.request.Request(self.api_url, data=body, method="POST", headers={
                "Content-Type": "application/json",
                "x-goog-api-key": self.api_key,
            })
            try:
                with urllib.request.urlopen(request, timeout=120) as response:
                    data = json.loads(response.read().decode("utf-8"))
                text = data["candidates"][0]["content"]["parts"][0]["text"]
                answers = json.loads(text)
                if isinstance(answers, list):
                    return answers
                raise ValueError("Gemini did not return a JSON array")
            except urllib.error.HTTPError as error:
                if error.code not in THROTTLE_CODES:
                    failures += 1
                    self._give_up_or_wait(failures, attempts, error)
                    continue
                throttles += 1
                wait = throttle_wait(error, throttles)
                if throttles > THROTTLE_ATTEMPTS or wait > MAX_THROTTLE_WAIT_SECONDS:
                    raise RuntimeError(
                        f"Gemini is rate limiting (HTTP {error.code}, asked to wait {wait:.0f}s): the daily quota may be "
                        "used up. Answers already received are cached; rerun the same command later to continue."
                    ) from error
                print(f"  Gemini rate limit (HTTP {error.code}), waiting {wait:.0f}s "
                      f"(retry {throttles}/{THROTTLE_ATTEMPTS})", flush=True)
                self.sleep(wait)
            except (urllib.error.URLError, KeyError, ValueError) as error:
                failures += 1
                self._give_up_or_wait(failures, attempts, error)

    def _give_up_or_wait(self, failures: int, attempts: int, error: Exception) -> None:
        if failures >= attempts:
            raise RuntimeError(f"Gemini request failed after {attempts} attempts: {error}") from error
        self.sleep(2 ** failures)
