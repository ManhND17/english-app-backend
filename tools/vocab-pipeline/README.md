# vocab-pipeline

Tạo tệp `bundle.jsonl` để nhập từ vựng hàng loạt qua `POST /api/v1/admin/vocabulary-imports`. Từ được nhập vào ở trạng thái **chờ duyệt**; học viên chỉ thấy từ sau khi quản trị viên duyệt.

Chỉ dùng thư viện chuẩn Python 3.10+, không cần `pip install`.

## Nguồn dữ liệu

| Trường | Nguồn | Giấy phép |
|---|---|---|
| Từ, trình độ CEFR, từ loại | [CEFR-J Wordlist 1.5](https://github.com/openlanguageprofiles/olp-en-cefrj) (A1–B2), Octanove C1/C2 | CEFR-J: miễn phí cả thương mại, bắt buộc trích dẫn. Octanove: CC BY-SA 4.0 |
| IPA (giọng Mỹ) | [ipa-dict en_US](https://github.com/open-dict-data/ipa-dict) | MIT (dữ liệu gốc CMUdict, BSD-2) |
| Nghĩa tiếng Việt, câu ví dụ | Wiktionary qua [Kaikki.org](https://kaikki.org/dictionary/) | CC BY-SA 4.0 và GFDL |
| Phần còn thiếu, chủ đề | Gemini (backend đang dùng) | Nội dung AI, bắt buộc qua kiểm duyệt |
| Âm thanh phát âm | Backend tạo bằng Azure TTS khi nhập | Không làm trong pipeline |

Mỗi dòng ghi rõ nguồn từng trường trong `attribution`; mã nguồn phải có trong bảng `content_sources` (`CEFR_J`, `OCTANOVE`, `WIKTIONARY`, `IPA_DICT`, `AZURE_TTS`, `AI_ASSISTED`).

## Chạy

1. Xuất danh sách chủ đề (đăng nhập bằng tài khoản admin để lấy token):
   ```bash
   curl -H "Authorization: Bearer $TOKEN" "$API/api/v1/topic?size=500" > topics.json
   ```
2. Chạy thử 30 từ, không gọi Gemini, để xem dữ liệu nguồn:
   ```bash
   python -m vocab_pipeline --topics topics.json --levels A1 --limit 30 --no-llm
   ```
   Không gọi Gemini thì mọi từ đều thiếu chủ đề, nên tất cả rơi vào `out/rejected.jsonl`. Chế độ này chỉ để kiểm tra nguồn.
3. Chạy thật cho A1–A2:
   ```bash
   export GEMINI_API_KEY=...        # PowerShell: $env:GEMINI_API_KEY = "..."
   python -m vocab_pipeline --topics topics.json --levels A1,A2
   ```
4. Đọc `out/report.md`, xem `out/rejected.jsonl`, rồi tải `out/bundle.jsonl` lên trang "Nhập dữ liệu" của web quản trị.

## Chạy không cần Gemini

Khi Gemini hết hạn mức, phần Gemini đảm nhận (chủ đề, dịch ví dụ, nghĩa và ví dụ còn thiếu, IPA) có thể do người hoặc một mô hình khác viết:

1. `python -m vocab_pipeline --topics topics.json --levels A1 --existing-words words.txt --limit 300 --export-needs out/needs.jsonl` ghi mỗi từ còn thiếu gì ra một dòng JSON rồi dừng.
2. Viết `answers.jsonl`, mỗi từ một dòng theo định dạng câu trả lời của Gemini (`word`, `topicId`, `topicConfidence`, và `translations`, `examples`, `definitionVi`, `ipa` khi từ đó cần).
3. Chạy lại với `--answers answers.jsonl --no-llm`. Có thể truyền nhiều tệp; tệp sau chỉ điền phần còn thiếu.

Một câu trả lời có thể thêm `"replaceExamples": true` hoặc `"replaceDefinition": true` để thay ví dụ hoặc nghĩa lấy từ Wiktionary mà người mới học không dùng được (nghĩa hiếm, thành ngữ, tiếng Anh cổ). Nội dung mới được ghi là AI viết (`AI_ASSISTED`, cờ `AI_GENERATED`), không ghi là nguồn mở.

Bộ lọc ví dụ tự động bỏ nghĩa gắn nhãn lóng, thân mật, lỗi thời, nghĩa là tên chữ cái, và chỉ giữ câu hoàn chỉnh tối đa 14 từ, nhưng không phân biệt được nghĩa hiếm; nên đọc ví dụ trước khi tải lên. `--workers 4` tải Wiktionary và gọi Gemini song song.

Tuỳ chọn khác: `--existing-words words.txt` (mỗi dòng một từ đã có trong app, sẽ bị bỏ qua; backend cũng tự bỏ qua từ trùng), `--llm-batch 20`, `--min-topic-confidence 0.6`, `--out`, `--cache`.

Khi Gemini trả lỗi 429 hoặc 503 (vượt hạn mức, quá tải), pipeline chờ đúng thời gian Google yêu cầu rồi thử lại, tối đa 6 lần. Nếu phải chờ hơn 10 phút (thường là hết hạn mức ngày) thì dừng và báo lỗi; các lô đã nhận được vẫn nằm trong cache, chạy lại cùng lệnh sau đó để làm tiếp. Gói miễn phí có hạn mức theo ngày không đảm bảo, nên chạy theo đợt nhỏ bằng `--limit`.

Mặc định `--limit` lấy các từ đầu danh sách (theo thứ tự chữ cái). Thêm `--sample-seed <số>` để bốc ngẫu nhiên từ cả danh sách của mức đó; cùng seed và cùng danh sách thì luôn ra cùng bộ từ, nên chạy lại vẫn tái hiện được.

Dữ liệu tải về và câu trả lời của Gemini được cache trong `cache/`, nên chạy lại không tải lại hay tốn thêm lượt gọi. Xoá `cache/gemini` nếu muốn sinh lại.

## Cờ chất lượng

Từ có cờ phải được duyệt từng từ, không được duyệt hàng loạt.

| Cờ | Khi nào |
|---|---|
| `AI_GENERATED` | Gemini viết nghĩa tiếng Việt hoặc câu ví dụ (Wiktionary không có) |
| `IPA_MISSING` | ipa-dict không có từ này, IPA do Gemini viết |
| `IPA_HETERONYM` | Từ có nhiều cách đọc (ví dụ *record*), cần kiểm tra cách đọc đã chọn khớp từ loại |
| `TOPIC_UNCERTAIN` | Gemini không chắc chủ đề (độ tin cậy dưới ngưỡng) |

Bản dịch câu ví dụ lấy từ Wiktionary do Gemini dịch **không** gắn cờ, chỉ ghi nguồn `exampleTranslations: AI_ASSISTED`; người duyệt kiểm tra qua bước duyệt mẫu của đợt nhập.

## Định dạng một dòng

```json
{"word": "abandon", "partOfSpeech": "verb", "cefrLevel": "B1", "ipaTranscription": "/əˈbændən/",
 "definitionVi": "từ bỏ; bỏ rơi", "topicId": 12,
 "exampleSentences": [{"sentence": "They had to abandon the car.", "translationVi": "Họ phải bỏ lại chiếc xe."}],
 "qualityFlags": [], "attribution": {"word": "CEFR_J", "definitionVi": "WIKTIONARY", "audio": "AZURE_TTS"}}
```

Ràng buộc khớp với `VocabularyImportRow` ở backend: từ chỉ gồm chữ cái, khoảng trắng, `'`, `-`, `.` (tối đa 150 ký tự); IPA tối đa 300; nghĩa tối đa 2000; 1–5 câu ví dụ, mỗi câu tối đa 500; ít nhất một câu chứa từ (mini-game cần).

## Test

```bash
python -m unittest discover -s tests -t .
```
