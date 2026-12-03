# Gói bằng chứng Chương 1, 2 và 5

## Mục đích

Thư mục này tập hợp bằng chứng kỹ thuật và học thuật có thể truy nguyên từ mã nguồn NexLingo. Nội dung phục vụ việc viết ba chương của luận văn về hệ thống học tiếng Anh tích hợp AI. Mỗi kết luận cần đọc cùng ID bằng chứng trong [01-evidence-index.md](01-evidence-index.md). Các giá trị chưa có bản chạy, báo cáo hoặc ảnh thật được đánh dấu NOT_VERIFIED, NOT_FOUND, TO_MEASURE hoặc TO_CAPTURE.

Gói này ghi nhận hiện trạng mã nguồn tại thời điểm khảo sát. Cấu hình triển khai chỉ chứng minh pipeline được khai báo. Một test case trong source chỉ chứng minh test tồn tại. Không xem các dấu hiệu này là kết quả chạy thành công.

## Snapshot ba repository

| Thành phần | Root | Branch | HEAD | Working tree khi khảo sát |
|---|---|---|---|---|
| Mobile | D:/Flutter_Projects/nexlingo | refactor/premium-app-performance | ec6cafbfddfcdb7ad95ccb8f4d5d95e2922ec7ed | Có nhiều thay đổi tracked và tệp mới có sẵn. Không checkout hoặc reset. |
| Backend | D:/Flutter_Projects/english-app-backend | dat_dev | ae35c4ce89b3d952ab7fbc22ea9caec899af30ec | Chỉ thư mục tài liệu bàn giao mới được tạo trong đợt này. |
| Web Admin/Teacher | D:/Flutter_Projects/english-app-frontend | main | ce6d99e2a594b9ff8db491ed565aae1e5f09a8f9 | Cây làm việc sạch khi khảo sát. |

Ngày khảo sát và rà soát: 02/12/2026 (Asia/Bangkok). Các đường dẫn root cùng nằm dưới D:/Flutter_Projects. Dòng mã Mobile phản ánh working tree hiện tại, không chỉ nội dung commit; các sửa đổi có sẵn ở route/UI/test được giữ nguyên. Những thay đổi có sẵn ở Mobile được giữ nguyên. Không có source code, test, schema, dependency hoặc configuration ứng dụng nào được sửa cho gói này.

## Mức hoàn thành và số lượng

| Nhóm | Số lượng / trạng thái |
|---|---|
| Tài liệu bắt buộc | 12/12 file Markdown, kể cả README này |
| Bằng chứng | 200 ID: Backend 128, Mobile 44, Web 28 |
| Trạng thái evidence | 197 entry tĩnh CONFIRMED_CODE (31 có thêm CONFIG_DEPENDENT), 3 entry OBSERVED_RUNTIME lịch sử; hai entry cùng một lượt Flutter |
| Ma trận chức năng | 24 nhóm xuyên Mobile, Backend, Web |
| Ca kiểm thử luận văn | 30 ca, tất cả NOT_RUN trong đợt thu thập; tách khỏi kết quả log lịch sử |
| Thực nghiệm cần đo | MET-001 đến MET-016, tất cả TO_MEASURE |
| Ảnh cần bổ sung | IMG-5-01 đến IMG-5-30, tất cả TO_CAPTURE |

Các số đếm không phải tỷ lệ hoàn thiện sản phẩm, test coverage hoặc số ca đã PASS. Ảnh và kết quả thực nghiệm còn thiếu được bàn giao bằng protocol và checklist.

## Cách đọc

Trình tự sử dụng phù hợp là đọc ma trận chức năng, tra evidence index, sau đó đọc chương tương ứng. Dùng ký hiệu CONFIRMED_CODE cho hành vi có mã thực thi, CONFIG_DEPENDENT cho tích hợp cần cấu hình, OBSERVED_RUNTIME cho kết quả có provenance chạy thật, NOT_VERIFIED khi chưa có bằng chứng chạy, TO_MEASURE cho metric cần đo và TO_CAPTURE cho ảnh cần chụp.

CH01 trả lời cơ chế lý thuyết, thuật toán, công thức, pseudocode và giới hạn. CH02 trả lời công nghệ, phiên bản, tích hợp và trách nhiệm của Mobile, Backend và Web. Nhóm CH05 trả lời đường build/deploy, kết quả chức năng, kiểm thử và đánh giá AI. Không gộp một model provider vào model do nhóm tự huấn luyện. Nếu không tìm thấy mã train/fine-tune trong phạm vi, giữ kết luận đó cùng phạm vi tìm kiếm.

## Điều hướng tài liệu

| File | Nội dung |
|---|---|
| [01-evidence-index.md](01-evidence-index.md) | Sổ bằng chứng hợp nhất theo repository, file, symbol, dòng, quan sát và giới hạn. |
| [02-system-feature-inventory.md](02-system-feature-inventory.md) | Ma trận tính năng xuyên Mobile, Backend và Web, vai trò và mức triển khai. |
| [CH01-co-so-ly-thuyet.md](CH01-co-so-ly-thuyet.md) | CEFR, placement, adaptive learning, roadmap, spaced repetition, recommendation, AI, RAG, Speech và công thức có mã nguồn. |
| [CH02-nen-tang-ky-thuat-cong-nghe.md](CH02-nen-tang-ky-thuat-cong-nghe.md) | Stack, phiên bản, cấu hình, tích hợp, môi trường và giới hạn tái lập. |
| [CH05-01-trien-khai-he-thong.md](CH05-01-trien-khai-he-thong.md) | Build, release, CI/CD, Docker, migration, runtime và trạng thái deploy. |
| [CH05-02-ket-qua-xay-dung-chuc-nang.md](CH05-02-ket-qua-xay-dung-chuc-nang.md) | Kết quả chức năng theo actor, platform, route và placeholder ảnh. |
| [CH05-03-kiem-thu-he-thong.md](CH05-03-kiem-thu-he-thong.md) | Inventory test, test case, run evidence và các ca chưa chạy. |
| [CH05-04-thuc-nghiem-danh-gia-AI.md](CH05-04-thuc-nghiem-danh-gia-AI.md) | Đánh giá thuật toán/AI, metric thực có, protocol và TO_MEASURE. |
| [CH05-05-danh-muc-anh-can-bo-sung.md](CH05-05-danh-muc-anh-can-bo-sung.md) | Checklist ảnh duy nhất, ID IMG, route, điều kiện, nội dung cần hiển thị và vị trí Chương 5. |
| [REF-tai-lieu-tham-khao.md](REF-tai-lieu-tham-khao.md) | Nguồn học thuật và tài liệu chính thức cần kiểm tra metadata hoặc URL. |
| [99-review-and-gaps.md](99-review-and-gaps.md) | Audit chéo, mâu thuẫn, khoảng trống và việc chủ dự án cần bổ sung. |

## Các phát hiện có giá trị cao

- Backend hiện thực CAT Bayesian 1PL/EAP, Elo, Kalman, FSRS-5, luật roadmap, recommendation theo utility/ngân sách và AHP. Công cụ đánh giá có mô phỏng CAT, replay và dò lưới Elo/Kalman; chưa có kết quả đo để khẳng định hiệu quả học tập. E-B-101 đến E-B-122, E-B-301 đến E-B-310.
- Tutor có pipeline trích xuất tài liệu, chunk, embedding, PostgreSQL vector, truy hồi vector/từ khóa và kiểm chứng citation. Cấu hình Tutor mặc định đang tắt trong application config. Đã có bộ câu synthetic, gold nguồn và rubric trong repository; chưa có kết quả chạy hay tập chuyên gia độc lập chứng minh chất lượng RAG. E-B-311 đến E-B-319.
- Speaking tách chuyển giọng thành chữ, tạo phản hồi và tổng hợp giọng. Azure và Gemini/OpenAI được chọn theo cấu hình. Phoneme/IPA score do dịch vụ Azure trả về cần được phân biệt với phép tính do NexLingo tự viết. E-B-131 đến E-B-135, E-B-220 đến E-B-223.
- Mobile Android có adapter Google Play Billing và Backend có đường đối chiếu purchase token. Chuỗi mua/xác minh Apple In-App Purchase chưa được xác minh trong phạm vi khảo sát. E-M-219, E-M-220, E-M-407, E-B-411, E-B-412.
- Backend có workflow CI/CD, Docker, Flyway, health/metrics, Azure Web App và Firebase/Cloudinary/Azure Blob integration. Chưa có bằng chứng độc lập về lần deploy thành công, thông số host hoặc store publication. E-B-208, E-B-227 đến E-B-231, E-OPS-004, E-OPS-005.
- Web có hai tập menu Admin và Giáo viên, API refresh token, WebSocket chat và polling fallback. Root Web không có lockfile được kiểm tra, nên dependency tree chính xác chưa xác định. E-W-201, E-W-204, E-W-208, E-W-209, E-W-401.

## Trạng thái kiểm thử và đánh giá

Các bảng trong CH05 giữ tách biệt test source với test run. Những file test, assertions, fixture hoặc workflow được ghi là CONFIRMED_CODE. Chỉ một log/report có revision, environment, command, counts và provenance mới được ghi là OBSERVED_RUNTIME. Chưa có số liệu accuracy, latency percentile, learning gain hoặc store approval được đưa vào tài liệu nếu thiếu measurement artifact.

Artifact Mobile ngày 19/11/2026 ghi 3.308 ca hidden=false thành công, 0 lỗi/bỏ qua; 394 testDone ẩn phục vụ tải suite được đếm riêng. Tổng done ở 384.612 ms. Đây là lượt cục bộ trên revision lịch sử kèm sửa đổi, không phải kết quả chạy lại ở ba SHA trên. Không chạy test, provider trả phí, pipeline, deployment hoặc giao dịch store trong nhiệm vụ này. E-QA-001, E-QA-002, E-QA-003.

## Dàn ý chuyển thành luận văn

- Chương 1: CEFR/placement → CAT/EAP → learner model Elo/Kalman/FSRS → roadmap/recommendation → RAG/Speech → giới hạn và phương pháp đánh giá.
- Chương 2: kiến trúc ba thành phần → Backend/data/security/realtime → Mobile → Web theo role → AI/media/store integrations → phiên bản và cấu hình.
- Chương 5: deployment được cấu hình và evidence thực → kết quả chức năng kèm ảnh → kiểm thử với provenance → thực nghiệm/metric → hạn chế và việc cần bổ sung.

## Cách hoàn thiện bàn giao

Chủ dự án cần bổ sung các ảnh có ID trong checklist, ghi lại command và môi trường khi chạy test an toàn, chụp report kết quả, điền thông số deploy đã được phép công bố, và chạy protocol trong CH05-04 trên dữ liệu synthetic hoặc anonymized. Mọi số liệu mới phải cập nhật cả evidence index và bảng metric tương ứng.
