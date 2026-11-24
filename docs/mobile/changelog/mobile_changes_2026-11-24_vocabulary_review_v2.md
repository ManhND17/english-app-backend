# Thay đổi API cho Mobile — Ôn từ vựng có kiểm tra, FSRS, mức `PROFICIENT` (24/11/2026)

> Base path: `/api/v1`, header `Authorization: Bearer <access-token>`. Mọi response bọc trong `ApiResponse<T>` (`success`, `message`, `data`, `timestamp`). Thiết kế: `docs/adaptive_learning/v2/adaptive_v2_design.md` §2, §8.1.

## Tóm tắt
| Loại | Phạm vi | Ghi chú |
|---|---|---|
| MỚI | `/gamification/vocabulary-reviews/sessions/**`, `/known/{id}`, `/words/{id}/history` | Phiên ôn từ do server ra bài, giữ đáp án và chấm (mục 1) |
| MỚI | Enum `LearningStatus` thêm `PROFICIENT` | Mức "Thành thạo", trên `MASTERED`. App cũ gặp giá trị lạ thì **hiển thị như `MASTERED`** |
| MỚI | `GET /gamification/vocabulary-summary` thêm `proficientCount` | `masteredCount` nay **gồm cả** từ `PROFICIENT` |
| THAY ĐỔI HÀNH VI | `POST /gamification/vocabulary-reviews/submit` (flashcard tự đánh giá) | Lịch ôn tính bằng FSRS thay SM-2. Flashcard **không còn đưa từ lên `MASTERED`** (cần bài gõ đúng, mục 2). Request/response giữ nguyên |
| THAY ĐỔI HÀNH VI | `intervalDays` trong response submit | Số ngày đến lần ôn tiếp theo theo FSRS (≈ độ bền trí nhớ của từ) |
| MỚI | Mã lỗi 9600–9606 | Mục 3 |

Không có field nào bị xóa. Không có thay đổi phá vỡ, trừ enum `PROFICIENT` mới (app phải chịu được giá trị lạ).

## 1. Phiên ôn từ vựng (`STUDENT`)

| Method | Đường dẫn | Mô tả |
|---|---|---|
| POST | `/gamification/vocabulary-reviews/sessions` | Tạo phiên. Body tùy chọn `{ "words": 1–20, "topicId": 3 }` (mặc định 12 từ). Đang có phiên chưa xong và chưa hết hạn (2 giờ) thì trả lại phiên đó |
| GET | `/gamification/vocabulary-reviews/sessions/{sessionId}` | Xem phiên để làm tiếp |
| POST | `/gamification/vocabulary-reviews/sessions/{sessionId}/exercises/{position}/hint` | Xin gợi ý bài hiện tại (chỉ khi `hintAvailable`). Đúng sau khi xin gợi ý tính là Hard, XP còn một nửa |
| POST | `/gamification/vocabulary-reviews/sessions/{sessionId}/exercises/{position}` | Nộp bài hiện tại. Gửi lại bài đã chấm trả kết quả cũ, không cộng XP lần hai |
| POST | `/gamification/vocabulary-reviews/sessions/{sessionId}/complete` | Kết thúc và lấy tổng kết; gọi lại nhiều lần không sao |
| POST | `/gamification/vocabulary-reviews/known/{vocabularyId}` | Nút "Tôi biết từ này rồi" (từ chưa học): trả phiên một bài gõ không gợi ý |
| GET | `/gamification/vocabulary-reviews/words/{vocabularyId}/history` | Sở cứ của từ: mức, độ nhớ hiện tại, 50 bài gần nhất |

Phải làm **theo thứ tự `position`**: nộp bài khác bài hiện tại trả lỗi 9603.

### 1.1 Phiên (`VocabularyReviewSessionResponse`)
```json
{
  "id": 41, "mode": "REVIEW", "status": "IN_PROGRESS",
  "wordCount": 12, "exerciseCount": 27, "correctCount": 0, "xpEarned": 0,
  "startedAt": "2026-11-24T09:00:00", "expiresAt": "2026-11-24T11:00:00", "completedAt": null,
  "currentPosition": 1,
  "exercises": [
    {
      "position": 1, "exerciseType": "MATCH_PAIRS", "exerciseGroup": "RECOGNITION",
      "question": { "words": [{ "vocabularyId": 5, "word": "harvest" }], "meanings": [{ "key": "A", "text": "mùa gặt" }] },
      "hintProvided": false, "hintAvailable": false, "vocabularyIds": [5, 8, 9, 12],
      "result": null
    }
  ]
}
```
- `mode`: `REVIEW` hoặc `KNOWN_CHECK`. `status`: `IN_PROGRESS`, `COMPLETED`, `EXPIRED`.
- `result` có khi bài đã chấm: `{ answer, correct, expectedAnswer, pairs, rating, xpEarned }`. Bài chưa chấm **không bao giờ** kèm đáp án.
- `hintProvided = true`: gợi ý đã nằm sẵn trong `question.hint`.

### 1.2 `question` theo dạng bài
| `exerciseType` | Nhóm | `question` | Cách trả lời |
|---|---|---|---|
| `LISTEN_PICK_WORD` | Nhận diện | `audioUrl`, `options[{key,text}]` | `answer` = key |
| `LISTEN_PICK_MEANING` | Nhận diện | `audioUrl`, `options` (nghĩa tiếng Việt) | key |
| `IMAGE_PICK_WORD` | Nhận diện | `imageUrl`, `options` | key |
| `PICK_IPA` | Nhận diện | `word`, `options` (3 phiên âm) | key |
| `MATCH_PAIRS` | Nhận diện | `words[{vocabularyId, word}]`, `meanings[{key, text}]` (4–6 cặp) | `pairs[{vocabularyId, key}]` |
| `SCRAMBLE` | Nhớ lại | `definitionVi`, `letters[]` | gõ từ |
| `CLOZE_PICK` | Nhớ lại | `sentence` (có `____`), `translationVi`, `options` | key |
| `COLLOCATION_PICK` | Nhớ lại | `phrase` (có `____`), `meaningVi`, `options` | key |
| `DIALOGUE_FILL` | Nhớ lại | `lines[{speaker, text}]` (một dòng có `____`), `options` | key |
| `PICK_CORRECT_USAGE` | Nhớ lại | `word`, `options` (3 câu có `____`) | key của câu hợp với từ |
| `TYPE_FROM_MEANING` | Tự nhớ ra | `definitionVi` | gõ từ |
| `DICTATION` | Tự nhớ ra | `audioUrl` | gõ từ |
| `CLOZE_TYPE` | Tự nhớ ra | `sentence` (có `____`), `translationVi` | gõ đúng dạng từ trong câu |

Gợi ý (`question.hint` hoặc response của API hint): bài gõ `{ "firstLetter": "h", "wordLengths": [7] }`; bài chọn `{ "removedKeys": ["A", "C"] }` (bỏ bớt đáp án sai).

### 1.3 Nộp bài
Request: `{ "answer": "harvest", "responseMs": 3200 }`; bài nối: `{ "pairs": [{ "vocabularyId": 5, "key": "B" }], "responseMs": 9000 }`.
`responseMs` = thời gian trả lời; bài gõ tính **đến ký tự đầu tiên**. Server bỏ qua giá trị < 300 ms hoặc dài hơn thời gian bài được mở.

Response:
```json
{
  "position": 3, "correct": true, "expectedAnswer": "harvest", "pairs": null,
  "rating": "GOOD", "xpEarned": 4, "sessionXp": 11, "nextPosition": 4,
  "wordResults": [
    { "vocabularyId": 5, "word": "harvest", "rating": "HARD", "recallBeforePct": 41,
      "statusBefore": "LEARNING", "statusAfter": "REVIEWING", "stabilityDays": 4.12,
      "nextReviewAt": "2026-11-28T09:03:00", "bonusXp": 0 }
  ],
  "totalXp": 1520, "currentStreak": 6
}
```
- `expectedAnswer`: key (bài chọn) hoặc từ đúng (bài gõ). Bài nối trả `pairs[{vocabularyId, answeredKey, expectedKey, correct}]`.
- `wordResults` chỉ có khi đây là **bài cuối của từ** trong phiên; khi đó lịch ôn và mức của từ đã cập nhật.
- `nextPosition = null`: hết bài, gọi `complete`.
- `rating`: `AGAIN`, `HARD`, `GOOD`, `EASY` (không còn `FAIR`).

### 1.4 Tổng kết (`complete`)
`{ sessionId, status, wordCount, exerciseCount, answeredCount, correctCount, xpEarned, rememberedWords, forgottenWords, unfinishedWords, levelUps, levelDowns, words: [wordResult] }`. Từ chưa làm hết bài (`unfinishedWords`) giữ nguyên lịch, vẫn đến hạn.

### 1.5 Lịch sử từ
`{ vocabularyId, word, status, recallPct, stabilityDays, nextReviewAt, typedCorrectCount, usageCorrectCount, answers: [{ answeredAt, sessionId, exerciseType, exerciseGroup, correct, hinted, rating }] }`.

## 2. Mức của từ
| Mức | Điều kiện |
|---|---|
| `LEARNING` | Độ bền trí nhớ S < 3 ngày |
| `REVIEWING` | 3 ≤ S < 21 ngày, hoặc chưa đủ sở cứ gõ |
| `MASTERED` | S ≥ 21 ngày **và** 2 lần gõ đúng không gợi ý, cách nhau ≥ 7 ngày |
| `PROFICIENT` | S ≥ 90 ngày **và** 2 lần đúng bài cách dùng (`COLLOCATION_PICK`, `DIALOGUE_FILL`, `PICK_CORRECT_USAGE`, `CLOZE_TYPE`) |

Mức có thể **giảm** khi quên (rating `AGAIN`). Từ lên `MASTERED` thưởng 10 XP, lên `PROFICIENT` thưởng 20 XP (`bonusXp`). XP mỗi bài đúng: nhận diện 1, nhớ lại 2, tự nhớ ra 4; dùng gợi ý còn một nửa; sai 0.

## 3. Mã lỗi mới
| HTTP | code | Khi nào |
|---|---|---|
| 404 | 9600 | Không có từ nào đến hạn ôn |
| 404 | 9601 | Phiên không tồn tại hoặc không phải của học viên |
| 409 | 9602 | Phiên đã kết thúc hoặc quá 2 giờ |
| 409 | 9603 | `position` không phải bài hiện tại |
| 400 | 9604 | Bài không cho xin gợi ý |
| 400 | 9605 | Thiếu `answer` (hoặc `pairs` với bài nối) |
| 409 | 9606 | "Tôi biết từ này rồi" với từ đã có trong lịch ôn |

## Hành động cần làm phía mobile
- [ ] Hiển thị được `PROFICIENT` (tối thiểu coi như `MASTERED`); hiển thị `proficientCount` ở màn tổng quan từ vựng.
- [ ] Làm màn ôn từ mới theo mục 1 (13 dạng bài, gợi ý, đo `responseMs`, kết quả theo từ, tổng kết).
- [ ] Nút "Tôi biết từ này rồi" ở màn học từ mới gọi `POST /known/{vocabularyId}`.
- [ ] Màn chi tiết từ: gọi `history` để hiện độ nhớ (%) và các lần ôn.
- [ ] Flashcard cũ (`/submit`) vẫn chạy; nên chuyển người dùng sang phiên ôn mới.
