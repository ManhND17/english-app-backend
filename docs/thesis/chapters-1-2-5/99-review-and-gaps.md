# Rà soát liên repository và khoảng trống

Ngày rà soát: 02/12/2026. Phạm vi là bằng chứng từ working tree và artifact cục bộ; không truy cập dữ liệu production hoặc thực thi provider/store.

## Phạm vi đã kiểm tra

| Repository | Branch / revision | Phạm vi và giới hạn |
|---|---|---|
| Mobile | refactor/premium-app-performance / ec6cafbfddfcdb7ad95ccb8f4d5d95e2922ec7ed | Routes, DI, features/API, manifest/lock, Android/iOS, workflows, tests/artifacts. Có thay đổi có sẵn trong working tree, không được đồng nhất với commit thuần. |
| Backend | dat_dev / ae35c4ce89b3d952ab7fbc22ea9caec899af30ec | Controller/service/model, DB/migration, provider, CI/deploy, tests và evaluation harness. Thay đổi của nhiệm vụ chỉ là thư mục Markdown mới. |
| Web | main / ce6d99e2a594b9ff8db491ed565aae1e5f09a8f9 | React routes/pages, Admin/Teacher, API services, package/build/hosting và tìm suite test. Working tree sạch. |

Cả ba repository đã được đối chiếu. Bộ 11 tài liệu có sẵn trong docs/thesis/group-03/ được giữ nguyên. Mã nguồn được ưu tiên khi tài liệu cũ, tên controller hoặc menu gợi ý phạm vi rộng hơn implementation.

## Kết quả đối chiếu và điều chỉnh diễn giải

| Chủ đề | Kết luận từ source | Giới hạn / evidence |
|---|---|---|
| Ghi danh và membership | Mobile gửi yêu cầu; Admin duyệt qua Web/API. Tên TeacherCourseController không trao quyền ghi membership cho Teacher. | Guard method ADMIN; E-M-406, E-W-406, E-B-404 đến E-B-406 |
| Giao/chấm bài | TeacherCourse UI có assignment/activity/grading; Admin không có cùng grading UI. TeacherAssignmentController giới hạn TEACHER. | Không suy Admin kế thừa toàn bộ Teacher; E-W-402, E-W-405, E-B-409 |
| Quản trị nội dung | Hồ sơ học viên /students/{courseId}/{studentId}, tab qua query; ngân hàng câu hỏi /questions; Teacher xem Topic/IPA qua canManage=false. | Menu khác quyền server; E-W-401, E-W-410 |
| Nhận xét học viên | AI tạo draft, có fallback; chỉ bản publish được Student đọc. Reviews cần PRO_MAX trong UI được khảo sát. | Chưa đo chất lượng feedback; E-W-402, E-W-409, E-B-137, E-B-410, E-QA-020 |
| Android / Apple | Android Google Billing adapter → Backend verify → Google API → entitlement/acknowledge có mã. StoreKit bắc cầu chưa chứng minh Apple purchase/server verification. | CONFIG_DEPENDENT cho Android; NOT_FOUND/NOT_VERIFIED cho chuỗi Apple trong scope; E-M-219, E-M-407, E-B-230, E-B-411, E-B-412 |
| CEFR và điểm | Band EAP tạm khác band posterior mass cuối; position 0–100 khác mastery xác suất theo anchor. | Không gọi điểm thang nội bộ là CEFR chuẩn; E-B-101 đến E-B-104, E-B-108 |
| Kalman | Prior mới vẫn được update ở quan sát đầu; có dò Q trong evaluation. | Không khẳng định tự học Q hoặc tự áp vào runtime; E-B-109, E-B-110, E-B-305 |
| Recommendation | Mastery default 50 được đổi thành need 0.5; hard-priority có thể vượt budget/cap. | Không gọi density là accuracy hoặc hứa mọi plan nằm trong budget; E-B-118 đến E-B-120 |
| FSRS | Biến thể 19 weights/FSRS-5, đầy đủ nhánh short-term/forget/recall và quy tắc WordMemory riêng. | Không thay bằng công thức FSRS mới nhất trên web; E-B-111 đến E-B-115, REF-006 |
| RAG | Có hybrid retrieval/RRF/ACL/verifier, 68 câu chính + 8 security và nhãn/rubric synthetic. | Chưa có report metric, gold chủ yếu type/key, nhãn một tác giả; E-B-123 đến E-B-130, E-B-311 đến E-B-319 |
| Harness Tutor | M1–M6 có 432 tổ hợp dự kiến nếu chọn toàn bộ; runner chưa có split filter. | Không giả định limit chọn TUNING, không ghi 432 là số lượt đã chạy; E-B-311 đến E-B-313 |
| Đánh giá mô hình | Elo/Kalman replay theo thời gian, CAT có seed và fallback ngân hàng synthetic, AHP trả config đề xuất. | Tuning trên cùng phần báo cáo gây thiên lệch; AHP không tự lưu; E-B-301 đến E-B-310 |
| Speech | Provider nhận dạng/chấm âm; dự án tính WPM, RMS pause, autocorrelation pitch, semitone và điểm goal từ checklist/evidence. | Không gọi Azure/LLM là model nhóm tự train; E-B-131 đến E-B-135 |
| Deploy | Backend test gate → Azure; Android closed testing upload draft, production gate chưa publish; Web có SPA rewrite. | Chưa có run/deploy/store proof; E-OPS-004 đến E-OPS-011 |
| Database/version | Compose pg15, CI pg17; Maven wrapper và Docker build cũng khác phiên bản. Web dùng semver constraints, không có lockfile root. | Không gộp các cấu hình thành một production version; E-B-204 đến E-B-207, E-W-201 |

## Kiểm thử và giới hạn kết luận

Inventory đọc lại có 281 file Mobile *_test.dart, 283 Backend *Test.java (27 *IntegrationTest.java). Không tìm được test script/suite Web trong phạm vi kiểm tra; build/lint không phải test chức năng. Chi tiết lệnh kiểm kê và suite tại [CH05-03](CH05-03-kiem-thu-he-thong.md).

Artifact Mobile ngày 19/11/2026 có 3.702 testDone: 3.308 hidden=false, 394 hidden=true; tất cả success, skipped=false, done.success=true sau 384.612 ms. Báo cáo provenance ghi Flutter 3.44.2 / Dart 3.12.2, Windows; HEAD khởi đầu 806fbfe8144d9b3eefefed42c27550f23b99a164 kèm sửa cục bộ trước chạy. Sau đó có sửa assertion OTP chưa chạy lại full suite. Không gán kết quả này cho revision hiện tại hoặc CI. E-QA-001 đến E-QA-003.

Log +486 khác thiếu command/SHA/SDK đầy đủ, chỉ là quan sát tổng hợp, không cộng vào 3.308. Backend chưa có Surefire report của snapshot, Web chưa có report test. Không chạy lại tests trong nhiệm vụ vì chưa xác lập checkout/cache/DB cô lập và provider mock đầy đủ. Tất cả 30 ca trong ma trận giữ NOT_RUN; đọc assertion chỉ xác lập expected behavior. E-QA-005, E-QA-006, E-QA-022, E-QA-027, E-B-312.

## Khoảng trống cần chủ dự án xử lý

| Ưu tiên | Bằng chứng còn thiếu | Tác động / hành động cụ thể |
|---|---|---|
| Cao | Deployment/CI/store artifact gắn revision | Bổ sung run conclusion, SHA, timestamp, artifact và health an toàn; IMG-5-21 đến IMG-5-24. Không ghi đã live/published khi thiếu. |
| Cao | CAT/learner/review/recommendation metrics | Chạy protocol P1–P3/P6 trên DB thử, ghi seed/config/bank/sample/split; MET-001 đến MET-009, MET-014. Không khẳng định learning gain nhân quả. |
| Cao | Kết quả RAG và nhãn độc lập | Giữ TEST kín, dùng gold/rubric có sẵn nhưng bổ sung hai rater độc lập, export run-info/results/grade; MET-010 đến MET-012. |
| Cao | Speech corpus và chuyên gia | Thu mẫu được phép, chép lời/chấm mù, lưu provider/version và ranh giới latency; MET-013. |
| Cao | Apple end-to-end verification | Cần transaction/receipt/server/API và test sandbox nếu thực sự có implementation; hiện giữ NOT_FOUND/NOT_VERIFIED, không suy từ plugin. |
| Trung bình | Roadmap và feedback validation | Kiểm constraints/human rubric, phân biệt AI/fallback và draft/publish; MET-015, MET-016 theo P7. |
| Trung bình | Test hiện tại của ba repo | Owner chạy isolated với dependencies sẵn, lưu SHA + diff, SDK/DB, command, counts, duration; bổ sung ca thủ công Admin/Teacher/Mobile. |
| Trung bình | Ảnh chức năng | 30 ID TO_CAPTURE trong checklist; ưu tiên adaptive, RAG, speaking, enrollment, Teacher grading và Android test store. |
| Trung bình | Host, DB production, TLS, backup/rollback, observability | Bổ sung thông tin được phép công bố; ghi riêng pg15 local / pg17 CI, model effective và overrides. |
| Thấp | Metadata tài liệu tham khảo | Giữ VERIFIED_SOURCE/TO_VERIFY rõ ràng, hoàn thiện edition/page/DOI ở nguồn gốc trước bản luận văn cuối. |

## Kiểm tra tính nhất quán của gói

- Bộ đầu ra gồm 12 file bắt buộc, một registry 200 entry và một checklist 30 ID ảnh.
- Bằng chứng dùng path/symbol/dòng và revision caveat; không coi test source hoặc deployment config là kết quả chạy.
- Web Admin/Teacher, Android/Apple và các nhánh cấu hình được phân biệt xuyên chương.
- Công thức, pseudocode và ví dụ synthetic được kiểm số học; không biến ví dụ thành số đo người học.
- MET-001 đến MET-016 đều TO_MEASURE. IMG-5-01 đến IMG-5-30 đều TO_CAPTURE.
- Link nội bộ, ID và source path/line span được rà soát; không đưa giá trị credential hoặc dữ liệu cá nhân vào hồ sơ.
- Chỉ tạo Markdown ở thư mục đích; không sửa source, test, config, schema, CI, dependency hoặc tài liệu group-03.

## Biên bản kiểm tra tài liệu

Kiểm tra cục bộ ngày 02/12/2026 đọc lại file UTF-8 trên đĩa, không chạy ứng dụng hoặc test suite. Kết quả: 12 file bắt buộc; 200 entry (128 Backend, 44 Mobile, 28 Web) trỏ tới 169 file nguồn/artifact; không thiếu source path hoặc khoảng dòng vượt file. Các entry nhiều file được đối chiếu khoảng dòng theo tên file.

42 link nội bộ hợp lệ; không trùng/thiếu ID evidence, reference hoặc metric; 30 placeholder ảnh khớp 30 ID checklist; 16 metric và 30 test case. Cấu trúc cột bảng nhất quán, không có ký tự lỗi giải mã UTF-8; quét các mẫu credential phổ biến không phát hiện giá trị bí mật. Các phép tính synthetic EAP hai điểm, RRF, FSRS recall, need/density và Kalman prior được tính lại bằng script số học cục bộ; đây không phải thực nghiệm sản phẩm.

Git status cuối: Backend chỉ có thư mục docs/thesis/chapters-1-2-5/ mới; Web sạch; Mobile giữ 58 mục tracked thay đổi và 4 mục untracked đã có trong snapshot. Không tạo commit, chạy CI, deploy, publish hoặc mua hàng. Bộ group-03 vẫn đủ 11 file và không được chỉnh sửa trong nhiệm vụ này.

Gói hoàn chỉnh ở mức bàn giao bằng chứng. Những trạng thái TO_MEASURE, TO_CAPTURE, NOT_FOUND và NOT_VERIFIED là giới hạn được giữ lại có chủ đích, không phải kết quả thực nghiệm hoặc phát hành đã hoàn thành.
