# Đặc tả chức năng: Gia sư AI (chatbox)

| | |
|---|---|
| Phiên bản | 0.3 (D5: chuyển sang Azure OpenAI vì quota Gemini Free không đủ, 25/11/2026) |
| Ngày | 23/11/2026 |
| Trạng thái | Đã chốt phạm vi, chưa triển khai |
| Tài liệu liên quan | [ai_tutor_design.md](ai_tutor_design.md) (thiết kế kỹ thuật), [ai_tutor_plan.md](ai_tutor_plan.md) (kế hoạch thực hiện) |

---

## 1. Tổng quan

| | |
|---|---|
| Vấn đề | Học viên gặp chỗ chưa hiểu (ngữ pháp, từ vựng, vì sao mình sai, nội dung tài liệu khóa học) phải tự tra cứu hoặc chờ giáo viên. Giáo viên muốn tìm nhanh kiến thức, bài luyện, và tóm tắt tài liệu để dạy |
| Kết quả mong muốn | Một chatbox gia sư AI trả lời câu hỏi tiếng Anh dựa trên kho bài học và tài liệu khóa học của NexLingo, có trích dẫn nguồn; tóm tắt và hỏi đáp được tài liệu khóa học hoặc file người dùng gửi vào; với học viên, câu trả lời gắn với lỗi sai và trình độ của chính học viên đó |
| Người dùng | Học viên (app Flutter), Giáo viên và Quản trị (web) |

**Quyết định đã chốt (23/11/2026):**

| # | Nội dung | Quyết định |
|---|---|---|
| D1 | Vai trò được dùng | Mọi vai trò: học viên, giáo viên, quản trị |
| D2 | Gói | Mọi gói, kể cả Free; không kiểm tra Pro Max |
| D3 | Hạn mức | Không giới hạn số câu hỏi mỗi ngày |
| D4 | Cá nhân hóa | Chỉ học viên được trả lời dựa trên dữ liệu học của chính mình; giáo viên và quản trị chỉ hỏi kiến thức |
| D5 | Mô hình AI | Azure OpenAI cùng resource với luyện nói: `gpt-4.1-mini` trả lời, `text-embedding-3-small` nhúng. Đổi về Gemini bằng biến môi trường khi cần (sửa 25/11/2026: gói Gemini Free chỉ 1.000 lượt embedding/ngày, không đủ cho D3) |
| D6 | Tài liệu khóa học | Hỏi đáp và tóm tắt được tài liệu giáo viên tải lên khóa học, trong phạm vi khóa học người dùng có quyền |
| D7 | File gửi vào chatbox | Mọi vai trò gửi được file vào hội thoại để hỏi đáp, tóm tắt; chỉ người gửi dùng được; ưu tiên làm sau D6 |
| D8 | Kênh nhận câu trả lời | Gửi câu hỏi bằng REST, nhận câu trả lời dần qua WebSocket realtime đang có (cùng kênh với chat) |

---

## 2. Mục tiêu

1. Trả lời câu hỏi tiếng Anh bằng tiếng Việt hoặc tiếng Anh, theo ngôn ngữ người hỏi dùng.
2. Mọi khẳng định kiến thức dẫn nguồn từ kho bài học hoặc tài liệu; không có thì nói rõ.
3. Học viên hỏi "vì sao tôi hay sai…", "tôi nên ôn gì" thì được trả lời bằng lỗi thật và tiến độ thật của mình.
4. Tóm tắt một tài liệu khóa học hoặc file đính kèm; trả lời câu hỏi về nội dung tài liệu kèm số trang/slide.
5. Gợi ý bước tiếp theo có thật trong hệ thống (mở bài luyện, điểm ngữ pháp, tài liệu).
6. Câu trả lời hiện dần theo thời gian thực, chữ đầu tiên trong vòng 3 giây (tóm tắt lần đầu tài liệu dài: trong vòng 8 giây).

---

## 3. Luồng nghiệp vụ

### 3.1 Hội thoại

| Bước | Người dùng | Hệ thống |
|---|---|---|
| 1 | Mở chatbox | Hiện danh sách hội thoại cũ, nút tạo hội thoại mới |
| 2 | Tạo hội thoại (tự do, hoặc gắn với một tài liệu khóa học), hoặc mở hội thoại cũ | Hiện lịch sử tin nhắn |
| 3 | Gửi câu hỏi | Nhận ngay xác nhận; câu trả lời hiện dần |
| 4 | Đọc câu trả lời | Hiện nguồn trích dẫn và nút hành động gợi ý (nếu có) |
| 5 | Bấm trích dẫn hoặc hành động | Mở đúng điểm ngữ pháp, bài luyện, từ vựng, tài liệu (đúng trang nếu là PDF) |

Tiêu đề hội thoại lấy tự động từ câu hỏi đầu tiên (hoặc tên tài liệu); người dùng được xóa hội thoại của mình.

### 3.2 Câu trả lời theo vai trò

| Vai trò | Được trả lời về | Không được |
|---|---|---|
| Học viên | Kiến thức tiếng Anh; lỗi sai, kỹ năng yếu, tiến độ từ vựng, kế hoạch hôm nay **của chính mình**; tài liệu các khóa học đang học; file mình gửi | Xem dữ liệu, tài liệu khóa học của người khác |
| Giáo viên | Kiến thức tiếng Anh; cách giải thích, bài luyện để dạy; tài liệu các khóa học mình phụ trách; file mình gửi | Hỏi dữ liệu của một học viên cụ thể (hướng sang dashboard) |
| Quản trị | Kiến thức tiếng Anh; nội dung kho học liệu; tài liệu mọi khóa học; file mình gửi | Hỏi dữ liệu của một học viên cụ thể |

### 3.3 Hỏi và tóm tắt tài liệu khóa học (D6)

| Bước | Người dùng | Hệ thống |
|---|---|---|
| 1 | Ở màn hình tài liệu của khóa học bấm "Hỏi AI về tài liệu này", hoặc trong chatbox chọn "Hỏi về tài liệu" → khóa học → tài liệu | Tạo hội thoại gắn với tài liệu |
| 2 | Bấm "Tóm tắt" | Trả bản tóm tắt: ý chính theo từng phần, từ vựng/ngữ pháp trọng tâm, câu hỏi ôn tập gợi ý |
| 3 | Hỏi về nội dung ("slide 5 nói gì", "giải thích đoạn về câu điều kiện") | Trả lời dựa trên nội dung tài liệu, trích dẫn "Tên tài liệu – trang/slide n" |

Hội thoại tự do (không gắn tài liệu) của học viên cũng tìm trong tài liệu các khóa học đang học khi câu hỏi liên quan.

**Tài liệu hỗ trợ:** PDF, DOCX, PPTX, XLSX đã có trong khóa học (tối đa 10 MB). Video, âm thanh, hình ảnh chưa hỗ trợ. Tài liệu mới tải lên hoặc thay file sẵn sàng để hỏi sau khoảng 1 phút; khi chưa sẵn sàng, nút "Hỏi AI" hiện trạng thái "Đang xử lý tài liệu".

### 3.4 File gửi vào chatbox (D7)

| Bước | Người dùng | Hệ thống |
|---|---|---|
| 1 | Đính kèm file trong hội thoại | Tải lên, báo "Đang đọc tài liệu…" rồi "Sẵn sàng" |
| 2 | Bấm "Tóm tắt" hoặc đặt câu hỏi | Trả lời như mục 3.3, chỉ dùng file trong hội thoại này |

- File: PDF, DOCX, PPTX, TXT, tối đa 10 MB, tối đa 3 file mỗi hội thoại.
- Chỉ người gửi dùng được. File tự xóa sau 7 ngày hoặc khi xóa hội thoại.

### 3.5 Giới hạn chủ đề

- Chỉ trả lời về học tiếng Anh, cách dùng NexLingo, và nội dung tài liệu đang hỏi.
- Câu hỏi ngoài chủ đề: từ chối lịch sự, gợi ý hỏi về tiếng Anh.
- Không có thông tin trong kho hoặc tài liệu: trả lời "chưa có trong tài liệu", có thể giải thích chung nhưng ghi rõ là không có nguồn.

### 3.6 Dừng, mất kết nối và lỗi

| Tình huống | Hành vi |
|---|---|
| Bấm "Dừng" khi đang trả lời | Dừng sinh câu trả lời, lưu phần đã có với trạng thái "đã dừng" |
| Rời màn hình hoặc mất mạng khi đang trả lời | Câu trả lời vẫn sinh tiếp và được lưu; mở lại hội thoại thì thấy đủ |
| Gửi câu hỏi khi câu trước chưa trả lời xong | Từ chối, báo đang trả lời câu trước |
| Tài liệu chưa xử lý xong | Báo "Đang xử lý tài liệu, thử lại sau ít phút" |
| PDF dạng ảnh scan, không có chữ | Báo "Không đọc được chữ trong tài liệu này" |
| AI lỗi hoặc quá 60 giây (tóm tắt: 120 giây) | Báo lỗi, cho bấm "Thử lại" |
| Hệ thống đang quá tải | Báo bận, thử lại sau ít giây |

---

## 4. Kho kiến thức

| Nguồn | Nội dung đưa vào | Ai tìm được |
|---|---|---|
| Điểm ngữ pháp | Tên, trình độ CEFR, tóm tắt tiếng Việt | Mọi người dùng |
| Câu hỏi bài luyện kỹ năng | Câu hỏi, đáp án đúng, giải thích tiếng Việt, điểm ngữ pháp | Mọi người dùng |
| Từ vựng | Từ, phiên âm, nghĩa, ví dụ, collocation, ghi chú sắc thái | Mọi người dùng |
| Quan hệ kiến thức | Cặp điểm ngữ pháp dễ nhầm, điểm cần học trước | Mọi người dùng |
| Tài liệu khóa học | Chữ trong file, chia đoạn, kèm số trang/slide | Học viên đang học khóa học, giáo viên phụ trách, quản trị |
| File gửi vào chatbox | Chữ trong file, chia đoạn | Chỉ người gửi, trong hội thoại đó |

Điểm ngữ pháp và bài luyện thuộc riêng một khóa học (`contentScope = COURSE`) không đưa vào phần dùng chung. Nội dung kho sửa hoặc xuất bản mới được cập nhật trong vòng 1 giờ; tài liệu khóa học cập nhật ngay khi tải lên, thay file hoặc xóa.

---

## 5. Dữ liệu học viên dùng cho cá nhân hóa

Chỉ đọc dữ liệu của chính học viên đang hỏi.

| Dữ liệu | Dùng để |
|---|---|
| Trình độ CEFR, mức thành thạo chung | Chọn độ khó khi giải thích, lọc bài gợi ý |
| Kỹ năng và điểm ngữ pháp yếu nhất | Trả lời "tôi nên ôn gì" |
| Câu làm sai gần đây (tối đa 5 câu) kèm đáp án đúng | Giải thích dựa trên lỗi thật |
| Tiến độ từ vựng: đang học, đến hạn ôn, hay quên | Trả lời về từ vựng |
| Kế hoạch học hôm nay | Nhắc việc cần làm |

---

## 6. Chặn kỹ thuật (không phải hạn mức)

| Chặn | Giá trị |
|---|---|
| Độ dài một câu hỏi | Tối đa 1.000 ký tự |
| Câu trả lời đang sinh mỗi người | 1 |
| Câu trả lời đang sinh trên toàn hệ thống | 32 (cấu hình được) |
| Thời gian tối đa một câu trả lời | 60 giây (tóm tắt: 120 giây) |
| File gửi vào chatbox | 10 MB, 3 file mỗi hội thoại |
| Độ dài tài liệu được đọc | Tối đa 300 trang hoặc 400.000 ký tự; phần dư bị bỏ và có báo |

Không giới hạn số câu hỏi mỗi ngày (D3). Bản tóm tắt tài liệu được lưu lại, hỏi lại không tốn thêm chi phí. Mọi câu trả lời đều ghi số token và thời gian để quản trị theo dõi chi phí.

---

## 7. Dữ liệu lưu

| Dữ liệu | Nội dung |
|---|---|
| Hội thoại | Chủ sở hữu, tiêu đề, tài liệu gắn kèm (nếu có), tóm tắt hội thoại (khi dài), thời điểm |
| Tin nhắn | Người gửi hoặc AI, nội dung, trích dẫn, hành động gợi ý, trạng thái, số token, thời gian trả lời |
| Tài liệu đã đọc | Nguồn (tài liệu khóa học hoặc file đính kèm), trạng thái xử lý, số trang, bản tóm tắt đã lưu |
| Kho kiến thức | Đoạn kiến thức và đoạn tài liệu đã nhúng, quan hệ kiến thức |

Xóa tài khoản thì xóa hội thoại, tin nhắn và file đính kèm của người đó. Giáo viên xóa tài liệu khóa học thì xóa phần đã đọc và bản tóm tắt của tài liệu đó; hội thoại gắn với tài liệu vẫn còn nhưng không hỏi tiếp được.

---

## 8. Thống kê cho quản trị

Thêm vào dashboard quản trị: số câu hỏi và số token theo ngày, theo vai trò; số lần tóm tắt tài liệu; 10 người dùng hỏi nhiều nhất; tỉ lệ câu trả lời lỗi; số tài liệu xử lý lỗi hoặc không đọc được chữ.

---

## 9. Ngoài phạm vi

- Kiểm tra gói, hạn mức số câu hỏi (D2, D3).
- Đọc chữ từ PDF scan, ảnh chụp (OCR); video, âm thanh trong tài liệu khóa học.
- Hỏi bằng giọng nói (đã có ở chức năng Luyện nói).
- AI tự thực hiện thao tác thay người dùng (giao bài, ghi danh…).
- Đánh giá thích / không thích câu trả lời.

---

## 10. Tiêu chí nghiệm thu

1. Học viên, giáo viên, quản trị ở mọi gói đều gửi được câu hỏi, không bị chặn vì gói hay số câu.
2. Chữ đầu tiên của câu trả lời xuất hiện dưới 3 giây (p95); tóm tắt lần đầu dưới 8 giây.
3. Ít nhất 80% câu hỏi ngữ pháp trong bộ đánh giá có trích dẫn đúng nguồn.
4. Học viên hỏi về lỗi hay gặp thì câu trả lời nhắc đến câu sai thật của chính học viên đó.
5. Tóm tắt và hỏi đáp tài liệu khóa học trả lời đúng nội dung, trích dẫn đúng trang/slide (kiểm bằng 5 tài liệu mẫu).
6. Không ai tìm được tài liệu của khóa học mình không có quyền, hay file người khác gửi.
7. Giáo viên, quản trị không nhận được dữ liệu học tập của bất kỳ học viên nào qua chatbox.
8. Mọi hành động gợi ý mở đúng nội dung có thật.
9. Mất kết nối giữa chừng thì mở lại hội thoại vẫn thấy câu trả lời đầy đủ; bấm "Dừng" thì việc sinh câu trả lời dừng lại.
10. Mỗi câu trả lời có số token và thời gian được lưu; bản tóm tắt tài liệu được dùng lại khi tài liệu không đổi.
