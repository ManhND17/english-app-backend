"""Checks every row against the backend contract (VocabularyImportRow) plus content rules, before upload."""

from __future__ import annotations

from .sources import is_valid_word

KNOWN_FLAGS = {"AI_GENERATED", "IPA_MISSING", "IPA_HETERONYM", "MEANING_MISSING", "EXAMPLE_MISSING", "TOPIC_UNCERTAIN"}
KNOWN_SOURCES = {"CEFR_J", "OCTANOVE", "WIKTIONARY", "IPA_DICT", "AZURE_TTS", "AI_ASSISTED"}
LEVELS = {"A1", "A2", "B1", "B2", "C1", "C2"}
IPA_CHARS = set("abcdefghijklmnopqrstuvwxyzæɑɒɔəɚɛɜɝɪʊʌθðŋʃʒʤʧɡɹɾʔˈˌːˑ.()/ ʰ̩ɫɐɨʉɵɘɞɤɯɲɳɴʎʁʀχɣβɸçʝ")


def mentions_word(sentence: str, word: str) -> bool:
    """True when the sentence contains the word or an inflected form of it (stem match for words over 4 letters)."""
    lowered_sentence = sentence.lower()
    lowered_word = word.lower()
    if lowered_word in lowered_sentence:
        return True
    if " " in lowered_word or len(lowered_word) <= 4:
        return False
    return lowered_word[:-2] in lowered_sentence


def problems(row: dict) -> list[str]:
    found: list[str] = []
    word = row.get("word") or ""
    if not is_valid_word(word) or len(word) > 150:
        found.append("Từ không hợp lệ hoặc quá 150 ký tự")
    if len(row.get("partOfSpeech") or "") > 100:
        found.append("Từ loại quá 100 ký tự")
    if row.get("cefrLevel") not in LEVELS:
        found.append("Trình độ CEFR không hợp lệ")

    ipa = row.get("ipaTranscription") or ""
    if not ipa.strip():
        found.append("Thiếu phiên âm IPA")
    elif len(ipa) > 300 or not set(ipa.lower()) <= IPA_CHARS:
        found.append("Phiên âm IPA chứa ký tự lạ hoặc quá dài")

    definition = row.get("definitionVi") or ""
    if not definition.strip():
        found.append("Thiếu nghĩa tiếng Việt")
    elif len(definition) > 2000:
        found.append("Nghĩa tiếng Việt quá 2000 ký tự")

    if not isinstance(row.get("topicId"), int):
        found.append("Chưa chọn được chủ đề")

    examples = row.get("exampleSentences") or []
    if not examples:
        found.append("Thiếu câu ví dụ")
    elif len(examples) > 5:
        found.append("Quá 5 câu ví dụ")
    else:
        for example in examples:
            sentence = example.get("sentence") or ""
            if not sentence.strip() or len(sentence) > 500 or len(example.get("translationVi") or "") > 500:
                found.append("Câu ví dụ rỗng hoặc quá 500 ký tự")
                break
        if not any(mentions_word(example.get("sentence") or "", word) for example in examples):
            found.append("Không câu ví dụ nào chứa từ (mini-game cần câu chứa từ)")

    unknown_flags = set(row.get("qualityFlags") or []) - KNOWN_FLAGS
    if unknown_flags:
        found.append("Cờ chất lượng lạ: " + ", ".join(sorted(unknown_flags)))
    attribution = row.get("attribution") or {}
    unknown_sources = set(attribution.values()) - KNOWN_SOURCES
    if unknown_sources:
        found.append("Nguồn lạ: " + ", ".join(sorted(unknown_sources)))
    if len(attribution) > 20:
        found.append("Quá nhiều mục ghi nguồn")
    return found
