"""Compares words already in the app with CEFR-J/Octanove (level) and ipa-dict (pronunciation). Read-only: it writes
a report and never changes the app. Run `python -m vocab_pipeline.verify_existing --help`."""

from __future__ import annotations

import argparse
import difflib
import json
from collections import Counter
from pathlib import Path

from . import sources

IPA_CLOSE_RATIO = 0.75
IPA_REWRITES = [("ː", ""), ("ˈ", ""), ("ˌ", ""), (".", ""), ("ɹ", "r"), ("ɫ", "l"), ("ɡ", "g"), ("ɝ", "ər"), ("ɚ", "ər"),
                ("ʧ", "tʃ"), ("ʤ", "dʒ"), ("e", "ɛ"), ("ʌ", "ə")]


def normalize_ipa(value: str) -> str:
    text = value.strip().strip("/[]").replace(" ", "")
    for old, new in IPA_REWRITES:
        text = text.replace(old, new)
    return text


def compare_level(declared: str | None, source_level: str | None) -> str:
    if source_level is None:
        return "NOT_IN_SOURCE"
    if declared is None:
        return "MISMATCH"
    gap = abs(sources.LEVELS.index(declared) - sources.LEVELS.index(source_level))
    return "MATCH" if gap == 0 else "NEAR" if gap == 1 else "MISMATCH"


def compare_ipa(declared: str | None, variants: list[str] | None) -> str:
    if not variants:
        return "NOT_IN_SOURCE"
    if not declared:
        return "MISSING"
    mine = normalize_ipa(declared)
    best = max(difflib.SequenceMatcher(None, mine, normalize_ipa(variant)).ratio() for variant in variants)
    if best == 1.0:
        return "MATCH"
    return "CLOSE" if best >= IPA_CLOSE_RATIO else "MISMATCH"


def verify(words: list[dict], wordlist: dict[str, sources.WordEntry], ipa: dict[str, list[str]]) -> list[dict]:
    results = []
    for item in words:
        key = item["word"].strip().lower()
        entry = wordlist.get(key)
        results.append({
            "id": item.get("id"),
            "word": item["word"],
            "declaredLevel": item.get("cefrLevel"),
            "sourceLevel": entry.level if entry else None,
            "levelSource": entry.source if entry else None,
            "level": compare_level(item.get("cefrLevel"), entry.level if entry else None),
            "declaredIpa": item.get("ipaTranscription"),
            "sourceIpa": ipa.get(key),
            "ipa": compare_ipa(item.get("ipaTranscription"), ipa.get(key)),
        })
    return results


def report(results: list[dict]) -> str:
    total = len(results)
    level = Counter(row["level"] for row in results)
    ipa = Counter(row["ipa"] for row in results)
    verified = sum(1 for row in results if row["level"] == "MATCH" and row["ipa"] in ("MATCH", "CLOSE"))
    lines = [
        "# Báo cáo đối chiếu từ vựng đang có với nguồn mở", "",
        f"- Tổng số từ: **{total}**",
        f"- Khớp cấp độ CEFR **và** IPA (đủ để ghi nhãn đối chiếu): **{verified}**", "",
        "## Cấp độ CEFR so với CEFR-J / Octanove", "",
        *[f"- {name}: {level.get(name, 0)}" for name in ("MATCH", "NEAR", "MISMATCH", "NOT_IN_SOURCE")], "",
        "MATCH = trùng; NEAR = lệch 1 mức; MISMATCH = lệch từ 2 mức; NOT_IN_SOURCE = từ không có trong nguồn.", "",
        "## Phiên âm IPA so với ipa-dict (đã chuẩn hoá ký hiệu)", "",
        *[f"- {name}: {ipa.get(name, 0)}" for name in ("MATCH", "CLOSE", "MISMATCH", "MISSING", "NOT_IN_SOURCE")], "",
        "MATCH = trùng sau chuẩn hoá; CLOSE = giống từ 75%; MISMATCH = khác; MISSING = từ chưa có IPA.", "",
    ]
    return "\n".join(lines)


def load_words(path: Path) -> list[dict]:
    data = json.loads(path.read_text(encoding="utf-8"))
    return data["data"]["content"] if isinstance(data, dict) else data


def main() -> None:
    parser = argparse.ArgumentParser(prog="vocab_pipeline.verify_existing", description=__doc__)
    parser.add_argument("--words", type=Path, required=True,
                        help="JSON list of {id, word, cefrLevel, ipaTranscription} exported from the app")
    parser.add_argument("--out", type=Path, default=Path("out"))
    parser.add_argument("--cache", type=Path, default=Path("cache"))
    args = parser.parse_args()

    wordlist = sources.load_word_list(sources.download(sources.CEFRJ_URL, args.cache / "cefrj-vocabulary-profile-1.5.csv"),
                                      "CEFR_J")
    sources.load_word_list(sources.download(sources.OCTANOVE_URL, args.cache / "octanove-vocabulary-profile-c1c2-1.0.csv"),
                           "OCTANOVE", wordlist)
    ipa = sources.load_ipa(sources.download(sources.IPA_DICT_URL, args.cache / "ipa-dict-en_US.txt"))

    results = verify(load_words(args.words), wordlist, ipa)
    args.out.mkdir(parents=True, exist_ok=True)
    (args.out / "existing_verification.jsonl").write_text(
        "\n".join(json.dumps(row, ensure_ascii=False) for row in results) + "\n", encoding="utf-8")
    (args.out / "existing_report.md").write_text(report(results), encoding="utf-8")
    print(f"{len(results)} words compared -> {args.out}")


if __name__ == "__main__":
    main()
