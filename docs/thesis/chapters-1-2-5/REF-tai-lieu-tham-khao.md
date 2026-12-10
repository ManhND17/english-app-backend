# Tài liệu tham khảo và trạng thái xác minh

Ngày truy cập nguồn ngoài dự án là 02/12/2026. VERIFIED_SOURCE cho biết đã mở được trang hoặc bản ghi của nhà xuất bản/tác giả/tổ chức. TO_VERIFY giữ nguyên phần cần kiểm tra trước khi đưa vào danh mục của trường. Các phiên bản dùng trong NexLingo vẫn lấy từ manifest/lock/config của ba repository. Tài liệu web hiện tại có thể mô tả phiên bản mới hơn snapshot.

## Nguồn học thuật và phương pháp

| ID | Metadata và nội dung dùng | Trạng thái / giới hạn | Nguồn |
|---|---|---|---|
| REF-001 | Council of Europe, CEFR Companion volume, 2020. Dùng cho descriptors và bối cảnh CEFR. | VERIFIED_SOURCE qua trang CEFR Descriptors xác nhận năm 2020. Cần chọn trang của Companion volume cho trích dẫn chi tiết. | [Council of Europe](https://www.coe.int/en/web/common-european-framework-reference-languages/cefr-descriptors) |
| REF-002 | Frederick M. Lord, Applications of Item Response Theory to Practical Testing Problems. | TO_VERIFY về ấn bản, publisher, năm và trang. Search target cho IRT, không dùng metadata chưa xác nhận. | Tra thư viện trường hoặc nhà xuất bản theo tên tác giả/tựa sách. |
| REF-003 | Công trình của Bock/Mislevy về Expected a Posteriori estimation trong IRT. | TO_VERIFY về tựa bài, năm, DOI và giả định. Mã BayesCat là nguồn cho EAP đang dùng. | Search target “Bock Mislevy adaptive EAP ability estimation”. |
| REF-004 | Arpad E. Elo, The Rating of Chessplayers, Past and Present. | TO_VERIFY về edition/publisher/trang. Công thức và K giảm theo count của dự án dùng E-B-106–108. | Tra thư viện theo tựa sách và tác giả. |
| REF-005 | R. E. Kalman, A New Approach to Linear Filtering and Prediction Problems. | TO_VERIFY metadata đầy đủ. Lần mở trang ASME/bản sao UNC không thành công. Không dùng năm/DOI chưa đối chiếu để hoàn thiện citation. | Search target theo tựa bài tại ASME, Journal of Basic Engineering. |
| REF-006 | Open Spaced Repetition, The Algorithm, mục FSRS-5. | VERIFIED_SOURCE cho wiki dự án. Trang có nhiều thế hệ FSRS. Chọn mục FSRS-5 và pin revision khi lập citation, source NexLingo có 19 weights. | [Wiki thuật toán](https://github.com/open-spaced-repetition/awesome-fsrs/wiki/The-Algorithm) |
| REF-007 | Thomas L. Saaty, The Analytic Hierarchy Process. | TO_VERIFY edition, publisher, năm và RI table. CI/CR của NexLingo được xác nhận ở E-B-122, E-B-308. | Tra thư viện trường theo tựa sách/tác giả. |
| REF-008 | Patrick Lewis và cộng sự, Retrieval-Augmented Generation for Knowledge-Intensive NLP Tasks, arXiv 2005.11401, NeurIPS 2020. | VERIFIED_SOURCE. arXiv ghi bản đầu 22/05/2020 và v4 ngày 12/04/2021. Dùng cho nguyên lý RAG. | [Bài nghiên cứu](https://arxiv.org/abs/2005.11401) |
| REF-009 | PostgreSQL full-text search, hàm ts_rank trong source dự án. | TO_VERIFY tài liệu PostgreSQL đúng major version. E-B-126 là bằng chứng cách NexLingo truy vấn. | Search target “PostgreSQL 15 text search ranking ts_rank”. |
| REF-010 | G. V. Cormack, C. L. A. Clarke và Stefan Büttcher, Reciprocal Rank Fusion outperforms Condorcet and individual Rank Learning Methods. | VERIFIED_SOURCE qua PDF tác giả, có công thức RRF và k=60. Metadata proceedings/page range cần kiểm tra trước citation hoàn chỉnh. | [PDF tác giả](https://cormack.uwaterloo.ca/cormack/cormacksigir09-rrf.pdf) |
| REF-011 | NIST, Speech Recognition Scoring Toolkit (SCTK). | VERIFIED_SOURCE kho chính thức. Dùng làm ứng viên công cụ chấm transcript. Chưa chạy SCTK trong nhiệm vụ. | [SCTK](https://github.com/usnistgov/SCTK) |
| REF-012 | Microsoft Learn, Use pronunciation assessment. | VERIFIED_SOURCE. Dùng để giải thích tham số và score provider, không suy ra thuật toán nội bộ. | [Azure Speech](https://learn.microsoft.com/en-us/azure/ai-services/speech-service/how-to-pronunciation-assessment) |
| REF-013 | Robert C. Wilson, Amitai Shenhav, Mark Straccia và Jonathan D. Cohen, The Eighty Five Percent Rule for optimal learning, Nature Communications 10, 4646, 2019, DOI 10.1038/s41467-019-12552-4. | VERIFIED_SOURCE qua bản ghi nhà xuất bản. Bài xét các giả định học phân loại, hiệu quả mục tiêu 0.85 của NexLingo vẫn cần kiểm chứng. | [Nature Communications](https://www.nature.com/articles/s41467-019-12552-4) |

## Tài liệu kỹ thuật

| ID | Tài liệu và mục đích | Trạng thái / giới hạn | Nguồn |
|---|---|---|---|
| REF-101 | Spring Boot reference, ứng dụng Java và external configuration | VERIFIED_SOURCE. Trang mở là tài liệu hiện tại. Phải chọn nhánh phù hợp Boot 3.5.15 khi trích API cụ thể. | [Spring Boot](https://docs.spring.io/spring-boot/index.html) |
| REF-102 | pgvector, kiểu vector và tìm láng giềng/HNSW | VERIFIED_SOURCE. Tag/image production chưa biết. | [pgvector](https://github.com/pgvector/pgvector) |
| REF-103 | Redis, cache và messaging | TO_VERIFY tài liệu đúng phiên bản và API dùng trong RedisConfig/RedisRealtimePublisher. | Search target “Redis documentation pub sub Jedis”. |
| REF-104 | Flutter, Build and release an Android app | VERIFIED_SOURCE. SDK của dự án lấy từ .fvmrc, không lấy từ tài liệu hiện tại. | [Flutter Android release](https://docs.flutter.dev/deployment/android) |
| REF-105 | Flutter in_app_purchase package API | TO_VERIFY package documentation đúng 3.3.1. Lockfile và adapter quyết định path hoạt động. | Search target “pub.dev in_app_purchase 3.3.1”. |
| REF-106 | Google Play, Fight fraud and abuse | VERIFIED_SOURCE cho bối cảnh đối chiếu giao dịch và account. Dự án dùng Android Publisher qua GooglePlayClient. | [Google Play Billing](https://developer.android.com/google/play/billing/security) |
| REF-107 | Apple Developer, StoreKit | VERIFIED_SOURCE qua bản Markdown chính thức. Chưa có bằng chứng path Apple verification trong NexLingo. | [StoreKit](https://developer.apple.com/documentation/storekit.md) |
| REF-108 | React Quick Start | VERIFIED_SOURCE. Dùng cho component/state, version source của dự án là package.json. | [React](https://react.dev/learn) |
| REF-109 | Vite Getting Started | VERIFIED_SOURCE. Tài liệu hiện tại khác version 5.4.2 được khai báo tại Web. | [Vite](https://vite.dev/guide/) |
| REF-110 | GitHub Actions documentation | VERIFIED_SOURCE. Diễn giải workflow, không chứng minh run thành công. | [GitHub Actions](https://docs.github.com/en/actions) |
| REF-111 | Azure App Service Java deploy và Docker multi-stage build | TO_VERIFY hai tài liệu chính thức tương ứng cấu hình hiện có. | Search target “Microsoft Learn deploy Java Azure App Service GitHub Actions”, “Docker multi stage builds”. |
| REF-112 | Gemini, OpenAI và Azure OpenAI request/structured output/embedding | TO_VERIFY tài liệu theo provider/model runtime. Mã chỉ xác nhận chuỗi cấu hình và request. | Search target tại tài liệu chính thức Google AI, OpenAI và Microsoft Learn. |
| REF-113 | Firebase Messaging/Crashlytics, Cloudinary, Azure Blob, PDFBox/POI | TO_VERIFY tài liệu/version phù hợp các dependency trực tiếp đã ghi trong CH02. | Search target chính thức theo tên công nghệ và phiên bản trong E-B-202, E-M-203. |

## Nguồn triển khai của dự án

[01-evidence-index.md](01-evidence-index.md) là sổ hợp nhất đường dẫn, symbol, line span và status. Nhóm E-B-101–137 ghi lý thuyết được hiện thực, E-B-201–231 và E-M-201–222/E-W-201–210 ghi stack, E-B-301–320 ghi evaluation. Nhóm E-OPS và E-QA cung cấp cấu hình và artifact có provenance. Các bằng chứng bổ sung E-B-401–414, E-M-401–409, E-W-401–411 ghi cross-platform routes/role/API.

Khi hoàn thiện luận văn, chọn chuẩn citation của trường, pin edition/version, thêm trang cụ thể cho công thức học thuật và giữ nhãn TO_VERIFY nếu metadata còn thiếu. Mã nguồn NexLingo quyết định biến thể thực thi. Kết quả trong công trình tham khảo không được chuyển thành kết quả thực nghiệm của NexLingo.
