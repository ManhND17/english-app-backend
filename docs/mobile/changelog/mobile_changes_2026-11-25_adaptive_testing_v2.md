# Thay đổi API cho Mobile — Bài kiểm tra thích ứng v2 (25/11/2026)

> Base path: `/api/v1`, header `Authorization: Bearer <access-token>`. Thiết kế: `docs/adaptive_learning/v2/adaptive_testing_v2_plan.md`.

## Tóm tắt
| Loại | Phạm vi | Ghi chú |
|---|---|---|
| THAY ĐỔI HÀNH VI | Bài đầu vào, bài cuối khóa (chọn câu, chấm) | Câu tiếp theo chọn bằng Bayesian CAT thay cho staircase. Luồng gọi API, số câu (20/25), thứ tự kỹ năng giữ nguyên |
| MỚI (thêm field) | Kết quả bài đầu vào (`PlacementResultResponse`) | `assessmentModel`; trong `skills[...]`: `ability`, `posteriorSd`, `cefrProbabilities`, `answeredCount` |
| MỚI (thêm field) | Kết quả bài cuối khóa (`FinalTestCompleteResponse`) | `assessmentModel`; trong `skills[]`: `ability`, `posteriorSd` |
| THAY ĐỔI Ý NGHĨA | `score` của Từ vựng, Ngữ pháp, Đọc, Nghe (bài mới) | Là **vị trí trên thang CEFR (0–100)**, không còn là % câu đúng. Phát âm vẫn là điểm trung bình Azure |

Không đổi endpoint, enum, mã lỗi. Field cũ giữ nguyên, nên app hiện tại vẫn chạy.

## 1. Field mới trong `skills[...]` (Từ vựng, Ngữ pháp, Đọc, Nghe)
| Field | Kiểu | Ý nghĩa |
|---|---|---|
| `ability` | number | Năng lực trên thang Elo: A1 ≈ 800, A2 ≈ 950, B1 ≈ 1100, B2 ≈ 1250, C1 ≈ 1400, C2 ≈ 1550 |
| `posteriorSd` | number | Độ bất định; năng lực thật nằm trong `ability ± 1,6 × posteriorSd` với xác suất khoảng 90% |
| `cefrProbabilities` | object | Xác suất từng bậc, ví dụ `{ "A2": 0.21, "B1": 0.62, "B2": 0.15, ... }` |
| `answeredCount` | number | Số câu của kỹ năng trong bài |

Phát âm và kết quả cũ (trước khi đổi) không có các field này (null hoặc không có).

`assessmentModel`: `BAYES_1PL_V1` (mới), `STAIRCASE` (cũ), null với kết quả cũ hoặc khi bỏ qua bài đầu vào.

## 2. Ý nghĩa `score` mới
Bài thích ứng cố tình đưa câu vừa sức nên % câu đúng của mọi người đều quanh 50%, không phản ánh trình độ. Với bài mới, `score` của 4 kỹ năng trên là vị trí của năng lực trên thang CEFR: 0 = đầu thấp của A1, 100 = đầu cao của C2 (khoảng 50 ≈ giữa B1 và B2). Biểu đồ radar dùng được trực tiếp.

## Hành động cần làm phía mobile
- [ ] Không bắt buộc. App cũ vẫn chạy.
- [ ] (Tùy chọn) Nếu đang ghi chữ "% đúng" cạnh `score`, đổi thành "điểm" hoặc "mức".
- [ ] (Tùy chọn) Hiển thị độ chắc chắn từ `cefrProbabilities` (ví dụ "B1 · 62%") và ghi chú "ước lượng, không phải chứng chỉ CEFR".
