# Cá nhân hóa học tập: thực trạng và lựa chọn giải pháp

| | |
|---|---|
| Ngày | 23/11/2026 |
| Thiết kế chi tiết | [adaptive_v2_design.md](adaptive_v2_design.md) |
| Kế hoạch thực hiện | [adaptive_v2_plan.md](adaptive_v2_plan.md) |

---

## 1. Thực trạng

| Phần | Hiện nay | Vấn đề |
|---|---|---|
| Ôn từ vựng | Flashcard: học viên tự bấm AGAIN…EASY; lịch ôn SM-2 | Không kiểm tra, không có sở cứ "đã thuộc"; bấm EASY để lấy XP |
| Ước lượng năng lực | Một điểm mastery cho mỗi kỹ năng (6 kỹ năng) | Không biết yếu điểm ngữ pháp nào; chưa có dữ liệu thì mặc định "yếu vừa" |
| Gợi ý học hôm nay | Tổng 5 đặc trưng với trọng số đặt tay (0,35 / 0,25 / 0,20 / 0,10 / 0,10) | Trọng số không kiểm chứng; không xét độ vừa sức; không học từ kết quả |
| Lộ trình | Sinh một lần từ CEFR + khảo sát chọn sẵn | Không bổ sung điểm yếu, không bỏ qua phần đã vững; mục tiêu ghi bằng lời không được dùng |
| AI tạo sinh | Không dùng cho các phần trên | Lời gợi ý khô, thiếu lý do thuyết phục |

---

## 2. Các giải pháp

✅ = chọn · ⏳ = làm sau khi đủ dữ liệu · ❌ = không chọn

### 2.1 Ôn từ vựng

| Phương án | Ưu | Nhược | |
|---|---|---|---|
| Giữ flashcard tự đánh giá | Không phải sửa | Không có sở cứ | ❌ |
| Flashcard + thỉnh thoảng kiểm tra ngẫu nhiên | Sửa ít | Vẫn phần lớn dựa vào tự khai | ❌ |
| **Ôn có kiểm tra: mỗi từ 1–3 bài khác dạng theo độ nhớ hiện tại (nghe chọn từ, nối từ, điền câu, collocation, gõ từ, chép chính tả…), server chấm, tự suy ra mức nhớ; "đã thuộc" xét theo độ bền trí nhớ + sở cứ** | Có sở cứ khách quan, chống "cày" XP; dựa trên hiệu ứng kiểm tra (Roediger & Karpicke, 2006) | Phải làm màn hình mới trên app | ✅ |

### 2.2 Lịch ôn từ

| Phương án | Ưu | Nhược | |
|---|---|---|---|
| SM-2 (hiện tại) | Đơn giản | Cũ, không cho biết xác suất còn nhớ | ❌ |
| Hộp Leitner | Dễ hiểu | Thô, không cá nhân hóa | ❌ |
| **FSRS** | Thuật toán hiện đại (Anki dùng), cho xác suất còn nhớ từng từ, có tham số mặc định tốt | Phải chuyển dữ liệu SM-2 | ✅ |
| Half-life regression (Duolingo) | Chính xác | Cần huấn luyện trên dữ liệu lớn | ❌ |

### 2.3 Ước lượng năng lực theo từng điểm kiến thức

| Phương án | Ưu | Nhược | |
|---|---|---|---|
| Mastery theo kỹ năng (hiện tại) | Đã có | Quá thô | ❌ |
| BKT (Bayesian Knowledge Tracing) | Dễ giải thích | Phải ước lượng 4 tham số cho mỗi điểm kiến thức | ❌ |
| **Elo cho học viên và câu hỏi** | Ít dữ liệu vẫn chạy, cho xác suất làm đúng từng câu, tự hiệu chỉnh độ khó câu hỏi | Dao động lúc đầu (giảm bằng hệ số K lớn rồi nhỏ dần) | ✅ |
| Trung bình trượt với hệ số tự đặt (hiện tại, cho phát âm/nói) | Đơn giản | α 0,2 và độ tin cậy 0,3/0,6/1,0 không có căn cứ | ❌ |
| **Lọc Kalman một chiều (phát âm, nói)** | Hệ số cập nhật tính từ độ bất định và nhiễu đo; nhiễu đo ước lượng từ dữ liệu | Cần ước lượng nhiễu đo | ✅ |

**Căn cứ:** Elo (1978); Elo là cách ước lượng trực tuyến mô hình Rasch (IRT một tham số); Klinkenberg et al. (2011); Pelánek (2016); Kalman (1960). Tham số chọn bằng sai số dự đoán trên dữ liệu kiểm tra, so với mốc đơn giản.
| IRT | Chuẩn mực trong khảo thí | Cần hiệu chỉnh tham số câu hỏi trên nhiều dữ liệu | ❌ |
| Deep Knowledge Tracing | Mạnh nhất | Cần dữ liệu rất lớn, khó giải thích | ❌ |

### 2.4 Xếp hạng gợi ý học hôm nay

| Phương án | Ưu | Nhược | |
|---|---|---|---|
| Trọng số đặt tay (hiện tại) | Đã có | Không có căn cứ, thang đo lệch | ❌ |
| **Lợi ích học tập kỳ vọng trên mỗi phút** = phần cần học (FSRS, Elo) × độ vừa sức (đúng ~85%) × hiệu quả loại bài × giãn cách × ưu tiên, chia số phút | Mỗi thành phần có cơ sở; không cần dữ liệu huấn luyện | Trọng số ưu tiên cần xác định | ✅ |
| **Trọng số ưu tiên bằng AHP** (giáo viên so sánh cặp, CR < 0,1) | Có quy trình, trình bày được trước hội đồng | Phụ thuộc ý kiến chuyên gia lúc đầu | ✅ |
| **Contextual bandit (Thompson sampling tuyến tính)** + A/B + bộ mô phỏng học viên | Tự học từ kết quả "gợi ý → có làm → có tiến bộ", khởi đầu từ công thức trên; mô phỏng chứng minh khi ít người dùng | Cần nhật ký đủ lớn để thấy khác biệt thật | ✅ (giai đoạn 4) |
| Hồi quy logistic / LightGBM xếp hạng | Chính xác khi nhiều dữ liệu | Cần hàng nghìn–chục nghìn lượt | ⏳ (logistic dùng để hiệu chỉnh trọng số định kỳ) |
| LLM chọn bài | Linh hoạt | Bịa bài, không ổn định, tốn chi phí | ❌ |

**Căn cứ của từng thành phần:** đường quên và giãn cách (Cepeda et al., 2006; FSRS — Ye et al., 2022); Elo trong hệ thống học thích ứng (Pelánek, 2016); knowledge tracing (Corbett & Anderson, 1994); vùng phát triển gần và quy tắc 85% (Vygotsky, 1978; Bjork, 1994; Wilson et al., 2019); AHP (Saaty, 1980); bandit cho hệ thống dạy học thông minh (Clement et al., 2015). Chi tiết: [adaptive_v2_design.md](adaptive_v2_design.md) mục 4.3–4.4, kèm phần trả lời khi hội đồng hỏi (mục 4.8).

### 2.5 Lộ trình

| Phương án | Ưu | Nhược | |
|---|---|---|---|
| Lộ trình tĩnh (hiện tại) | Ổn định | Không thích ứng | ❌ |
| LLM sinh lại toàn bộ lộ trình | Linh hoạt | Bịa nội dung, mất tiến độ, khó kiểm thử | ❌ |
| **Điều chỉnh tuần kế tiếp theo năng lực: thêm module ôn điểm yếu, cho bỏ qua phần đã vững bằng kiểm tra nhanh; LLM chỉ hiểu mục tiêu ghi bằng lời** | Thích ứng mà vẫn ổn định, giữ tiến độ | Cần mô hình năng lực ở 2.3 | ✅ |

### 2.6 Vai trò của LLM (Gemini)

| Phương án | Ưu | Nhược | |
|---|---|---|---|
| Không dùng | Rẻ | Gợi ý khô | ❌ |
| LLM quyết định học gì | Gây ấn tượng | Không tin cậy, khó chứng minh | ❌ |
| **LLM chỉ diễn đạt: lời giải thích từ con số, báo cáo tuần, mô tả lộ trình, phân tích mục tiêu** | Thuyết phục, an toàn, lỗi thì dùng câu mẫu | Tốn token (giảm bằng chạy nền và lưu lại) | ✅ |

---

## 3. Giải pháp đề xuất

**Kết hợp mô hình học máy giáo dục để quyết định, và LLM để diễn đạt:**

| Giai đoạn | Nội dung | Ước lượng |
|---|---|---|
| 1. Sở cứ và mô hình | Ôn từ có kiểm tra (1–3 bài/từ theo độ nhớ) + FSRS + Elo + Kalman + kiểm chứng mô hình | ~11,75 ngày công |
| 2. Gợi ý có căn cứ | Lợi ích kỳ vọng trên mỗi phút + AHP + nhật ký gợi ý + lời giải thích bằng Gemini | ~4 ngày công |
| 3. Lộ trình thích ứng | Điều chỉnh tuần kế tiếp + mục tiêu bằng lời + báo cáo tuần | ~4,5 ngày công |
| 4. Tự học từ kết quả | Thompson sampling tuyến tính + A/B + bộ mô phỏng học viên + nghiên cứu cắt bỏ + hồi quy logistic hiệu chỉnh | ~7 ngày công |

**Vì sao đây là lựa chọn tốt nhất:**

1. **Có sở cứ:** mọi đánh giá dựa trên câu trả lời được chấm, không dựa vào tự khai.
2. **Giải thích được và có căn cứ:** mỗi gợi ý kèm con số cụ thể (xác suất còn nhớ, phần trăm nắm vững, dự đoán làm đúng); mỗi tham số có nguồn gốc — từ mô hình, từ tài liệu nghiên cứu, từ AHP hoặc từ dữ liệu — không có trọng số tự điền.
3. **Hợp quy mô dữ liệu:** FSRS, Elo và công thức lợi ích kỳ vọng chạy tốt ngay khi ít người dùng; bandit được chuẩn bị dữ liệu từ giai đoạn 2 và chứng minh bằng mô phỏng.
4. **An toàn:** LLM không quyết định nội dung học nên không bịa bài; lỗi AI không làm hỏng chức năng.
5. **Ít ảnh hưởng mobile:** chỉ màn ôn từ là bắt buộc (~3,75 ngày công); thuật toán gợi ý và bandit đổi hoàn toàn ở server.
