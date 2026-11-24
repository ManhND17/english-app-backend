# Kế hoạch thực hiện: Gia sư AI (3 người, 8 ngày, có dùng AI hỗ trợ code)

| | |
|---|---|
| Phiên bản | 0.3 (ước lượng khi cả nhóm dùng AI hỗ trợ code) |
| Ngày | 23/11/2026 |
| Đặc tả | [ai_tutor_spec.md](ai_tutor_spec.md) |
| Thiết kế | [ai_tutor_design.md](ai_tutor_design.md) (viết tắt TK) |

---

## 1. Ước lượng

### 1.2 Bảng ước lượng

| Hạng mục | Ước lượng| Ghi chú |
|---|---|---|
| Hạ tầng: pgvector, migration `V127`, thư viện PDFBox/POI, kiểm tra trên DB thật | 0,75 | Migration sinh nhanh; kiểm tra trên DB thật vẫn làm tay |
| Nạp kho học liệu: chia đoạn, nhúng, job nạp lại | 1,25 | Code theo mẫu, có sẵn entity nguồn |
| Tìm kiếm lai có lọc quyền + `kb_relation` | 1,5 | SQL sinh nhanh, nhưng phải tự kiểm đúng quyền và chỉnh thứ hạng |
| API hội thoại, `TutorGuard`, idempotency, dừng | 1 | CRUD và kiểm tra đầu vào theo mẫu module chat |
| Điều phối + gửi câu trả lời qua WebSocket | 2 | Phần đồng thời, dừng, mất kết nối cần thử tay |
| Prompt theo vai trò, công cụ, verifier, tóm tắt hội thoại dài | 2 | Công cụ sinh nhanh; prompt phải thử và chỉnh nhiều vòng |
| Tài liệu lớp: sự kiện, đọc theo trang/slide, chia đoạn, `aiStatus` | 1,5 | Code tách chữ sinh nhanh; phải thử với file thật |
| Tóm tắt tài liệu: toàn văn, map-reduce, lưu bản tóm tắt | 1 | Logic ngắn; chất lượng tóm tắt phải đọc tay |
| File đính kèm: tải lên, xử lý, hết hạn 7 ngày | 0,75 | Dùng lại gần hết phần tài liệu lớp |
| Flutter: chatbox, sự kiện `tutor.*`, trích dẫn, hành động, tài liệu lớp, đính kèm | 3 | Giao diện sinh nhanh; vẫn phải chạy trên máy thật |
| Web: trang `/tutor`, nút "Hỏi AI" ở tài liệu lớp, khối thống kê | 1,25 | Có sẵn mẫu trang chat và dashboard |
| Bộ đánh giá (40–60 câu hỏi + 5 tài liệu mẫu) + tinh chỉnh | 1,5 | AI soạn nháp câu hỏi; chấm và chỉnh vẫn làm tay |
| Kiểm thử tích hợp, triển khai, chuẩn bị demo | 2 | Phần lớn là chạy thử và sửa trên môi trường thật |
| **Tổng** | **19,5** | |

Với 3 người: **8 ngày** (24 ngày công, dư ~4,5 ngày cho sửa lỗi, đọc lại code AI và họp).

---

## 2. Chia việc

| Người | Vai trò | Phụ trách | Ước lượng (ngày công) |
|---|---|---|---|
| Người 1 | Backend AI | `TutorLlmClient`, `TutorOrchestrator`, `TutorStreamPublisher`, prompt, công cụ, verifier, `DocumentSummarizer`, tóm tắt hội thoại; nửa bộ đánh giá | ~5,75 |
| Người 2 | Backend dữ liệu | Hạ tầng, `KnowledgeIndexer`, `KnowledgeRetriever`, API hội thoại, `TutorGuard`, `DocumentProcessor`, file đính kèm, dọn dữ liệu, thống kê | ~6,75 |
| Người 3 | Flutter + Web | Chatbox Flutter, trang `/tutor` và nút "Hỏi AI" trên web (AI giúp làm được cả hai nền tảng); nửa bộ đánh giá; kịch bản demo | ~5 |

Kiểm thử tích hợp và demo (2 ngày công) chia đều cho cả nhóm ở ngày 7–8.

---

## 3. Ngày 1: chốt nền chung

| Việc | Người | Kết quả |
|---|---|---|
| Kiểm tra G1: bật `vector`, `unaccent` trên DB thật | 2 | Có/không; nếu không, chọn phương án dự phòng (TK §0) |
| Kiểm tra G2, G3: stream + tool calling + embedding Gemini qua Spring AI 1.1.8 | 1 | Đoạn code thử chạy được, chốt cách gọi |
| Kiểm tra G4: tách chữ 5 tài liệu mẫu bằng PDFBox/POI | 2 | Chốt thư viện |
| Chốt contract REST + sự kiện `tutor.*` (TK §5), kèm ví dụ JSON | 1, 2, 3 | Commit TK bản chốt; đây cũng là đầu vào chung cho AI của cả nhóm |
| Mock: REST trả 202 và script đẩy sự kiện `tutor.*` giả qua kết nối realtime | 3 | Client làm song song, không chờ backend |
| Commit khung gói `tutor`, mã lỗi 9500–9511, khóa cấu hình `tutor.*`, thư viện mới | 2 | Cả nhóm cùng nền |

---

## 4. Lịch

| Ngày | Người 1 (AI) | Người 2 (Dữ liệu) | Người 3 (Flutter + Web) |
|---|---|---|---|
| 1 | Mục 3 | Mục 3 | Mục 3 |
| 2 | `TutorLlmClient` + `TutorOrchestrator` + `TutorStreamPublisher`: hỏi → chữ chạy qua WebSocket **chưa có truy hồi**; đo G5 | Migration `V127`; `KnowledgeIndexer` | Khung chatbox Flutter + nhận `tutor.*` trên mock |
| 3 | Prompt theo vai trò có trích dẫn; 8 công cụ + `TutorToolRegistry` | API hội thoại (tạo, danh sách, lịch sử, xóa, dừng), `TutorGuard`; bắt đầu `KnowledgeRetriever` | Nối API thật: lịch sử, tin `STREAMING`, lỗi, thử lại, nút dừng |
| 4 | `TutorAnswerVerifier` + hành động gợi ý; tóm tắt hội thoại dài | `KnowledgeRetriever` hoàn chỉnh: lai + RRF + lọc quyền + `kb_relation` | Trích dẫn, mở hành động gợi ý đúng màn hình |
| **Mốc 1 (cuối ngày 4)** | **Demo: hỏi ngữ pháp trên app → chữ chạy có trích dẫn; học viên hỏi lỗi hay gặp → nhắc lỗi thật** | | |
| 5 | `DocumentSummarizer` (toàn văn, map-reduce, lưu bản tóm tắt, khóa tóm tắt trùng); prompt chế độ tài liệu | `DocumentProcessor` cho tài liệu lớp: sự kiện, đọc theo trang/slide, chia đoạn, `aiStatus`, job quét lệch | Trang `/tutor` trên web |
| 6 | Chạy bộ đánh giá; chỉnh prompt, số đoạn, cách chia đoạn | File đính kèm (tải lên, xử lý, `tutor.document`, hết hạn, dọn khi xóa tài khoản); `GET /admin/tutor/usage` | "Hỏi AI về tài liệu này" + chế độ tóm tắt trên Flutter và web; khối thống kê dashboard |
| **Mốc 2 (cuối ngày 6)** | **Demo: tóm tắt và hỏi đáp một tài liệu lớp trên app và web, đúng quyền theo lớp** | | |
| 7 | Cả nhóm: kiểm thử quyền (học viên ngoài lớp, giáo viên khác lớp), timeout, mất kết nối giữa chừng, tải ~20 người cùng lúc, deploy staging. Người 3 làm thêm đính kèm file trên Flutter | | |
| 8 | Cả nhóm: sửa lỗi, kịch bản demo, `ai_tutor_mobile_guide.md` | | |

---

## 5. Cách dùng AI cho hiệu quả

| Việc | Cách làm |
|---|---|
| Sinh code backend | Đưa AI đúng mục TK liên quan (bảng, API, mã lỗi) và một lớp mẫu có sẵn trong dự án (ví dụ module chat), yêu cầu theo quy ước dự án: import thay tên lớp đầy đủ, không comment thừa, `ApiResponse`, `ErrorCode` |
| Sinh test | Yêu cầu AI viết test cho từng quy tắc trong TK (lọc quyền, chia đoạn, gom `delta`, verifier) trước khi viết code xử lý |
| Giao diện | Đưa contract sự kiện `tutor.*` và màn hình chat có sẵn làm mẫu |
| Bộ đánh giá | AI soạn nháp 60 câu hỏi kèm nguồn mong đợi từ dữ liệu thật; người chọn và sửa còn 40–60 câu |
| Đọc lại | Mọi code AI sinh phải chạy `./mvnw test`, checkstyle, `npm run build` và được người thứ hai xem trước khi gộp |

---

## 6. Điểm dễ đụng nhau

| Chỗ | Ai sửa | Cách tránh |
|---|---|---|
| `ErrorCode`, `application.yaml`, `pom.xml` | Người 2 (ngày 1) | Thêm hết một lần ở ngày 1 |
| `TeachingMaterialService` (phát sự kiện), `TeachingMaterialResponse` (`aiStatus`) | Người 2 | Chỉ thêm, không đổi hành vi cũ |
| `AccountDataPurgeService` | Người 2 | Làm ở ngày 6 |
| Kênh realtime (`RealtimePublisher`) | Người 1 | Chỉ gọi `sendToUser` với `type` mới `tutor.*`, không sửa lớp realtime |
| Dashboard quản trị (web) | Người 3 | Thêm khối mới, không sửa khối cũ |
| Contract sự kiện `tutor.*` | Người 1 | Đổi gì phải báo Người 2, 3 và sửa TK §5.2 |

---

## 7. Thứ tự cắt khi trễ

1. File đính kèm trong chatbox (giữ tài liệu lớp).
2. Map-reduce cho tài liệu rất dài (chỉ tóm tắt tài liệu ≤ 300.000 ký tự, dài hơn báo chưa hỗ trợ).
3. Mở rộng theo `kb_relation`.
4. Hành động gợi ý.
5. Tóm tắt hội thoại dài, chỉ giữ 6 lượt gần nhất.
6. Khối thống kê trên dashboard (giữ endpoint `/admin/tutor/usage`).

---

## 8. Rủi ro

| Rủi ro | Xử lý |
|---|---|
| Code AI sinh sai logic, lệch quy ước dự án, hoặc lỗi bảo mật (đặc biệt phần lọc quyền) | Viết test theo TK trước; người thứ hai đọc lại; ca kiểm thử quyền riêng ở ngày 7 |
| Ước lượng quá lạc quan | Dư ~4,5 ngày công; nếu hết dư thì cắt theo mục 7 |
| DB không bật được pgvector | Phát hiện ngày 1; phương án dự phòng TK §0 G1 |
| Không giới hạn câu hỏi, tóm tắt tài liệu dài tốn token → hết hạn mức Gemini, kéo theo luyện nói và tạo nội dung | Chặn kỹ thuật (TK §4.2); lưu và dùng lại bản tóm tắt; theo dõi `/admin/tutor/usage`; đặt `tutor.daily-limit` khi cần |
| Lộ tài liệu lớp cho người ngoài lớp | Lọc quyền ngay trong truy vấn; kiểm thử quyền ở ngày 7 |
| Tài liệu PDF scan, định dạng lạ | Trạng thái `NO_TEXT` rõ ràng; OCR ngoài phạm vi |
| Luồng sự kiện dày làm nặng WebSocket/Redis | Gom chữ 150 ms; `tutor.done` mang toàn văn; đo ở ngày 2 (G5) |
| AI bịa thông tin trong câu trả lời | Bắt buộc trích dẫn, cho phép "chưa có trong tài liệu", đo bằng bộ đánh giá |
| Người 3 làm cả Flutter và web | Web chỉ 1,25 ngày công và có mẫu sẵn; nếu trễ, Người 2 nhận phần khối thống kê |
| API Spring AI khác giữa các phiên bản | Thử ngay ngày 1 (G2) |
