# Thay đổi API cho Mobile — Gợi ý học hôm nay v2 (24/11/2026)

> Base path: `/api/v1`, header `Authorization: Bearer <access-token>`. Thiết kế: `docs/adaptive_learning/v2/adaptive_v2_design.md` §4.

## Tóm tắt
| Loại | Phạm vi | Ghi chú |
|---|---|---|
| THAY ĐỔI HÀNH VI | `GET /recommendations/today` | Thứ tự và lựa chọn mục tính bằng công thức mới: lợi ích học tập kỳ vọng trên mỗi phút. Cấu trúc response giữ nguyên |
| MỚI (thêm field) | `activities[].reasonParams` | Thêm số liệu để hiển thị lý do (mục 1). Field cũ giữ nguyên |
| MỚI (enum) | `activities[].reasonCode` thêm `SKILL_REFRESH` | Bài luyện kỹ năng cho kỹ năng không yếu, không phải mục tiêu ("Giữ phong độ kỹ năng"). App gặp giá trị lạ phải hiển thị lý do chung, không lỗi |
| THAY ĐỔI HÀNH VI | Trộn kỹ năng | Mọi kỹ năng Đọc/Nghe/Ngữ pháp và Luyện nói (theo lộ trình) đều có thể được gợi ý, không chỉ kỹ năng yếu hoặc mục tiêu; kế hoạch tự trải ra nhiều kỹ năng hơn |
| THAY ĐỔI GIÁ TRỊ | `rulesVersion` | `2026-11-24.1`: kế hoạch hôm nay được tạo lại một lần khi deploy |

Không đổi endpoint, mã lỗi. Thay đổi cần chú ý duy nhất: giá trị enum mới `SKILL_REFRESH` của `reasonCode`.

## 1. Field mới trong `reasonParams`
| `type` của mục | Field mới | Ý nghĩa |
|---|---|---|
| `VOCABULARY_REVIEW` | `recallPct` | Độ nhớ trung bình hiện tại của các từ đến hạn (%) |
| | `need` | Khoảng trống kiến thức (%) = 100 − `recallPct` |
| `SKILL_EXERCISE` | `masteryPct` | Mức nắm vững nội dung của bài (điểm ngữ pháp hoặc kỹ năng), % |
| | `predictedCorrectPct` | Xác suất làm đúng dự đoán (%) — gần 85% là vừa sức |
| | `need` | Khoảng trống kiến thức (%) |
| | `grammarCode` | Mã điểm ngữ pháp của bài (nếu có) |

Gợi ý câu hiển thị: "Độ nhớ các từ còn {recallPct}%", "Bạn nắm {masteryPct}% điểm ngữ pháp này, dự đoán làm đúng {predictedCorrectPct}%".

## Hành động cần làm phía mobile
- [ ] (Tùy chọn) Hiển thị các số trên trong dòng lý do của mục kế hoạch.
- [ ] Thêm nhãn cho `reasonCode = SKILL_REFRESH` ("Giữ phong độ kỹ năng"); kiểm tra app không lỗi khi gặp `reasonCode` chưa biết.
- [ ] Luyện nói có thể xuất hiện với `reasonCode = ROADMAP_NEXT` (bài nói của lộ trình tuần này).
