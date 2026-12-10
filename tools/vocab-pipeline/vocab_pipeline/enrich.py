"""Builds one import record per word from the open datasets, and notes what is still missing for the LLM step."""

from __future__ import annotations

from dataclasses import dataclass, field

from .sources import WordEntry

AI_ASSISTED = "AI_ASSISTED"


@dataclass
class Record:
    word: str
    cefr_level: str
    part_of_speech: str | None
    ipa: str | None = None
    definition_vi: str | None = None
    examples: list[dict] = field(default_factory=list)
    topic_id: int | None = None
    flags: set[str] = field(default_factory=set)
    attribution: dict[str, str] = field(default_factory=dict)

    def needs(self) -> set[str]:
        missing = set()
        if not self.ipa:
            missing.add("ipa")
        if not self.definition_vi:
            missing.add("definitionVi")
        if not self.examples:
            missing.add("examples")
        elif any(not example.get("translationVi") for example in self.examples):
            missing.add("translations")
        if self.topic_id is None:
            missing.add("topic")
        return missing

    def to_row(self) -> dict:
        row = {
            "word": self.word,
            "partOfSpeech": self.part_of_speech,
            "cefrLevel": self.cefr_level,
            "ipaTranscription": self.ipa,
            "definitionVi": self.definition_vi,
            "topicId": self.topic_id,
            "exampleSentences": self.examples,
            "qualityFlags": sorted(self.flags),
            "attribution": dict(sorted(self.attribution.items())),
        }
        return {key: value for key, value in row.items() if value not in (None, [], {})}


def build_record(entry: WordEntry, ipa_variants: list[str] | None, translations: list[str],
                 examples: list[str]) -> Record:
    record = Record(
        word=entry.headword,
        cefr_level=entry.level,
        part_of_speech=", ".join(entry.pos)[:100] or None,
    )
    record.attribution.update({"word": entry.source, "cefrLevel": entry.source})
    if entry.pos:
        record.attribution["partOfSpeech"] = entry.source

    if ipa_variants:
        record.ipa = ipa_variants[0]
        record.attribution["ipaTranscription"] = "IPA_DICT"
        if len(set(ipa_variants)) > 1:
            record.flags.add("IPA_HETERONYM")

    if translations:
        record.definition_vi = "; ".join(translations)
        record.attribution["definitionVi"] = "WIKTIONARY"

    if examples:
        record.examples = [{"sentence": sentence} for sentence in examples]
        record.attribution["exampleSentences"] = "WIKTIONARY"

    record.attribution["audio"] = "AZURE_TTS"
    return record


def apply_llm(record: Record, answer: dict, topic_ids: set[int], min_topic_confidence: float) -> None:
    """Fills only what the datasets lacked. Content the model wrote itself is flagged for one-by-one review."""
    needs = record.needs()

    if "ipa" in needs and answer.get("ipa"):
        record.ipa = str(answer["ipa"]).strip()
        record.attribution["ipaTranscription"] = AI_ASSISTED
        record.flags.add("IPA_MISSING")

    if "definitionVi" in needs and answer.get("definitionVi"):
        record.definition_vi = str(answer["definitionVi"]).strip()
        record.attribution["definitionVi"] = AI_ASSISTED
        record.flags.add("AI_GENERATED")

    if "examples" in needs and answer.get("examples"):
        record.examples = [
            {"sentence": str(example.get("sentence", "")).strip(),
             "translationVi": str(example.get("translationVi", "")).strip() or None}
            for example in answer["examples"] if example.get("sentence")
        ][:2]
        record.attribution["exampleSentences"] = AI_ASSISTED
        record.flags.add("AI_GENERATED")
    elif "translations" in needs and answer.get("translations"):
        # Machine translation of a sourced sentence: attributed, but not flagged, so it can go through bulk review.
        for example, translation in zip(record.examples, answer["translations"]):
            if not example.get("translationVi") and translation:
                example["translationVi"] = str(translation).strip()
        record.attribution["exampleTranslations"] = AI_ASSISTED

    topic_id = answer.get("topicId")
    if isinstance(topic_id, int) and topic_id in topic_ids:
        record.topic_id = topic_id
        confidence = answer.get("topicConfidence")
        if not isinstance(confidence, (int, float)) or confidence < min_topic_confidence:
            record.flags.add("TOPIC_UNCERTAIN")
