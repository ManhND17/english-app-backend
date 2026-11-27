# Module 5 – Kế hoạch Phase 3, 4, 5

Cập nhật: 2026-10-09. Phase 1–3 đã xong (xem [Đánh giá hiện trạng](adaptive_learning_status_review.md)).

**Dev A** lo phần event và điểm năng lực. **Dev B** lo Today Plan, API và roadmap.

| Phase | Mục tiêu | Thời gian |
|---|---|---|
| 3 | Sửa nốt các chỗ sai/chậm, thêm 2 API còn thiếu | ✅ Xong (`52975d8`) |
| 4 | Chạy thử toàn bộ trên môi trường thật, xác nhận đạt MVP | 2–3 ngày |
| 5 | Làm các tính năng sau MVP | 3–4 tuần |

---

## Phase 3 — Hoàn thiện ✅

### 3.1. Today Plan quá dài vì bài tập quá hạn (Dev B) ✅

- **Vấn đề:** học viên có 12 bài tập quá hạn → Today Plan liệt kê cả 12 (60–90 phút) dù học viên chỉ muốn học 15 phút.
- **Làm:** mỗi ngày chỉ đưa tối đa **2 bài quá hạn** (bài mới quá hạn trước). Bài sắp hết hạn trong 24 giờ luôn được
  đưa vào.
- **Sửa ở:** `AssignmentCandidateSource`, `AssignmentRepository`.
- **Xong khi:** test "12 bài quá hạn → chỉ 2 bài trong kế hoạch" pass.

### 3.2. Today Plan chậm (Dev B) ✅

- **Vấn đề:** mỗi lần mở app, backend tính lại toàn bộ kế hoạch từ đầu, kể cả khi không có gì thay đổi.
- **Làm:** nếu học viên chưa học gì mới kể từ lần tính trước (và lần tính đó chưa quá 30 phút) → trả luôn kế hoạch
  đã lưu. Chỉ tính lại khi có hoạt động học mới hoặc quá 30 phút.
- **Sửa ở:** `TodayPlanService.getTodayPlan`.
- **Xong khi:** mở Today Plan 2 lần liên tiếp thì lần 2 không tính lại; API trả về không đổi định dạng.
- **Ghi chú:** bài tập mới giao vẫn hiện ngay — backend so thời điểm tạo/sửa bài tập mới nhất của khóa học với thời điểm lập
  kế hoạch, không cần sửa luồng giao bài.

### 3.3. API thời gian học (Dev B) ✅

- **Vấn đề:** backend đã ghi thời gian học mỗi ngày nhưng app chưa lấy được.
- **Làm:** thêm `GET /api/v1/learner/study-time?days=7`, trả số phút học hôm nay và 7 ngày gần nhất (ngày không học
  trả 0, để vẽ biểu đồ).
- **Xong khi:** có test và đã gửi định dạng API cho nhóm mobile.

### 3.4. Mất roadmap cũ khi làm lại placement (Dev B) ✅

- **Vấn đề:** làm lại placement thì roadmap cũ bị ghi đè, học viên không xem lại được.
- **Làm:** lưu mỗi phiên bản roadmap vào bảng mới `roadmap_versions` (migration `V70`). Thêm API xem danh sách roadmap
  cũ và chi tiết từng bản.
- **Xong khi:** làm placement 2 lần → xem được cả 2 roadmap kèm tiến độ của từng bản.

### 3.5. Điểm năng lực tụt độ tin cậy sau lần học đầu (Dev A) ✅

- **Vấn đề:** sau placement, mỗi kỹ năng có độ tin cậy 0,3. Học thêm 1 lần lại làm độ tin cậy **giảm** còn ~0,1 —
  ngược với mong đợi.
- **Làm:** sửa công thức khởi tạo trong `LearnerProfileService` để học thêm chỉ làm độ tin cậy tăng.
- **Xong khi:** test "placement rồi học 1 lần → độ tin cậy ≥ 0,3" pass.

### 3.6. Vài chỗ lệch thiết kế (Dev A) ✅ (trừ mục `budgetMinutes`)

- [x] Không gợi ý lại âm vừa luyện trong 2 giờ (speaking đã tự loại kịch bản đã hoàn thành).
- [x] Gợi ý tối đa 3 âm yếu.
- [ ] Chốt với nhóm mobile: khi app gửi số phút ngoài 5–120 thì báo lỗi (như hiện tại) hay tự chỉnh về khoảng hợp lệ.

---

## Phase 4 — Nghiệm thu

**Chuẩn bị:** deploy bản mới nhất lên môi trường thử; tạo 1 học viên mới, 1 giáo viên, 1 khóa học có 2 bài tập (1 bài đã
quá hạn, 1 bài hết hạn trong 10 giờ).

**Chạy lần lượt và đánh dấu:**

- [ ] Học viên làm placement → có CEFR, có roadmap, tiến độ 0%.
- [ ] Mở Today Plan → có bài học tuần 1, 2 bài tập đứng đầu, tổng phút không vượt số phút đã chọn (trừ bài tập).
- [ ] Luyện vài nguyên âm → điểm phát âm thay đổi, tiến độ module nguyên âm tăng, thời gian học tăng.
- [ ] Quay lại màn hình chính → Today Plan thay đổi theo kết quả vừa học.
- [ ] Học hết từ của chủ đề tuần 1 → module từ vựng tuần 1 đạt 100%.
- [ ] Hoàn thành một phiên nói → có điểm Speaking, streak tăng.
- [ ] Gửi lại request ôn từ cũ → không bị cộng điểm/thời gian lần 2.
- [ ] Làm lại placement → roadmap mới, roadmap cũ vẫn xem được.
- [ ] Giáo viên chấm bài, rồi chấm lại → Today Plan cập nhật cả 2 lần.

**Kiểm tra thêm trong database:** bảng `learning_events` không có dòng `FAILED`, không có dòng `PENDING` tồn quá 1 phút.

**Đạt khi:** tất cả ô trên được đánh dấu, không còn lỗi nghiêm trọng. Sau đó cập nhật tài liệu Kế hoạch thực thi và
báo nhóm mobile các API mới.

---

## Phase 5 — Sau MVP

### 5.1. Tiến bộ theo ngày (Dev B)

- Mỗi tối 23:55 lưu "ảnh chụp" năng lực + thời gian học của học viên trong ngày.
- 2 API: **tóm tắt tiến bộ** (hôm nay học bao lâu, kỹ năng nào tăng trong 7 ngày, mốc sắp đạt) và **lịch sử** (dữ liệu
  vẽ biểu đồ 7/30/90 ngày).

### 5.2. Mốc thành tích (Dev A)

- Ghi nhận khi học viên đạt mốc: streak 7/14/30 ngày, xong module/tuần/roadmap, kỹ năng vượt 60/80 điểm, làm đủ
  10/50/100 hoạt động.
- Mỗi mốc chỉ ghi 1 lần; gửi thông báo cho mốc streak, xong tuần, xong roadmap.
- API xem mốc đã đạt và mốc sắp tới.

### 5.3. Vận hành (Dev A)

- Cho các test database chạy tự động trong CI.
- Tự xoá event cũ hơn 90 ngày để bảng không phình to.
- Theo dõi số event lỗi/tồn đọng và tốc độ Today Plan.

### 5.4. Bài đọc và bài nghe (cả hai)

- Việc lớn: cần **viết thiết kế riêng trước**.
- Hướng: bài đọc/nghe theo chủ đề và CEFR do AI tạo, admin duyệt; học viên làm bài được chấm tự động; kết quả cập nhật
  điểm Reading/Listening và được gợi ý trong Today Plan.

---

## Lịch gợi ý

| Tuần | Dev A | Dev B |
|---|---|---|
| 1 | ✅ 3.5, 3.6 | ✅ 3.1 → 3.4 |
| 2 | Phase 4 (cùng nhau) | Phase 4 (cùng nhau) |
| 3 | 5.2, 5.3 | 5.1 |
| 4+ | 5.4 | 5.4 |

Thời gian là ước lượng, chỉnh lại sau Phase 3.
