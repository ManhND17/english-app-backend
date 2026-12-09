"""Gemini call that fills the gaps the open datasets leave: topic, missing meaning, examples and translations."""

from __future__ import annotations

import hashlib
import json
import os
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


class GeminiClient:
    def __init__(self, cache_dir: Path, api_key: str | None = None, api_url: str | None = None,
                 delay_seconds: float = 1.0):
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
        request = {
            "word": record.word,
            "partOfSpeech": record.part_of_speech,
            "cefrLevel": record.cefr_level,
            "needs": sorted(record.needs()),
        }
        if record.examples:
            request["examples"] = [example["sentence"] for example in record.examples]
        return request

    def _call(self, prompt: str, attempts: int = 3) -> list:
        body = json.dumps({
            "contents": [{"parts": [{"text": prompt}]}],
            "generationConfig": {"responseMimeType": "application/json", "temperature": 0.2},
        }).encode("utf-8")
        for attempt in range(1, attempts + 1):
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
            except (urllib.error.URLError, KeyError, ValueError) as error:
                if attempt == attempts:
                    raise RuntimeError(f"Gemini request failed after {attempts} attempts: {error}") from error
                time.sleep(2 ** attempt)
        return []
