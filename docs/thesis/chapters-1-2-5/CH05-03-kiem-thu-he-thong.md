# Chương 5 · Kiểm thử hệ thống

Phạm vi gồm mã test ở ba repository và báo cáo cục bộ có thể kiểm tra lại. Bản khảo sát ngày 02/12/2026 lấy Backend ae35c4c, Mobile ec6cafb kèm thay đổi trong cây làm việc, Web ce6d99e. [Sổ bằng chứng](01-evidence-index.md) và [hồ sơ thực nghiệm AI](CH05-04-thuc-nghiem-danh-gia-AI.md) dùng chung quy ước trạng thái.

## Bộ kiểm thử hiện có

| Thành phần, loại | Phạm vi/phương pháp kiểm kê | Kỳ vọng khi thực thi | Quan sát trong đợt này | Trạng thái |
|---|---|---|---|---|
| Mobile, unit/widget/contract | `rg --files test -g '*_test.dart'` đếm 281 file. Có test repository, Cubit, điều hướng, widget, giả lập store và realtime. | Kiểm logic, hợp đồng DTO và trạng thái UI trong VM. | Đọc test, CI và artifact Flutter ở dưới. | CONFIRMED_CODE, E-QA-004, E-QA-016, E-QA-025, E-QA-028 |
| Backend, JUnit/Mockito và tích hợp | `rg --files src/test/java -g '*Test.java'` đếm 283 file, trong đó 27 file khớp `*IntegrationTest.java`. Có suite nghiệp vụ, SQL/Flyway, ACL, kiểm tra nhãn và giới hạn quyền tài liệu. | Unit chạy trên fixture/mocks, nhóm tích hợp cần PostgreSQL thử cục bộ. | Đọc các ca mẫu và workflow PR. Trong target có lớp đã biên dịch, chưa tìm thấy target/surefire-reports. | CONFIRMED_CODE cho suite, NOT_VERIFIED cho trạng thái xanh hiện tại, E-QA-005, E-QA-007 đến E-QA-024 |
| Backend, hiệu năng | LeaderboardLoadPostgresIntegrationTest có điều kiện bật riêng cho bài tải và yêu cầu đúng DB thử. | Truy vấn xếp hạng và job tuần đáp ứng giới hạn trong ca. | Chỉ đọc thiết kế fixture. | NOT_RUN, E-QA-022 |
| Web, QA Admin và Giáo viên | Kiểm scripts và tìm *.test.*, *.spec.*, thư mục/cấu hình Vitest, Jest, Playwright, Cypress trong repo Web. | build và lint kiểm được lỗi kiểu, build và quy tắc mã. | Không tìm thấy script chạy test hoặc suite UI/E2E trong phạm vi này. StudentTestsTab là giao diện dữ liệu người học. | NOT_FOUND cho suite Web, E-QA-006 |
| Xuyên ba ứng dụng | Mobile có thư mục artifacts/physical-e2e chứa các ảnh/chụp cây UI của từng bước. | Theo dõi được giao dịch từ UI tới trạng thái của bên còn lại. | Ảnh rời không cho tổng số ca PASS, revision chạy hoặc bảo đảm trạng thái ở Backend. | NOT_VERIFIED cho E2E hiện tại, xem các ca thủ công cuối bảng. |

Các số đếm tệp là kết quả kiểm kê mã nguồn. Một tệp có thể chứa nhiều ca, nhiều assertion hoặc chạy nhiều lần theo dữ liệu. Chưa đo tỷ lệ bao phủ lệnh/nhánh.

## Kết quả đã quan sát từ báo cáo

| Run và môi trường | Kỳ vọng | Giá trị quan sát | Ý nghĩa và giới hạn |
|---|---|---|---|
| Mobile, baseline 19/11/2026, máy phát triển Windows, Flutter 3.44.2 / Dart 3.12.2 | Thực thi trọn suite thời điểm đó. | Báo cáo dự án và log cùng ngày ghi 3.285 đạt, 23 lỗi, exit 1. Lỗi gồm các luồng router và widget được trình bày trong báo cáo. | Lần trước sửa, độc lập với lần cuối. E-QA-001 |
| Mobile, lần cuối 19/11/2026, máy cục bộ, platform vm | Tất cả ca hiện thành công. | **3.308 đạt, 0 lỗi, 0 bỏ qua**. JSON có 3.702 sự kiện testDone: 3.308 hidden=false và 394 hidden=true (tải suite); tất cả success, skipped=false. done.success=true, thời gian cuối **384.612 ms** (384,612 giây). Dòng cuối bản văn bản hiển thị 06:21. Báo cáo ghi exit 0. | OBSERVED_RUNTIME. Repo khi bắt đầu xử lý ở HEAD 806fbfe8144d9b3eefefed42c27550f23b99a164, có sửa trước lần chạy cuối. Thiếu SHA riêng đóng gói đúng trạng thái cuối. Ngày khảo sát đọc lại log là 02/12/2026. Báo cáo còn ghi sửa assertion OTP sau lần này mà chưa chạy lại full suite. Không áp số này cho HEAD hiện tại hay CI. E-QA-001, E-QA-002, E-QA-003 |
| Mobile, artifact adaptive-testing-v2-final-tests, Windows, mtime 26/11/2026 | Hoàn thành nhóm test được chạy. | Dòng cuối 03:04 +486, thông báo thành công. | OBSERVED_RUNTIME ở mức tổng hợp. Phiên bản SDK, commit, lệnh và số ca bỏ qua riêng của lượt này chưa xác minh. Không cộng 486 vào 3.308. E-QA-027 |
| Backend/Web tại revision hiện tại | Có báo cáo ghim SHA, số ca và môi trường. | Chưa tìm thấy kết quả Surefire ở target hiện có hoặc báo cáo test Web tương ứng. | NOT_VERIFIED. E-QA-005, E-QA-006 |

Lệnh của lượt Mobile cuối được báo cáo từ root Mobile: `flutter test --no-pub --reporter expanded --file-reporter json:artifacts/flutter-full-test-final-2026-11-19.jsonl`. Sau chạy, báo cáo ghi tệp JSON được đổi tên thành *.json.log. suite/testStart ẩn dùng để tải tệp không tính là ca người dùng. Đợt thu thập hiện tại chỉ đọc báo cáo. Chưa thiết lập một checkout dùng riêng với cache, DB thử và tích hợp mô phỏng để chạy lại toàn bộ trên ba SHA. Bộ tutor live cần DB chứa kho tri thức và model thật; bộ tải cần seed DB. [E-QA-001, E-QA-002, E-QA-005, E-QA-022, E-B-312]

## Ca kiểm thử để đưa vào luận văn

Các trường “điều kiện và dữ liệu”, “bước” nêu fixture hoặc dữ liệu giả lập. Mỗi hàng cho biết mục tiêu qua tên ca và kết quả kiểm được. NOT_RUN ở đây có nghĩa là không thực thi riêng ca đó trong đợt thu thập ngày 02/12. Số liệu tổng hợp của bộ lịch sử không được gán cho các hàng này.

| ID | Chức năng / mục tiêu | Vai trò, nền tảng | Điều kiện và dữ liệu thử | Bước thực hiện | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Loại / bằng chứng |
|---|---|---|---|---|---|---|---|---|
| TC-001 | Đăng ký OTP | Học viên / Backend | Email thử chưa tồn tại | Đăng ký với địa chỉ giả, kiểm tra repository và bộ gửi mã | Có mã chờ, chưa tạo tài khoản | Chưa chạy ở bản khảo sát | NOT_RUN | Tự động hiện có · E-QA-007 |
| TC-002 | Cấp câu xếp lớp | Học viên / Mobile → Backend | Phiên đang thi, một câu đã cấp | Gọi câu kế tiếp hai lần rồi gửi ID một câu chưa cấp | Retry trả lại cùng câu, ID không thuộc lượt bị từ chối | Chưa chạy ở bản khảo sát | NOT_RUN | Tự động hiện có · E-QA-008 |
| TC-003 | Lộ trình sau đánh giá | Học viên / Backend | Có điểm đầu và cuối, CEFR khác nhau | Dựng ca tăng bậc và ca C2, tính lại mục tiêu/ưu tiên | Tăng bậc theo nhánh, chặn trên C2, loại kỹ năng trùng | Chưa chạy ở bản khảo sát | NOT_RUN | Tự động hiện có · E-QA-009 |
| TC-004 | Ôn từ vựng | Học viên / Backend | Một từ đã nhớ, phiên ôn có bài gõ | Gửi câu trả lời và kiểm tra số lượt cập nhật lịch | Lịch của từ được cập nhật đúng một lần | Chưa chạy ở bản khảo sát | NOT_RUN | Tự động hiện có · E-QA-010 |
| TC-005 | Kiểm chứng mô hình | Admin / Backend | Dữ liệu dự báo biết trước, tập quá nhỏ | Chạy fixture hoàn hảo/ngẫu nhiên rồi hỏi ngưỡng mẫu | Metric phản ánh xác suất đầu vào, API báo thiếu dữ liệu | Chưa chạy ở bản khảo sát | NOT_RUN | Tự động hiện có · E-QA-011 |
| TC-006 | Đánh giá IPA | Học viên / Mobile → Backend | Tệp đọc được, provider giả trả điểm hoặc lỗi | Gửi tệp và so log/sự kiện ở hai nhánh | Lưu điểm và phát sự kiện khi có kết quả, lỗi provider không lưu điểm giả | Chưa chạy ở bản khảo sát | NOT_RUN | Tự động hiện có · E-QA-012 |
| TC-007 | Đánh giá hội thoại | Học viên / Backend | Checklist và các lượt nói giả | Đưa dẫn chứng sai lượt, sau đó đưa checklist hợp lệ | Sai lượt bị bác bỏ, điểm dẫn xuất từ checklist | Chưa chạy ở bản khảo sát | NOT_RUN | Tự động hiện có · E-QA-013 |
| TC-008 | Truy hồi học liệu | Học viên / Backend | DB thử có hai khóa và các tài liệu riêng | Truy vấn với người chỉ có quyền một khóa | Không trả tài liệu riêng của khóa còn lại | Chưa chạy ở bản khảo sát | NOT_RUN | Tự động hiện có · E-QA-014 |
| TC-009 | Biến thể gia sư | Học viên / Backend | Mock truy hồi, mô hình và câu nối tiếp | Chạy cùng câu qua M1 và các cấu hình có truy hồi | M1 không nhận nguồn, chỉ biến thể rewrite nối câu trước | Chưa chạy ở bản khảo sát | NOT_RUN | Tự động hiện có · E-QA-029 |
| TC-010 | Mua Android | Học viên / Mobile → Backend | Mô phỏng store, token và sản phẩm thử | Verify dữ liệu hợp lệ, rồi đổi sản phẩm gắn với bằng chứng mua | Đúng điều kiện cấp gói và thử acknowledge, sai sản phẩm bị từ chối | Chưa chạy ở bản khảo sát | NOT_RUN | Tự động hiện có · E-QA-015 |
| TC-011 | Khôi phục mua | Học viên / Mobile | Khởi tạo cubit với store giả | Đăng nhập, nạp paywall, xem thứ tự thao tác và số listener | Restore rồi tra gói/danh mục/giá theo chuỗi mong đợi | Chưa chạy ở bản khảo sát | NOT_RUN | Tự động hiện có · E-QA-016 |
| TC-012 | Đăng ký khóa | Học viên / Backend | Đã có yêu cầu chờ | Gửi lại yêu cầu khóa cũ rồi gửi khi vượt số yêu cầu mở | Chặn tạo trùng và vượt giới hạn | Chưa chạy ở bản khảo sát | NOT_RUN | Tự động hiện có · E-QA-017 |
| TC-013 | Tuần học và buổi trực tiếp | Học viên / Backend | Khóa có tuần draft và published | Đọc tuần của mình trước khi xin vào phòng | Chỉ thấy tuần công bố, DTO tuần không lộ URL họp | Chưa chạy ở bản khảo sát | NOT_RUN | Tự động hiện có · E-QA-018 |
| TC-014 | Gia hạn bài | Học viên và Giáo viên / Backend | Bài có hạn gốc, một yêu cầu chờ | Xin quá hạn và duyệt yêu cầu hợp lệ khác | Hạn quá điều kiện bị từ chối, yêu cầu hợp lệ có hạn riêng | Chưa chạy ở bản khảo sát | NOT_RUN | Tự động hiện có · E-QA-019 |
| TC-015 | Nộp khi khóa đã kết thúc | Học viên / Backend | Bài có hạn riêng đã duyệt | Nộp trước và sau hạn cá nhân của hai fixture | Nhánh còn hạn được xử lý, nhánh quá hạn bị từ chối | Chưa chạy ở bản khảo sát | NOT_RUN | Tự động hiện có · E-QA-026 |
| TC-016 | Công bố nhận xét | Giáo viên và Học viên / Backend | Nhận xét PRO_MAX đủ điểm/nội dung | Công bố, thử công bố lại, đọc danh sách người học | Lần đầu PUBLISHED, lần lặp báo lỗi, người học chỉ nhận bản công bố | Chưa chạy ở bản khảo sát | NOT_RUN | Tự động hiện có · E-QA-020 |
| TC-017 | Nhắn tin | Học viên và Giáo viên / Backend | Hội thoại trực tiếp và ID tin client thử | Gửi lại cùng ID, sau đó dùng thành viên ngoài hội thoại để gửi tin mới | Trả tin cũ khi retry đúng khóa, chặn người ngoài | Chưa chạy ở bản khảo sát | NOT_RUN | Tự động hiện có · E-QA-021 |
| TC-018 | Hồi phục thông báo | Học viên / Mobile | Hội thoại đang hoạt động | Bơm sự kiện push tiền cảnh vào fixture | Truy vấn REST để lấy phần thiếu của cuộc trò chuyện | Chưa chạy ở bản khảo sát | NOT_RUN | Tự động hiện có · E-QA-025 |
| TC-019 | Đánh giá cuối | Học viên / Backend | DB thử có câu đã gặp và chưa gặp | Chọn câu và mở hai lượt cùng loại song song | Ưu tiên câu chưa gặp, chỉ cho một lượt cuối đang hoạt động | Chưa chạy ở bản khảo sát | NOT_RUN | Tự động hiện có · E-QA-023 |
| TC-020 | Outbox | Backend | Sự kiện chờ giao dịch hoàn tất | Kiểm tra listener/phase của scheduler | Đánh thức dispatcher sau commit | Chưa chạy ở bản khảo sát | NOT_RUN | Tự động hiện có · E-QA-024 |
| TC-021 | Bảng xếp hạng tải lớn | Backend | PostgreSQL thử dùng riêng, cờ load bật | Seed fixture 100.000 người ảo, đo truy vấn và job tính tuần | Đối chiếu giới hạn trong bài test và ghi số đo môi trường riêng | Chưa chạy ở bản khảo sát | NOT_RUN | Tự động hiện có · E-QA-022 |
| TC-022 | Giao–nộp–chấm xuyên client | Giáo viên Web và Học viên Mobile | Khóa thử có hai tài khoản và bài vừa giao | Nộp, chấm ở Web, mở lại Mobile và đối chiếu ID/điểm/hạn | Kết quả gắn đúng bài và Học viên sau khi tải lại | Chưa chạy ở bản khảo sát | NOT_RUN | Thủ công đề xuất · E-QA-026 |
| TC-023 | Chống đọc chéo hồ sơ | Admin/Giáo viên Web | Hai Giáo viên có hai khóa độc lập | Đăng nhập từng vai trò, đọc học liệu/nhận xét qua tuyến hợp lệ | UI và quyền Backend khớp phạm vi được cấp | Chưa chạy ở bản khảo sát | NOT_RUN | Thủ công đề xuất · E-QA-014 |
| TC-024 | Mất mạng khi làm bài | Học viên Mobile | Đang xem bài tập dùng dữ liệu thử | Mất kết nối trước khi gửi, nối lại, mở lại danh sách và đối chiếu | Hiện lỗi có thể hiểu, xác định được kết quả từ Backend, không nhân đôi nghiệp vụ | Chưa chạy ở bản khảo sát | NOT_RUN | Thủ công đề xuất · E-QA-008 |
| TC-025 | Luyện bài kỹ năng | Học viên Mobile | Ngữ pháp/đọc/nghe có dữ liệu thử | Mở một bài theo từng kỹ năng, chọn đáp án, gửi rồi xem kết quả | Hiện kết quả tương ứng với bài và câu đã làm | Chưa chạy ở bản khảo sát | NOT_RUN | Thủ công đề xuất · E-QA-028 |
| TC-026 | Admin kiểm chứng bằng giao diện | Admin Web | Dữ liệu local đã gieo, giai đoạn thử trống và có mẫu | Chuyển sáu panel, đổi khoảng ngày, thử ma trận AHP không hợp lệ | Mỗi panel đọc đúng nguồn, dữ liệu thiếu có trạng thái, ma trận sai được phản hồi | Chưa chạy ở bản khảo sát | NOT_RUN | Thủ công đề xuất · E-QA-011 |
| TC-027 | Phân quyền Web và API | Admin, Teacher, Student | Ba tài khoản thử và hai khóa thuộc Teacher khác nhau | Student đăng nhập Web; Teacher thử API duyệt enrollment và ghi membership của Admin | Student bị từ chối phiên Web; thao tác chỉ dành Admin không được Teacher thực hiện | Chưa chạy ở bản khảo sát | NOT_RUN | Thủ công đề xuất · E-W-204, E-B-405, E-B-406 |
| TC-028 | Ghi danh xuyên client | Student Mobile, Admin Web | Khóa và yêu cầu thử đang PENDING | Mobile gửi request; Admin approve/reject; Mobile tải lại requests/enrolled | Trạng thái phản ánh quyết định Admin trên cùng request, không tạo enrollment từ request bị từ chối | Chưa chạy ở bản khảo sát | NOT_RUN | Thủ công đề xuất · E-M-406, E-W-406, E-B-404, E-B-405 |
| TC-029 | Nhận xét AI và fallback | Teacher Web, Student Mobile | Khóa PRO_MAX, dữ liệu kỳ học giả; provider mock | Sinh draft với phản hồi hợp lệ và lỗi giả lập; sửa/lưu/publish rồi mở Mobile | Draft chưa công bố không hiện cho Student; nguồn fallback được phân biệt, chỉ bản published được đọc | Chưa chạy ở bản khảo sát | NOT_RUN | Thủ công đề xuất · E-B-137, E-B-410, E-QA-020 |
| TC-030 | Đặc trưng audio cục bộ | Backend / Speaking | WAV tổng hợp 8 kHz/200 Hz, 2 giây, có khoảng lặng; ca thiếu audio | Gọi analyze và detectMime trên fixture có sẵn | Duration=2, pauseCount=1, fillerCount=2, pitch không rỗng; thiếu audio không bịa duration/pause | Chưa chạy ở bản khảo sát | NOT_RUN | Tự động hiện có · E-QA-031 |

Để xác nhận bản ứng viên, lưu command, SHA và diff nếu có, SDK/OS, timestamp, seed và đường dẫn báo cáo. Backend có lệnh `mvn -B verify` trong CI khi DB thử đã sẵn sàng. Web có `npm run lint` và `npm run build` khi môi trường đã có dependency, cần biên bản thao tác riêng cho các ca Admin/Giáo viên. Không dùng kết quả build làm kết quả ca chấp nhận. [E-QA-004, E-QA-005, E-QA-006]

## Dấu vết kiểm chứng

Tra E-QA-001 đến E-QA-029 và E-QA-031 tại [sổ bằng chứng thống nhất](01-evidence-index.md). Registry ghi đường dẫn, symbol, dòng, quan sát và giới hạn; các chương giữ nguyên ID để đối chiếu.

## Ảnh báo cáo cần bổ sung

[ẢNH IMG-5-24 — Báo cáo kiểm thử có provenance — CHỜ ẢNH THẬT TỪ HỆ THỐNG]
