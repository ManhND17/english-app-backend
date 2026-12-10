import tempfile
import unittest
from pathlib import Path

from vocab_pipeline import sources
from vocab_pipeline.enrich import apply_llm, build_record
from vocab_pipeline.validate import mentions_word, problems


def write(directory: str, name: str, content: str) -> Path:
    path = Path(directory) / name
    path.write_text(content, encoding="utf-8")
    return path


class WordListTest(unittest.TestCase):
    def test_rows_of_one_headword_merge_with_the_lowest_level(self):
        with tempfile.TemporaryDirectory() as directory:
            cefrj = write(directory, "cefrj.csv", "headword,pos,CEFR\n"
                                                  "record,verb,B1\n"
                                                  "record,noun,A2\n"
                                                  "a.m./A.M./am/AM,adverb,A1\n"
                                                  "x-ray3,noun,B1\n")
            words = sources.load_word_list(cefrj, "CEFR_J")

        self.assertEqual(words["record"].level, "A2")
        self.assertEqual(words["record"].pos, ["verb", "noun"])
        self.assertIn("a.m.", words)
        self.assertNotIn("x-ray3", words)

    def test_octanove_never_raises_the_level_of_a_cefrj_word(self):
        with tempfile.TemporaryDirectory() as directory:
            words = sources.load_word_list(write(directory, "c.csv", "headword,pos,CEFR\ntimid,adjective,B2\n"), "CEFR_J")
            sources.load_word_list(write(directory, "o.csv", "headword,pos,CEFR,notes\ntimid,adjective,C1,\n"),
                                   "OCTANOVE", words)

        self.assertEqual((words["timid"].level, words["timid"].source), ("B2", "CEFR_J"))

    def test_ipa_variants_are_split(self):
        with tempfile.TemporaryDirectory() as directory:
            ipa = sources.load_ipa(write(directory, "ipa.txt", "Record\t/ˈɹɛkɝd/, /ɹɪˈkɔɹd/\nabandon\t/əˈbændən/\n"))

        self.assertEqual(ipa["record"], ["/ˈɹɛkɝd/", "/ɹɪˈkɔɹd/"])


class KaikkiTest(unittest.TestCase):
    ENTRIES = [
        {"pos": "intj", "senses": [{"translations": [{"code": "vi", "word": "ờ"}]}]},
        {"pos": "article", "translations": [{"code": "vi", "word": "một"}], "senses": [{"examples": [
            {"text": "There was a man here looking for you.", "type": "example"},
            {"text": "Let not mercy and truth forsake thee: bind a them.", "type": "quotation", "ref": "1769, KJV"},
            {"text": "A short one.", "type": "example"},
        ]}]},
    ]

    def test_only_entries_of_the_word_class_and_plain_examples_are_used(self):
        translations, examples = sources.parse_kaikki(self.ENTRIES, "a", ["determiner"])

        self.assertEqual(translations, ["một"])
        self.assertEqual(examples, ["There was a man here looking for you."])

    def test_all_entries_are_used_when_no_word_class_matches(self):
        translations, _ = sources.parse_kaikki(self.ENTRIES, "a", ["modal verb"])

        self.assertEqual(translations, ["ờ", "một"])


class EnrichTest(unittest.TestCase):
    def entry(self):
        return sources.WordEntry("record", "A2", "CEFR_J", ["noun", "verb"])

    def test_sourced_fields_are_attributed_and_heteronyms_flagged(self):
        record = build_record(self.entry(), ["/ˈɹɛkɝd/", "/ɹɪˈkɔɹd/"], ["hồ sơ", "ghi lại"],
                              ["She broke the world record."])

        self.assertEqual(record.ipa, "/ˈɹɛkɝd/")
        self.assertEqual(record.definition_vi, "hồ sơ; ghi lại")
        self.assertEqual(record.flags, {"IPA_HETERONYM"})
        self.assertEqual(record.attribution["definitionVi"], "WIKTIONARY")
        self.assertEqual(record.needs(), {"translations", "topic"})

    def test_llm_translation_of_a_sourced_sentence_is_not_flagged(self):
        record = build_record(self.entry(), ["/ˈɹɛkɝd/"], ["hồ sơ"], ["She broke the world record."])

        apply_llm(record, {"topicId": 4, "topicConfidence": 0.9, "translations": ["Cô ấy phá kỷ lục thế giới."]},
                  {4}, 0.6)

        self.assertEqual(record.flags, set())
        self.assertEqual(record.examples[0]["translationVi"], "Cô ấy phá kỷ lục thế giới.")
        self.assertEqual(record.attribution["exampleTranslations"], "AI_ASSISTED")
        self.assertEqual(record.topic_id, 4)

    def test_meaning_written_by_the_llm_is_flagged(self):
        record = build_record(self.entry(), ["/ˈɹɛkɝd/"], [], ["She broke the world record."])

        apply_llm(record, {"topicId": 4, "topicConfidence": 0.4, "definitionVi": "kỷ lục"}, {4}, 0.6)

        self.assertEqual(record.flags, {"AI_GENERATED", "TOPIC_UNCERTAIN"})
        self.assertEqual(record.attribution["definitionVi"], "AI_ASSISTED")

    def test_invented_topic_id_is_ignored(self):
        record = build_record(self.entry(), ["/ˈɹɛkɝd/"], ["hồ sơ"], ["She broke the world record."])

        apply_llm(record, {"topicId": 999, "topicConfidence": 1.0}, {4}, 0.6)

        self.assertIsNone(record.topic_id)


class ValidateTest(unittest.TestCase):
    def row(self, **changes):
        row = {"word": "record", "cefrLevel": "A2", "ipaTranscription": "/ˈɹɛkɝd/", "definitionVi": "kỷ lục",
               "topicId": 4, "exampleSentences": [{"sentence": "She recorded a song.", "translationVi": "x"}],
               "qualityFlags": [], "attribution": {"word": "CEFR_J"}}
        row.update(changes)
        return row

    def test_complete_row_passes(self):
        self.assertEqual(problems(self.row()), [])

    def test_missing_pieces_are_reported(self):
        found = problems(self.row(definitionVi="", topicId=None, exampleSentences=[]))

        self.assertIn("Thiếu nghĩa tiếng Việt", found)
        self.assertIn("Chưa chọn được chủ đề", found)
        self.assertIn("Thiếu câu ví dụ", found)

    def test_unknown_source_and_flag_are_reported(self):
        found = problems(self.row(attribution={"definitionVi": "SKYPEDIA"}, qualityFlags=["WHATEVER"]))

        self.assertEqual(len(found), 2)

    def test_example_must_mention_the_word_or_an_inflection(self):
        self.assertTrue(mentions_word("They abandoned the car.", "abandon"))
        self.assertTrue(mentions_word("She studied hard.", "study"))
        self.assertFalse(mentions_word("We packed our bags.", "luggage"))
        self.assertIn("Không câu ví dụ nào chứa từ (mini-game cần câu chứa từ)",
                      problems(self.row(exampleSentences=[{"sentence": "Nothing here."}])))


if __name__ == "__main__":
    unittest.main()


class VerifyExistingTest(unittest.TestCase):
    def test_level_comparison(self):
        from vocab_pipeline.verify_existing import compare_level
        self.assertEqual(compare_level("A2", "A2"), "MATCH")
        self.assertEqual(compare_level("B1", "A2"), "NEAR")
        self.assertEqual(compare_level("C1", "A2"), "MISMATCH")
        self.assertEqual(compare_level("A1", None), "NOT_IN_SOURCE")

    def test_ipa_comparison_ignores_stress_and_symbol_style(self):
        from vocab_pipeline.verify_existing import compare_ipa
        self.assertEqual(compare_ipa("/əˈdres/", ["/əˈdɹɛs/"]), "MATCH")
        self.assertEqual(compare_ipa("/ˈɔːθər/", ["/ˈɔθɝ/"]), "MATCH")
        self.assertEqual(compare_ipa("/ˈɒf.ɪs/", ["/ˈɔfɪs/"]), "CLOSE")
        self.assertEqual(compare_ipa("/ˈstuːdioʊ/", ["/ˈstudioʊ/"]), "MATCH")
        self.assertEqual(compare_ipa("/kæt/", ["/dɔg/"]), "MISMATCH")
        self.assertEqual(compare_ipa(None, ["/kæt/"]), "MISSING")
        self.assertEqual(compare_ipa("/kæt/", None), "NOT_IN_SOURCE")


class GeminiThrottleTest(unittest.TestCase):
    @staticmethod
    def http_error(code, body="", retry_after=None):
        import io
        import urllib.error
        from email.message import Message
        headers = Message()
        if retry_after is not None:
            headers["Retry-After"] = str(retry_after)
        return urllib.error.HTTPError("http://x", code, "err", headers, io.BytesIO(body.encode("utf-8")))

    @staticmethod
    def ok_response():
        import io
        import json as json_module
        payload = {"candidates": [{"content": {"parts": [{"text": json_module.dumps([{"word": "a"}])}]}}]}
        return io.BytesIO(json_module.dumps(payload).encode("utf-8"))

    def client(self, directory):
        from vocab_pipeline.llm import GeminiClient
        client = GeminiClient(Path(directory), api_key="k")
        client.sleep = lambda seconds: self.sleeps.append(seconds)
        return client

    def setUp(self):
        self.sleeps = []

    def test_waits_for_the_delay_google_asks_for_then_succeeds(self):
        from unittest import mock
        responses = [self.http_error(429, '{"error":{"details":[{"retryDelay":"34s"}]}}'), self.ok_response()]
        with tempfile.TemporaryDirectory() as directory, mock.patch("urllib.request.urlopen", side_effect=responses):
            answers = self.client(directory)._call("prompt")
        self.assertEqual(answers, [{"word": "a"}])
        self.assertEqual(self.sleeps, [35.0])

    def test_retry_after_header_wins_and_backoff_doubles_without_a_hint(self):
        from unittest import mock
        responses = [self.http_error(429, retry_after=7), self.http_error(503), self.http_error(429), self.ok_response()]
        with tempfile.TemporaryDirectory() as directory, mock.patch("urllib.request.urlopen", side_effect=responses):
            self.client(directory)._call("prompt")
        self.assertEqual(self.sleeps, [8.0, 60.0, 120.0])

    def test_gives_up_with_a_rerun_hint_when_the_wait_is_too_long(self):
        from unittest import mock
        responses = [self.http_error(429, '{"retryDelay":"3600s"}')]
        with tempfile.TemporaryDirectory() as directory, mock.patch("urllib.request.urlopen", side_effect=responses):
            with self.assertRaisesRegex(RuntimeError, "rerun"):
                self.client(directory)._call("prompt")
        self.assertEqual(self.sleeps, [])

    def test_other_http_errors_still_stop_after_three_attempts(self):
        from unittest import mock
        responses = [self.http_error(400), self.http_error(400), self.http_error(400)]
        with tempfile.TemporaryDirectory() as directory, mock.patch("urllib.request.urlopen", side_effect=responses):
            with self.assertRaisesRegex(RuntimeError, "after 3 attempts"):
                self.client(directory)._call("prompt")
        self.assertEqual(self.sleeps, [2, 4])


class KaikkiSuitabilityTest(unittest.TestCase):
    def entry(self, senses, translations=None):
        return [{"pos": "noun", "translations": translations or [], "senses": senses}]

    def example(self, text):
        return {"text": text, "type": "example"}

    def test_examples_of_slang_senses_and_fragments_are_dropped(self):
        senses = [
            {"tags": ["slang"], "examples": [self.example("Don't be a grass with your friends.")]},
            {"examples": [self.example("foreign markets; foreign soil")]},
            {"examples": [self.example("She keeps a green grass mat by the door in autumn and winter, and it is very old.")]},
            {"examples": [self.example("The grass is green.")]},
        ]
        _, examples = sources.parse_kaikki(self.entry(senses), "grass", ["noun"])
        self.assertEqual(examples, ["The grass is green."])

    def test_letter_name_translations_are_dropped_and_translations_capped_at_three(self):
        translations = [{"code": "vi", "word": "bê", "sense": "name of the letter B, b"},
                        {"code": "vi", "word": "ong", "sense": "insect"}] + \
                       [{"code": "vi", "word": f"w{i}", "sense": "insect"} for i in range(5)]
        words, _ = sources.parse_kaikki(self.entry([], translations), "bee", ["noun"])
        self.assertEqual(words, ["ong", "w0", "w1"])


class ParallelBuildTest(unittest.TestCase):
    def test_records_keep_the_order_of_the_words(self):
        from unittest import mock
        from vocab_pipeline.__main__ import build_records
        words = [sources.WordEntry(f"w{i}", "A1", "CEFR_J", ["noun"]) for i in range(12)]
        with tempfile.TemporaryDirectory() as directory, \
                mock.patch.object(sources, "download", return_value=write(directory, "ipa.txt", "w1\t/x/\n")), \
                mock.patch.object(sources, "fetch_kaikki", return_value=[]):
            records = build_records(words, Path(directory), workers=4)
        self.assertEqual([record.word for record in records], [word.headword for word in words])


class AnswersFileTest(unittest.TestCase):
    def record(self):
        from vocab_pipeline.enrich import build_record
        entry = sources.WordEntry("cat", "A1", "CEFR_J", ["noun"])
        return build_record(entry, ["/ˈkæt/"], ["mèo"], ["The cat sleeps on the sofa."])

    def test_answers_fill_gaps_and_keep_ai_attribution(self):
        from vocab_pipeline.__main__ import apply_answers, export_needs
        record = self.record()
        with tempfile.TemporaryDirectory() as directory:
            answers = write(directory, "answers.jsonl",
                            '{"word": "Cat", "topicId": 2, "topicConfidence": 0.9, "translations": ["Con mèo ngủ trên ghế."]}\n')
            applied = apply_answers([record], [answers], [{"id": 2, "nameEn": "Pets"}], 0.6)
            self.assertEqual(applied, 1)
            self.assertEqual(record.topic_id, 2)
            self.assertEqual(record.examples[0]["translationVi"], "Con mèo ngủ trên ghế.")
            self.assertEqual(record.attribution["exampleTranslations"], "AI_ASSISTED")
            self.assertEqual(record.needs(), set())
            self.assertEqual(export_needs([record], Path(directory) / "needs.jsonl"), 0)

    def test_export_lists_only_words_that_still_need_something(self):
        from vocab_pipeline.__main__ import export_needs
        with tempfile.TemporaryDirectory() as directory:
            target = Path(directory) / "needs.jsonl"
            self.assertEqual(export_needs([self.record()], target), 1)
            self.assertIn('"topic"', target.read_text(encoding="utf-8"))

    def test_replace_flags_swap_sourced_examples_for_ai_written_ones(self):
        from vocab_pipeline.__main__ import apply_answers
        record = self.record()
        with tempfile.TemporaryDirectory() as directory:
            fix = write(directory, "fix.jsonl", '{"word": "cat", "replaceExamples": true, "examples": '
                                                '[{"sentence": "The cat is small.", "translationVi": "Con mèo nhỏ."}]}')
            main = write(directory, "main.jsonl", '{"word": "cat", "topicId": 2, "topicConfidence": 0.9, '
                                                  '"translations": ["sẽ bị bỏ qua"]}')
            apply_answers([record], [fix, main], [{"id": 2, "nameEn": "Pets"}], 0.6)
        self.assertEqual(record.examples, [{"sentence": "The cat is small.", "translationVi": "Con mèo nhỏ."}])
        self.assertEqual(record.attribution["exampleSentences"], "AI_ASSISTED")
        self.assertNotIn("exampleTranslations", record.attribution)
        self.assertIn("AI_GENERATED", record.flags)
        self.assertEqual(record.topic_id, 2)


class SampleTest(unittest.TestCase):
    def test_seeded_sample_is_repeatable_and_spread_over_the_alphabet(self):
        from vocab_pipeline.__main__ import load_words
        nl = chr(10)
        with tempfile.TemporaryDirectory() as directory:
            rows = "".join(f"{chr(97 + i % 26)}{chr(97 + i // 26)}word,noun,B1" + nl for i in range(260))
            write(directory, "cefrj-vocabulary-profile-1.5.csv", "headword,pos,CEFR" + nl + rows)
            write(directory, "octanove-vocabulary-profile-c1c2-1.0.csv", "headword,pos,CEFR" + nl)
            first = load_words(Path(directory), {"B1"}, set(), 26, seed=5)
            again = load_words(Path(directory), {"B1"}, set(), 26, seed=5)
            plain = load_words(Path(directory), {"B1"}, set(), 26)
        self.assertEqual([e.headword for e in first], [e.headword for e in again])
        self.assertEqual(len(first), 26)
        self.assertGreater(len({e.headword[0] for e in first}), len({e.headword[0] for e in plain}))
