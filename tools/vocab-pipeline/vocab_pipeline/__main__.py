"""Builds bundle.jsonl for POST /api/v1/admin/vocabulary-imports. Run `python -m vocab_pipeline --help`."""

from __future__ import annotations

import argparse
import json
import random
import sys
from collections import Counter
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

from . import sources
from .enrich import Record, apply_llm, build_record
from .validate import problems


def parse_args(argv: list[str]) -> argparse.Namespace:
    parser = argparse.ArgumentParser(prog="vocab_pipeline", description=__doc__)
    parser.add_argument("--topics", type=Path, required=True,
                        help="JSON from GET /api/v1/topic?size=500 (or a list of {id, nameEn})")
    parser.add_argument("--levels", default="A1,A2", help="CEFR levels to export, e.g. A1,A2 (default)")
    parser.add_argument("--existing-words", type=Path,
                        help="Text file, one word per line, already in the app: they are left out")
    parser.add_argument("--limit", type=int, help="Stop after this many words (trial runs)")
    parser.add_argument("--sample-seed", type=int,
                        help="With --limit: pick that many words at random (repeatable) instead of the first ones")
    parser.add_argument("--out", type=Path, default=Path("out"))
    parser.add_argument("--cache", type=Path, default=Path("cache"))
    parser.add_argument("--no-llm", action="store_true",
                        help="Skip Gemini: words the datasets cannot complete end up in rejected.jsonl")
    parser.add_argument("--llm-batch", type=int, default=20)
    parser.add_argument("--min-topic-confidence", type=float, default=0.6)
    parser.add_argument("--export-needs", type=Path,
                        help="Write what is still missing per word (JSON lines) and stop, so it can be filled by hand")
    parser.add_argument("--answers", type=Path, nargs="+",
                        help="JSON lines of answers in the Gemini format, applied in order before Gemini is called; replaceExamples and replaceDefinition swap out sourced content")
    parser.add_argument("--workers", type=int, default=4,
                        help="Parallel Wiktionary downloads and Gemini calls (1 = one at a time)")
    return parser.parse_args(argv)


def load_words(cache: Path, levels: set[str], existing: set[str], limit: int | None,
               seed: int | None = None) -> list[sources.WordEntry]:
    words = sources.load_word_list(sources.download(sources.CEFRJ_URL, cache / "cefrj-vocabulary-profile-1.5.csv"),
                                   "CEFR_J")
    sources.load_word_list(sources.download(sources.OCTANOVE_URL, cache / "octanove-vocabulary-profile-c1c2-1.0.csv"),
                           "OCTANOVE", words)
    selected = [entry for key, entry in words.items() if entry.level in levels and key not in existing]
    selected.sort(key=lambda entry: (sources.LEVELS.index(entry.level), entry.headword.lower()))
    if limit and seed is not None and len(selected) > limit:
        chosen = set(random.Random(seed).sample(range(len(selected)), limit))
        return [entry for index, entry in enumerate(selected) if index in chosen]
    return selected[:limit] if limit else selected


def build_records(words: list[sources.WordEntry], cache: Path, workers: int = 1) -> list[Record]:
    ipa = sources.load_ipa(sources.download(sources.IPA_DICT_URL, cache / "ipa-dict-en_US.txt"))

    def build(entry: sources.WordEntry) -> Record:
        entries = sources.fetch_kaikki(entry.headword, cache / "kaikki")
        translations, examples = sources.parse_kaikki(entries, entry.headword, entry.pos)
        return build_record(entry, ipa.get(entry.headword.lower()), translations, examples)

    records = []
    with ThreadPoolExecutor(max_workers=max(1, workers)) as pool:
        for index, record in enumerate(pool.map(build, words), 1):
            records.append(record)
            if index % 100 == 0:
                print(f"  {index}/{len(words)} words enriched", file=sys.stderr)
    return records


def fill_with_llm(records: list[Record], topics: list[dict], cache: Path, batch_size: int,
                  min_confidence: float, workers: int = 1) -> None:
    from .llm import GeminiClient

    client = GeminiClient(cache / "gemini")
    topic_ids = {int(topic["id"]) for topic in topics}
    pending = [record for record in records if record.needs()]
    batches = [pending[start:start + batch_size] for start in range(0, len(pending), batch_size)]
    done = 0
    with ThreadPoolExecutor(max_workers=max(1, workers)) as pool:
        for batch, answers in zip(batches, pool.map(lambda group: client.complete(group, topics), batches)):
            for record in batch:
                answer = answers.get(record.word.lower())
                if answer:
                    apply_llm(record, answer, topic_ids, min_confidence)
            done += len(batch)
            print(f"  {done}/{len(pending)} words completed by Gemini", file=sys.stderr)


def export_needs(records: list[Record], target: Path) -> int:
    from .llm import word_request

    pending = [word_request(record) for record in records if record.needs()]
    target.parent.mkdir(parents=True, exist_ok=True)
    lines = [json.dumps(item, ensure_ascii=False) for item in pending]
    target.write_text("".join(line + "\n" for line in lines), encoding="utf-8")
    return len(pending)


def clear_replaced(record: Record, answer: dict) -> None:
    """An answer may replace sourced content that is unsuitable for beginners; the new text then counts as AI-written."""
    if answer.get("replaceExamples"):
        record.examples = []
        record.attribution.pop("exampleSentences", None)
        record.attribution.pop("exampleTranslations", None)
    if answer.get("replaceDefinition"):
        record.definition_vi = None
        record.attribution.pop("definitionVi", None)


def apply_answers(records: list[Record], answers_files: list[Path], topics: list[dict], min_confidence: float) -> int:
    """Files are applied in order; a later file only fills what is still missing."""
    topic_ids = {int(topic["id"]) for topic in topics}
    touched: set[str] = set()
    for answers_file in answers_files:
        answers = {}
        for line in answers_file.read_text(encoding="utf-8").splitlines():
            if line.strip():
                answer = json.loads(line)
                answers[str(answer.get("word", "")).lower()] = answer
        for record in records:
            answer = answers.get(record.word.lower())
            if not answer:
                continue
            clear_replaced(record, answer)
            if record.needs():
                apply_llm(record, answer, topic_ids, min_confidence)
                touched.add(record.word.lower())
    return len(touched)


def write_outputs(records: list[Record], out: Path) -> tuple[int, int]:
    out.mkdir(parents=True, exist_ok=True)
    accepted, rejected = 0, 0
    reasons: Counter[str] = Counter()
    flags: Counter[str] = Counter()
    sources_used: Counter[str] = Counter()
    levels: Counter[str] = Counter()
    with (out / "bundle.jsonl").open("w", encoding="utf-8", newline="\n") as bundle, \
            (out / "rejected.jsonl").open("w", encoding="utf-8", newline="\n") as rejects:
        for record in records:
            row = record.to_row()
            found = problems(row)
            if found:
                rejected += 1
                reasons.update(found)
                rejects.write(json.dumps({"row": row, "problems": found}, ensure_ascii=False) + "\n")
                continue
            accepted += 1
            flags.update(row.get("qualityFlags") or ["(không cờ)"])
            levels[row["cefrLevel"]] += 1
            sources_used.update(f"{field}={code}" for field, code in row.get("attribution", {}).items())
            bundle.write(json.dumps(row, ensure_ascii=False) + "\n")
    (out / "report.md").write_text(report(accepted, rejected, levels, flags, reasons, sources_used), encoding="utf-8")
    return accepted, rejected


def report(accepted: int, rejected: int, levels: Counter, flags: Counter, reasons: Counter,
           sources_used: Counter) -> str:
    lines = ["# Báo cáo pipeline từ vựng", "",
             f"- Đạt, đưa vào `bundle.jsonl`: **{accepted}**",
             f"- Bị loại, xem `rejected.jsonl`: **{rejected}**", "",
             "## Theo trình độ", ""]
    lines += [f"- {level}: {count}" for level, count in sorted(levels.items())]
    lines += ["", "## Cờ chất lượng (từ có cờ phải duyệt từng từ)", ""]
    lines += [f"- {flag}: {count}" for flag, count in flags.most_common()]
    lines += ["", "## Lý do bị loại", ""]
    lines += [f"- {reason}: {count}" for reason, count in reasons.most_common()] or ["- (không có)"]
    lines += ["", "## Nguồn của từng trường", ""]
    lines += [f"- {item}: {count}" for item, count in sorted(sources_used.items())]
    return "\n".join(lines) + "\n"


def main(argv: list[str] | None = None) -> int:
    args = parse_args(sys.argv[1:] if argv is None else argv)
    levels = {level.strip().upper() for level in args.levels.split(",") if level.strip()}
    existing = set()
    if args.existing_words:
        existing = {line.strip().lower() for line in args.existing_words.read_text(encoding="utf-8").splitlines()
                    if line.strip()}
    topics = sources.load_topics(args.topics)

    words = load_words(args.cache, levels, existing, args.limit, args.sample_seed)
    print(f"{len(words)} words selected ({', '.join(sorted(levels))})", file=sys.stderr)
    records = build_records(words, args.cache, args.workers)
    if args.export_needs:
        print(f"{export_needs(records, args.export_needs)} words still need filling -> {args.export_needs}",
              file=sys.stderr)
        return 0
    if args.answers:
        print(f"  {apply_answers(records, args.answers, topics, args.min_topic_confidence)} words filled from answers",
              file=sys.stderr)
    if not args.no_llm:
        fill_with_llm(records, topics, args.cache, args.llm_batch, args.min_topic_confidence, args.workers)
    accepted, rejected = write_outputs(records, args.out)
    print(f"bundle.jsonl: {accepted} rows, rejected.jsonl: {rejected} rows -> {args.out}", file=sys.stderr)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
