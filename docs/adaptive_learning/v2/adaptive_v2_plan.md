# Kế hoạch thực hiện: Cá nhân hóa v2

| | |
|---|---|
| Ngày | 24/11/2026 |
| Thực trạng và lựa chọn giải pháp | [adaptive_v2_options.md](adaptive_v2_options.md) |
| Thiết kế | [adaptive_v2_design.md](adaptive_v2_design.md) (viết tắt TK) |
| Ước lượng | Có dùng AI hỗ trợ code, đã gồm đọc lại và kiểm thử |

---

## 1. Nguyên tắc triển khai

| Nguyên tắc | Cách làm |
|---|---|
| Không phá app đang chạy | Mọi API có sẵn chỉ thêm trường; API flashcard cũ giữ đến khi app mới phát hành |
| Bật dần bằng cờ cấu hình | `adaptive.learner.model` (`v1`/`v2`), `adaptive.recommendation.algorithm-version` và `ab-split`, `adaptive.review.legacy-strict`, `adaptive.recommendation.shadow`; mặc định giữ hành vi cũ |
| Chạy song song trước khi thay | Mô hình mới tính và ghi ở chế độ "bóng" (shadow), so sánh với cách cũ rồi mới chuyển |
| Mỗi PR gộp độc lập | Mỗi PR compile, qua test, checkstyle, không đổi hành vi khi cờ còn tắt |
| Mỗi thay đổi API có changelog mobile | `docs/mobile/changelog/mobile_changes_YYYY-MM-DD.md` cùng PR |

Số migration lấy số kế tiếp tại thời điểm gộp (V127 đang được dự kiến cho index khóa ngoại và gia sư AI).

---

## 2. Chia việc

| Người | Vai trò | Phụ trách |
|---|---|---|
| Người 1 | Backend – mô hình | FSRS, Elo, Kalman, chuyển dữ liệu SM-2, ôn từ có kiểm tra, job kiểm chứng mô hình, bộ mô phỏng, nghiên cứu cắt bỏ |
| Người 2 | Backend – gợi ý và lộ trình | Công thức gợi ý v2, nhật ký gợi ý, A/B, lời giải thích Gemini, lộ trình thích ứng, mục tiêu bằng lời, báo cáo tuần, bandit, hồi quy logistic |
| Người 3 | Flutter + Web | Màn ôn từ, độ nhớ và mức của từ, lời giải thích kế hoạch, lộ trình điều chỉnh, báo cáo tuần, mục tiêu bằng lời; trang chỉ số quản trị (tùy chọn) |
| Cả nhóm | Không phải code | Khảo sát AHP với 3–5 giáo viên, tra lại tài liệu tham khảo, viết phần báo cáo kết quả mô phỏng |

---

## 3. Danh sách PR

### Backend

| PR | Nội dung | Phụ thuộc | Người | Ngày công |
|---|---|---|---|---|
| **B1. Nền** | Migration các bảng mới và cột mới (TK §7); entity, repository; khóa cấu hình và cờ (TK §9); `FsrsScheduler`, `EloRating`, `KalmanSkillFilter` là lớp tính toán thuần có unit test đối chiếu số mẫu | — | 1 | 2 |
| **B2. Chuyển dữ liệu và chạy bóng** | Job chuyển SM-2 → FSRS; khởi tạo Elo theo CEFR; tính mastery v2 song song ghi vào `knowledge_states`, `learner_skill_state.estimate_variance` nhưng **vẫn hiển thị v1** | B1 | 1 | 1,5 |
| **B3. Ôn từ có kiểm tra** | 14 dạng bài, chọn bài theo độ nhớ, xếp xen kẽ, chấm, gộp mức của từ, các mức thuộc (`PROFICIENT`), XP; API phiên ôn và lịch sử từ (TK §2, §8.1); changelog mobile | B1 | 1 | 3 |
| **B4. Chuyển mô hình năng lực sang v2** | Cờ `adaptive.learner.model = v2`; job kiểm chứng (chia dữ liệu, log-loss/RMSE/AUC, tìm lưới α, β, q) + API `model-evaluation` (TK §3.5) | B2 | 1 | 1 |
| **B5. Gợi ý v2 và nhật ký** | Công thức lợi ích kỳ vọng trên mỗi phút, co về trung bình (TK §4.2); `recommendation_events` có `propensity`, phần thưởng; chế độ bóng ghi điểm v2 cạnh v1; chia A/B; API chỉ số quản trị và hiệu chỉnh mức nhớ | B4 | 2 | 2,5 |
| **B6. Lời giải thích bằng Gemini** | Sinh nền lời giải thích mục kế hoạch, lưu theo revision, sự kiện WebSocket `today-plan.explained`, câu mẫu dự phòng; changelog mobile | B5 | 2 | 0,75 |
| **B7. Lộ trình thích ứng** | Điều chỉnh tuần kế tiếp, module "có thể bỏ qua" + kiểm tra nhanh, `adjustments[]`; mục tiêu bằng lời (Gemini structured output); báo cáo tuần; changelog mobile | B4 | 2 | 3,5 |
| **B8. Bộ mô phỏng và đánh giá** | Học viên ảo, chạy `v1`/`v2`, nghiên cứu cắt bỏ, đánh giá lại bằng dữ liệu cũ (IPS), xuất đồ thị cho báo cáo | B5 | 1 | 2 |
| **B9. Bandit và hiệu chỉnh** | Thompson sampling tuyến tính, `bandit_models`, job cập nhật mỗi giờ, nhóm A/B `bandit`; hồi quy logistic hiệu chỉnh trọng số định kỳ; thêm `bandit` vào bộ mô phỏng | B5, B8 | 2 | 4 |

### Flutter và Web

| PR | Nội dung | Phụ thuộc | Ngày công |
|---|---|---|---|
| **F1. Màn ôn từ có kiểm tra** | Các dạng bài, gợi ý, đo thời gian trả lời, kết quả theo từ, tổng kết phiên; hiển thị `PROFICIENT` | B3 (dùng mock từ contract khi B3 chưa xong) | 3,75 |
| **F2. Độ nhớ và mức nắm vững** | Độ nhớ hiện tại của từ, số từ theo mức, mức nắm vững theo điểm ngữ pháp trong hồ sơ | B4 | 0,5 |
| **F3. Lời giải thích kế hoạch** | Hiện `explanation`, nghe sự kiện `today-plan.explained` | B6 | 0,5 |
| **F4. Lộ trình, mục tiêu, báo cáo tuần** | `adjustments[]`, kiểm tra nhanh để bỏ qua module, ô mục tiêu bằng lời + màn xác nhận, màn báo cáo tuần | B7 | 2 |
| **W1. Trang chỉ số cá nhân hóa (tùy chọn)** | Trang quản trị đọc `recommendation-metrics`, `review-calibration`, `model-evaluation` | B4, B5 | 1 |

---

## 4. Lịch (3 người)

| Ngày | Người 1 | Người 2 | Người 3 |
|---|---|---|---|
| 1–2 | B1 | Đọc TK; soạn phiếu AHP; chuẩn bị B5 (đặc trưng, câu mẫu lý do) | Chốt contract API ôn từ với Người 1; dựng mock |
| 3 | B2 | Gửi phiếu AHP cho giáo viên; bắt đầu B5 | F1 trên mock |
| 4–6 | B3 | B5 | F1 trên mock |
| **Mốc 1 (cuối ngày 6)** | **Ôn từ có kiểm tra chạy trên app (F1 + B3); mô hình v2 chạy bóng** | | |
| 7 | B4 | B5 xong: bật chế độ bóng cho gợi ý; nhập trọng số AHP | F1 nối API thật |
| 8 | B8 | B6 | F2, F3 |
| 9–11 | B8 xong; hỗ trợ kiểm thử | B7 | F4 |
| **Mốc 2 (cuối ngày 11)** | **Gợi ý v2 có lời giải thích; lộ trình thích ứng; có đồ thị mô phỏng v1/v2 và nghiên cứu cắt bỏ** | | |
| 12–13 | Kiểm thử tích hợp, chuyển dữ liệu trên staging | B9 | W1 (tùy chọn); sửa lỗi |
| 14 | Cả nhóm: deploy, bật A/B `v1:50,v2:50`, kiểm tra chỉ số | | |
| **Mốc 3 (cuối ngày 14)** | **Bandit chạy trên mô phỏng; A/B v1/v2 bắt đầu thu dữ liệu thật** | | |

Tổng khoảng **32 ngày công** (B: 20,25; F/W: 7,75 kể cả W1; chung: 2 ngày kiểm thử tích hợp và tài liệu, chia vào ngày 12–14).

---

## 5. Bật tính năng trên môi trường thật

| Bước | Cấu hình | Điều kiện sang bước sau |
|---|---|---|
| 1. Chạy bóng | `learner.model = v1`, `recommendation.shadow = true` | Không lỗi trong 3 ngày; số liệu bóng hợp lý |
| 2. Mô hình v2 | `learner.model = v2` | `model-evaluation`: Elo tốt hơn hai mốc, Kalman tốt hơn trung bình trượt cũ |
| 3. A/B gợi ý | `ab-split = v1:50,v2:50` | Thu đủ dữ liệu (ít nhất 2 tuần hoặc vài trăm lượt gợi ý mỗi nhóm) |
| 4. Gợi ý v2 mặc định | `ab-split = v1:10,v2:90` (giữ 10% đối chứng) | Chỉ số v2 không kém v1 |
| 5. Bandit | `ab-split = v1:10,v2:45,bandit:45` | Sau khi B9 qua mô phỏng; theo dõi tỉ lệ hoàn thành hằng ngày |
| 6. Khóa API flashcard cũ | `review.legacy-strict = true` | Đa số người dùng đã lên bản app có F1 |

Quay lại bất kỳ lúc nào bằng cách đổi cờ, không cần deploy.

---

## 6. Kiểm thử

| Loại | Nội dung | PR |
|---|---|---|
| Unit | FSRS (đối chiếu số mẫu), Elo (cập nhật, K giảm dần), Kalman; suy ra mức nhớ và gộp mức của từ; điều kiện các mức thuộc; chọn và xếp xen kẽ bài; công thức gợi ý; tính `propensity`, phần thưởng | B1, B3, B5 |
| Tích hợp (Postgres) | Migration; chuyển SM-2 → FSRS không mất lịch ôn; server giữ đáp án; xóa tài khoản xóa đủ bảng mới | B2, B3 |
| Kiểm chứng mô hình | `model-evaluation` trên dữ liệu staging | B4 |
| Mô phỏng | v1/v2/bandit, nghiên cứu cắt bỏ | B8, B9 |
| Thủ công trên app | Phiên ôn đủ các dạng bài, mất mạng giữa phiên, app cũ vẫn ôn được bằng flashcard | F1 |

---

## 7. Thứ tự cắt khi trễ

1. Trang chỉ số quản trị trên web (W1); xem chỉ số qua API.
2. Bandit (B9): giữ v2 + A/B; bộ mô phỏng vẫn chứng minh v2 tốt hơn v1.
3. Báo cáo tuần và mục tiêu bằng lời (một phần B7, F4).
4. Lọc Kalman: phát âm, nói giữ cách cũ, ghi rõ trong báo cáo là giới hạn.
5. Bớt dạng bài ôn từ còn 8 dạng cốt lõi (nghe chọn từ, nối từ, nhìn ảnh, xếp chữ, điền câu, collocation, gõ từ, chép chính tả).

Không cắt: ôn từ có kiểm tra, FSRS, Elo, gợi ý v2 có nhật ký — đây là phần trả lời câu hỏi "có sở cứ, có căn cứ" của hội đồng.

---

## 8. Việc không phải code

| Việc | Thời điểm | Kết quả |
|---|---|---|
| Khảo sát AHP với 3–5 giáo viên | Gửi ngày 3, thu trước ngày 7 | Ma trận so sánh, trọng số, CR < 0,1 → cấu hình và phụ lục báo cáo |
| Tra lại tài liệu tham khảo (tên bài, năm, nơi đăng) | Trước Mốc 2 | Danh mục tài liệu tham khảo cho báo cáo |
| Báo cáo mô phỏng và nghiên cứu cắt bỏ | Sau Mốc 2 | Đồ thị, bảng số liệu cho chương đánh giá |
| Báo cáo A/B | Sau ít nhất 2 tuần chạy thật | Bảng so sánh v1/v2 (và bandit nếu kịp) |

---

## 9. Rủi ro

| Rủi ro | Xử lý |
|---|---|
| Chuyển SM-2 → FSRS sai làm lệch lịch ôn | Chạy trên staging trước; giữ cột SM-2 một phiên bản để quay lại |
| Mô hình v2 dự đoán kém hơn cách cũ | Bước 2 mục 5 chỉ bật khi `model-evaluation` đạt; không đạt thì chỉnh tham số hoặc giữ v1 cho kỹ năng đó |
| Ít người dùng, A/B không đủ ý nghĩa thống kê | Bộ mô phỏng và đánh giá lại bằng dữ liệu cũ làm căn cứ chính; A/B là bổ sung |
| Giáo viên trả lời AHP không nhất quán | Hỏi lại phần so sánh lệch nhất; loại phiếu có CR ≥ 0,1 |
| Người 3 làm cả Flutter và Web | W1 là tùy chọn, cắt đầu tiên |
| Đụng code với gia sư AI nếu làm song song | Dùng chung `TutorLlmClient`; ai gộp trước thì người sau rebase; migration lấy số tại lúc gộp |
| App cũ không hiểu `PROFICIENT` | Changelog ghi rõ coi như `MASTERED`; kiểm tra trên bản app hiện tại trước khi gộp B3 |
