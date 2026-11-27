# Kế hoạch thực hiện: Gia sư AI (chatbox)

| | |
|---|---|
| Phiên bản | 0.5 (chốt DB production là Supabase; chốt bỏ tool calling ở bản đầu; TK đã lên v0.3) |
| Ngày | 25/11/2026 |
| Đặc tả | [ai_tutor_spec.md](ai_tutor_spec.md) (ĐT) |
| Thiết kế | [ai_tutor_design.md](ai_tutor_design.md) (TK) |
| Thay cho | `english-app-backend/docs/ai_tutor/ai_tutor_plan.md` v0.3 |
| Nhóm | 3 người, 8 ngày làm việc (đề xuất 26/11 → 07/12/2026) |

---

## 1. Thay đổi chính so với v0.3

| # | Thay đổi | Lý do (chi tiết ở mục 2) |
|---|---|---|
| C1 | Migration là `V137__ai_tutor.sql`, không phải `V127` | Repo đã tới `V136` |
| C2 | Bỏ giả định G2 (Spring AI `ChatClient`). `TutorLlmClient` gọi REST Gemini trực tiếp theo mẫu `SpeakingAiClient` (đã có `streamGenerateContent?alt=sse`, `thinkingLevel`) | Không chỗ nào trong code dùng `ChatClient`; starter OpenAI chỉ có khóa giả. Đỡ một ngày thử và tránh lỗi khi gọi công cụ nhiều vòng qua tầng tương thích OpenAI |
| C3 | **Đã chốt 25/11:** bản đầu không dùng tool calling; với học viên, nạp sẵn "ảnh chụp dữ liệu học" (~600 token) vào prompt; công cụ chuyển sang mục mở rộng | Mỗi vòng gọi công cụ là một lượt gọi Gemini không stream trước chữ đầu tiên, khó đạt mục tiêu < 3 giây (ĐT §10.2) |
| C4 | Thêm việc hạ tầng: image pgvector local, bật extension trên Supabase (schema `extensions`), DB test tích hợp có pgvector | `docker-compose` dùng `postgres:15-alpine` (không có pgvector); DB test tích hợp cổng 55440 cũng cần pgvector |
| C5 | Client **phải** sắp `tutor.delta` theo `seq` và bỏ mọi delta đến sau `tutor.done` | Kênh realtime hiện tại không giữ thứ tự sự kiện (mục 2, dòng R1) |
| C6 | `tutor.enabled` mặc định `false` ở production tới khi qua kiểm thử staging | Push `main` là deploy thẳng lên Azure; migration lỗi extension sẽ làm app không khởi động |
| C7 | Migration chỉ merge **một lần**, sau khi schema chốt ở cuối ngày 2 | Quy ước repo: không sửa migration đã merge |

---

## 2. Đối chiếu thiết kế với mã nguồn

### 2.1 Khớp, dùng được ngay

| Thứ TK cần | Có trong code |
|---|---|
| Kênh realtime | `realtime/RealtimePublisher.sendToUser(userId, type, data)` → Redis `realtime:events` → `RedisRealtimeSubscriber` → mọi phiên WebSocket của người dùng |
| Quyền khóa học | `CourseAccessService` (`seesEveryCourse`, `requireActiveStudent`, `requireCourseViewer`); `CourseStudent.status` (`CourseStudentStatus.ACTIVE`); `Course.teacher` (một giáo viên mỗi khóa học) |
| Lấy bytes tài liệu khóa học | `TeachingMaterialService.getMaterialContent(actorId, courseId, materialId)` (có xử lý link Cloudinary có ký) |
| Nguồn kho học liệu | `GrammarPoint` (`code`, `isActive`, `contentScope`, `summaryVi`), `SkillExercise` (`status`, `contentScope`, `grammarPoint`), `SkillExerciseItem` (`prompt`, `options`, `expectedAnswer`, `explanationVi`), `Vocabulary` (`status`, `nuanceNote`, JSON ví dụ, collocation) |
| Dữ liệu học viên | `LearnerProfile`, `LearnerSkillState`, `SkillExerciseAttemptAnswer.correct`, `StudentVocabularyProgress` (`status`, `nextReviewAt`, `incorrectCount`), `TodayPlanItem` (có sẵn `navigation` JSON, dùng cho hành động gợi ý) |
| Hạ tầng khác | ShedLock (`@SchedulerLock`), `FileContentValidator`, `AccountDataPurgeService` (danh sách SQL), Cloudinary `uploadWithMetadata`, giới hạn multipart 10 MB |
| Mã lỗi | Dải 9500–9511 còn trống (9600+ đã dùng cho ôn từ vựng) |

### 2.2 Không khớp hoặc thiếu, phải xử lý

| # | Chỗ | Thực tế | Việc phải làm |
|---|---|---|---|
| R1 | Thứ tự sự kiện realtime (TK §4.3) | `RedisConfig` tạo `RedisMessageListenerContainer` không đặt executor, nên mỗi tin Redis được xử lý trên một thread riêng: `tutor.delta` có thể đến sai thứ tự, `tutor.done` có thể đến trước delta cuối | Client: giữ bộ đệm theo `seq`, sau `tutor.done` bỏ mọi delta của tin đó. Không sửa code realtime (ảnh hưởng chat). Đo ở ngày 2 |
| R2 | Gửi WebSocket đồng bộ | `session.sendMessage` trong `synchronized(session)`, một client chậm giữ thread lâu | Chấp nhận cho bản này (chat cũng vậy); đo khi chạy 20 người ở ngày 7 |
| R3 | Gọi Gemini (TK G2) | Chỉ có REST trực tiếp: `AiTextService` (JSON, timeout 60 giây), `SpeakingAiClient` (stream SSE, `thinkingLevel`, tự lùi khi bị từ chối) | Viết `TutorLlmClient` theo mẫu `SpeakingAiClient`; đọc `usageMetadata` ở chunk cuối để lấy token |
| R4 | Embedding (TK G3) | `gemini-embedding-001` mặc định trả 3.072 chiều | Gửi `outputDimensionality: 768`; `taskType` = `RETRIEVAL_DOCUMENT` khi nạp, `RETRIEVAL_QUERY` khi hỏi; nhúng theo lô qua `batchEmbedContents` |
| R5 | `tsv` dùng `unaccent` (TK §1.2) | `unaccent()` không phải hàm `IMMUTABLE`, không dùng được trong cột generated hay index biểu thức | Migration tạo hàm bọc `tutor_unaccent(text)` đánh dấu `IMMUTABLE`, gọi `extensions.unaccent('extensions.unaccent', $1)` (Supabase để extension ở schema `extensions`, xem R19) |
| R6 | HNSW + điều kiện lọc (TK §3.3) | pgvector lọc **sau** khi quét HNSW: lọc hẹp (một tài liệu, một hội thoại) có thể trả ít hơn số đoạn cần | Phạm vi một tài liệu hoặc hội thoại (≤ ~150 đoạn): tìm chính xác, không dùng index. Phạm vi chung: `SET LOCAL hnsw.iterative_scan = relaxed_order` (cần pgvector ≥ 0.8) hoặc tăng `hnsw.ef_search` |
| R7 | Kiểu `vector` với JPA | `ddl-auto: validate`; Hibernate không biết `vector` nếu không thêm `hibernate-vector` | `kb_chunk` đọc/ghi bằng `JdbcTemplate` (không có entity); các bảng còn lại dùng JPA |
| R8 | Khóa ngoại vòng | `kb_document.conversation_id` → `ai_conversation`, `ai_conversation.document_id` → `kb_document` | Tạo bảng trước, thêm hai FK bằng `ALTER TABLE` sau |
| R9 | `kb_document.owner_id NOT NULL` | Xóa tài khoản giáo viên sẽ vướng FK của tài liệu khóa học đã đọc | `owner_id` cho phép NULL, `ON DELETE SET NULL`; `kb_document.course_id` `ON DELETE CASCADE` |
| R10 | Sự kiện tài liệu khóa học (TK §2.2) | `TeachingMaterialService` chưa phát sự kiện nào | Thêm `TeachingMaterialChangedEvent` ở `uploadAndCreateMaterial`, `replaceMaterialFile`, `deleteMaterial` |
| R11 | Loại tài liệu | `FileType` có cả `MP4`, `MP3`, `OTHER` | Các loại này trả `aiStatus = UNSUPPORTED` |
| R12 | Virtual thread | `spring.threads.virtual.enabled` chưa bật | Dùng `Executors.newVirtualThreadPerTaskExecutor()` riêng cho module. `SecurityContext` không đi theo sang thread mới: truyền `TutorContext(userId, role, cefr)` tường minh |
| R13 | Hạn mức AI có sẵn | `@RateLimitedAi` + `AiPlanLimits` chặn theo gói | **Không** gắn lên endpoint `/tutor/**` (ĐT D2, D3) |
| R14 | `Semaphore` "toàn hệ thống" (ĐT §6) | `Semaphore` chỉ có hiệu lực trong một instance | Đúng khi App Service chạy 1 instance; ghi rõ trong TK. Nhiều instance thì chuyển sang bộ đếm Redis |
| R15 | Test tích hợp | Đã có 22 test Postgres trong `src/test/.../integration/`, chỉ chạy khi đặt `ONBOARDING_TEST_JDBC_URL=jdbc:postgresql://127.0.0.1:55440/postgres` (`@EnabledIfEnvironmentVariable`), bị bỏ qua trên CI | Test gia sư AI theo đúng mẫu này (`TutorRetrievalPostgresIntegrationTest`…); DB cổng 55440 dùng image pgvector. Không thêm Testcontainers. Vì CI bỏ qua, người làm D4, D6 phải chạy tay và dán kết quả vào PR |
| R16 | Web | `realtimeService.ts` chỉ phát sự kiện `chat.*`; chưa có thư viện hiển thị markdown (chỉ `katex`) | Thêm nhánh `tutor.*` vào `realtimeService`; hiển thị markdown an toàn (`react-markdown`, không bật HTML thô) |
| R17 | Changelog mobile | Quy ước repo: mọi thay đổi API mobile dùng phải có `docs/mobile/changelog/mobile_changes_<date>.md` | Ghi changelog cho API `/tutor/**`, sự kiện `tutor.*`, trường `aiStatus` mới |
| R18 | Tên bảng khóa học | Entity `Course` map vào bảng `courses` (V137 tạo FK khi bảng còn tên `classes`, `V142` đã đổi tên) | FK `course_id` trỏ `courses(id)` |
| R19 | Extension trên Supabase | Supabase cài extension vào schema `extensions`; `search_path` mặc định của role `postgres` có `extensions` | Migration dùng `CREATE EXTENSION IF NOT EXISTS vector WITH SCHEMA extensions` (tương tự `unaccent`); gọi hàm/kiểu có ghi rõ schema ở chỗ quan trọng (`extensions.vector(768)`, `extensions.unaccent`) để không phụ thuộc `search_path` của kết nối pool |
| R20 | Pool kết nối Supabase | Nếu `DB_URL` đi qua pooler chế độ transaction (cổng 6543), lệnh `SET` cấp phiên không giữ được giữa các câu lệnh | Chỉ dùng `SET LOCAL` bên trong transaction của truy vấn tìm kiếm (R6) |
| R21 | Dung lượng Supabase | Gói Free giới hạn 500 MB toàn DB. Mỗi đoạn kho học liệu ~7–8 KB (vector 3 KB + index HNSW ~3 KB + nội dung + `tsv`), đoạn tài liệu ~11 KB | Đo dung lượng hiện tại ở B1. Còn ít chỗ: dùng `halfvec(768)` (pgvector ≥ 0.7) giảm một nửa phần vector, và không lưu `extracted_text` cho file đính kèm (đọc lại từ Cloudinary khi tóm tắt) |

### 2.3 Sửa TK (đã áp dụng vào TK v0.3 ngày 25/11/2026)

| Mục TK | Sửa |
|---|---|
| §0 | Bỏ G2; G1 viết lại cho Supabase (schema `extensions`, pgvector ≥ 0.8, dung lượng) |
| §1 | `V137`; hàm `tutor_unaccent`; `owner_id` nullable; FK vòng thêm sau; FK khóa học trỏ `courses`; `kb_chunk` không có entity JPA |
| §3.3 | Tìm chính xác khi phạm vi là một tài liệu/hội thoại; `iterative_scan` cho phạm vi chung |
| §4.1, §4.5 | `TutorLlmClient` gọi REST trực tiếp; thay `TutorToolRegistry` bằng `LearnerSnapshotService` (học viên); công cụ là mục mở rộng |
| §4.3, §5.2 | Ghi rõ: sự kiện có thể đến sai thứ tự; client sắp theo `seq`, `tutor.done` là bản chốt |
| §6 | `tutor.enabled` lấy từ `TUTOR_ENABLED`, mặc định `false` ở production; thêm `tutor.answer-thinking-level` (mặc định `minimal`) |

---

## 3. Luồng trả lời sau khi đổi (C2, C3)

| Bước | Việc | Thời gian ước tính |
|---|---|---|
| 1 | Kiểm quyền, `TutorGuard`, lưu 2 tin, trả 202 | < 100 ms |
| 2 | Song song: nhúng câu hỏi + (học viên) đọc ảnh chụp dữ liệu học, cache Redis 5 phút theo người dùng | ~300 ms |
| 3 | Truy vấn lai một lần (CTE vector + từ khóa + RRF + mở rộng `kb_relation`) | < 100 ms |
| 4 | Gọi `streamGenerateContent` với `thinkingLevel = minimal` | Chữ đầu tiên ~1–1,5 giây |
| | **Tổng tới chữ đầu tiên** | **~1,5–2 giây**, còn dư so với 3 giây |

**Ảnh chụp dữ liệu học** (`LearnerSnapshotService`, chỉ học viên, đọc qua `LearnerDataPort`): CEFR và `overallMastery`; 3 kỹ năng yếu nhất; tỉ lệ sai theo điểm ngữ pháp 30 ngày; 5 câu sai gần nhất (đề rút gọn, câu trả lời, đáp án đúng, `grammarCode`); số từ theo trạng thái, số từ đến hạn ôn, 5 từ `incorrectCount` cao nhất; các mục `TodayPlanItem` hôm nay. Đặt trong khối `DỮ LIỆU HỌC CỦA BẠN` của prompt, không có `userId`. Giáo viên, quản trị không có khối này (ĐT D4).

**Khi nào cần công cụ (mở rộng, sau mốc 2):** câu hỏi cần dữ liệu ngoài ảnh chụp, ví dụ lỗi theo một điểm ngữ pháp cũ hơn 30 ngày. Khi đó thêm vòng gọi công cụ native Gemini (`functionDeclarations`), gửi lại nguyên `content` của mô hình (giữ `thoughtSignature`).

---

## 4. Ước lượng

| Hạng mục | Ngày công | Ghi chú |
|---|---|---|
| Hạ tầng: image pgvector, bật extension production, `V137`, PDFBox/POI, DB test pgvector, `TutorProperties`, `ErrorCode` | 1,25 | Thêm 0,5 so với v0.3 (R4, R5, R15) |
| Nạp kho học liệu (`KnowledgeIndexer`, `EmbeddingClient`) | 1,25 | |
| Tìm kiếm lai có lọc quyền + `kb_relation` | 1,5 | |
| API hội thoại, `TutorGuard`, idempotency, dừng | 1 | |
| `TutorLlmClient` (REST stream) + `TutorOrchestrator` + `TutorStreamPublisher` | 2 | |
| Prompt theo vai trò, ảnh chụp dữ liệu học, verifier, tóm tắt hội thoại dài | 1,5 | Giảm 0,5 do bỏ tool calling |
| Tài liệu khóa học: sự kiện, tách chữ, chia đoạn, `aiStatus`, job quét | 1,5 | |
| Tóm tắt tài liệu: toàn văn, map-reduce, lưu bản tóm tắt | 1 | |
| File đính kèm | 0,75 | |
| Flutter | 3 | |
| Web: trang `/tutor`, nút "Hỏi AI", khối thống kê, `tutor.*` trong `realtimeService`, markdown | 1,5 | Thêm 0,25 (R16) |
| Bộ đánh giá + tinh chỉnh | 1,5 | |
| Kiểm thử tích hợp, staging, demo | 2 | |
| Changelog mobile, `ai_tutor_mobile_guide.md` | 0,25 | Mới (R17) |
| **Tổng** | **20** | 3 người × 8 ngày = 24, dư 4 ngày công |

---

## 5. Chia việc

| Người | Vai trò | Phụ trách | Ngày công |
|---|---|---|---|
| Người 1 | Backend AI | `TutorLlmClient`, `EmbeddingClient`, `TutorOrchestrator`, `TutorStreamPublisher`, prompt, `LearnerSnapshotService`, verifier, `DocumentSummarizer`, tóm tắt hội thoại; nửa bộ đánh giá | ~6,25 |
| Người 2 | Backend dữ liệu | Hạ tầng, migration, `KnowledgeIndexer`, `KnowledgeRetriever`, API hội thoại, `TutorGuard`, `DocumentProcessor`, sự kiện tài liệu khóa học, file đính kèm, dọn dữ liệu, thống kê, changelog | ~7 |
| Người 3 | Flutter + Web | Chatbox Flutter, trang `/tutor` web, nút "Hỏi AI", khối thống kê; nửa bộ đánh giá; kịch bản demo | ~4,75 |

Ngày 7–8 cả nhóm kiểm thử và demo. Người 3 nhẹ hơn để đỡ phần web khi Flutter trễ, và nhận bộ đánh giá sớm.

---

## 6. Việc phải xong trước hoặc trong ngày 1 (chặn cả nhóm)

| # | Việc | Người | Cách kiểm | Nếu không được |
|---|---|---|---|---|
| B1 | Kiểm Supabase production: chạy câu SQL ở mục 6.1 trong SQL Editor; nếu `vector`/`unaccent` chưa cài thì bật ở Database → Extensions (schema `extensions`). Ghi lại phiên bản Postgres, pgvector, gói Supabase, dung lượng còn trống, kiểu kết nối trong `DB_URL` (trực tiếp hay pooler 6543) | 2 + người giữ tài khoản Supabase | Có cả hai extension; pgvector ≥ 0.8; đủ dung lượng (R21) | pgvector < 0.8: bỏ `iterative_scan`, tăng `hnsw.ef_search` lên 100 và lấy dư đoạn rồi lọc. Thiếu dung lượng: `halfvec` (R21) hoặc nâng gói |
| B2 | Đổi `docker-compose.yml` sang image pgvector **cùng bản Postgres với Supabase** (ví dụ `pgvector/pgvector:pg15` hoặc `pg17`), tạo schema `extensions` ở local cho giống production. Volume cũ từ alpine có thể lệch collation: `pg_dump` trước rồi khôi phục vào volume mới. DB test tích hợp (cổng 55440) dùng cùng image | 2 | Migration `V137` chạy được ở local giống hệt trên Supabase | |
| B3 | Gọi thử Gemini: stream một câu trả lời (`thinkingLevel=minimal`), đo chữ đầu tiên; `batchEmbedContents` 100 đoạn với `outputDimensionality=768`; ghi lại hạn mức RPM/TPM của khóa (dùng chung với luyện nói, tạo nội dung) | 1 | Đoạn test chạy được, có số đo | Chữ đầu tiên > 2 giây: bỏ thinking hoặc dùng mô hình nhẹ hơn cho câu hỏi ngắn |
| B4 | Tách chữ 5 tài liệu mẫu (PDF chữ, PDF scan, DOCX, PPTX, XLSX) bằng PDFBox 3 / POI 5 | 2 | Đúng số trang/slide, scan ra `NO_TEXT` | Apache Tika |
| B5 | Chốt contract REST + sự kiện `tutor.*` (TK §5) kèm JSON mẫu và quy tắc thứ tự (C5) | 1, 2, 3 | Commit TK bản chốt | |
| B6 | Khung chung: gói `tutor`, `TutorProperties`, `ErrorCode` 9500–9511, thư viện mới, cờ `tutor.enabled` | 2 | `./mvnw -q compile`, checkstyle xanh | |
| B7 | Mock cho client: endpoint 202 giả + script đẩy `tutor.*` giả qua realtime (cố tình đảo thứ tự vài delta) | 3 | App và web nhận được | |

### 6.1 SQL kiểm Supabase (B1)

Chạy trong Supabase SQL Editor, chỉ đọc:

```sql
select version();
show search_path;
select name, default_version, installed_version
from pg_available_extensions where name in ('vector', 'unaccent');
select e.extname, e.extversion, n.nspname as schema
from pg_extension e join pg_namespace n on n.oid = e.extnamespace
where e.extname in ('vector', 'unaccent');
select pg_size_pretty(pg_database_size(current_database())) as db_size;
select
  (select count(*) from grammar_points where is_active and content_scope = 'SYSTEM') as grammar_points,
  (select count(*) from vocabulary where status = 'PUBLISHED') as vocabulary,
  (select count(*) from skill_exercise_items i join skill_exercises e on e.id = i.exercise_id
     where e.status = 'PUBLISHED' and e.content_scope = 'SYSTEM' and i.explanation_vi is not null) as exercise_items,
  (select count(*) from teaching_materials where file_type in ('PDF', 'DOCX', 'PPTX', 'XLSX')) as materials;
```

Ba dòng đếm cuối cho biết số đoạn kho học liệu và tài liệu khóa học, dùng để ước dung lượng (R21). Nếu tên cột lệch thì sửa theo entity tương ứng.

---

## 7. Lịch

| Ngày | Người 1 (AI) | Người 2 (Dữ liệu) | Người 3 (Client) |
|---|---|---|---|
| 1 (26/11) | B3, B5 | B1, B2, B4, B5, B6 | B5, B7 |
| 2 (27/11) | A1 `TutorLlmClient`, A2 `EmbeddingClient`, A3 orchestrator + stream publisher: hỏi → chữ chạy qua WebSocket, **chưa có truy hồi**; đo R1/R2 | D1 migration `V137` (trên nhánh, chưa merge); D2 `KnowledgeIndexer`; chốt schema cuối ngày | F1 khung chatbox Flutter + nhận `tutor.*` trên mock, bộ đệm theo `seq` |
| 3 (30/11) | A4 prompt theo vai trò + trích dẫn; A5 `LearnerSnapshotService` | D3 API hội thoại + `TutorGuard` + dừng; bắt đầu D4 `KnowledgeRetriever`; **merge migration** | F2 nối API thật: lịch sử, tin `STREAMING`, lỗi, thử lại, dừng |
| 4 (01/12) | A6 verifier + hành động gợi ý; A7 tóm tắt hội thoại dài | D4 retriever hoàn chỉnh (RRF, lọc quyền, `kb_relation`, R6) + test tích hợp quyền | F3 trích dẫn, mở hành động đúng màn hình |
| **Mốc 1** | **Hỏi ngữ pháp trên app → chữ chạy có trích dẫn; học viên hỏi lỗi hay gặp → nhắc câu sai thật. Deploy staging với `tutor.enabled=true`** | | |
| 5 (02/12) | A8 `DocumentSummarizer` (toàn văn, map-reduce, khóa trùng); prompt chế độ tài liệu | D5 sự kiện tài liệu khóa học + `DocumentProcessor` + `aiStatus` + job quét lệch | W1 trang `/tutor` web, `tutor.*` trong `realtimeService`, markdown |
| 6 (03/12) | E1 chạy bộ đánh giá; chỉnh prompt, số đoạn, cách chia đoạn | D6 file đính kèm; D7 dọn dữ liệu; D8 `/admin/tutor/usage` | F4 + W2 "Hỏi AI về tài liệu này" + tóm tắt trên Flutter và web; W3 khối thống kê |
| **Mốc 2** | **Tóm tắt và hỏi đáp một tài liệu khóa học trên app và web, đúng quyền theo khóa học** | | |
| 7 (04/12) | Cả nhóm: kiểm thử nghiệm thu (mục 9), quyền, timeout, mất kết nối, tải 20 người cùng lúc. Người 3: đính kèm file trên Flutter (F5) | | |
| 8 (07/12) | Cả nhóm: sửa lỗi; D9 changelog mobile + `ai_tutor_mobile_guide.md`; bật `tutor.enabled` production; kịch bản demo | | |

---

## 8. Danh sách việc chi tiết

Gói gốc `com.example.english_app`. "Xong khi" là điều kiện để đóng việc và merge.

### 8.1 Backend dữ liệu (Người 2)

| Mã | Việc | File chính | Xong khi |
|---|---|---|---|
| D1 | Migration: `CREATE EXTENSION IF NOT EXISTS vector/unaccent WITH SCHEMA extensions`; hàm `tutor_unaccent`; 5 bảng TK §1 với sửa ở R8, R9, R18; index HNSW `vector_cosine_ops`, GIN `tsv`, (`user_id`, `updated_at` DESC), `ai_message(created_at)`; seed `kb_relation` theo mã thật trong `grammar_points` | `db/migration/V137__ai_tutor.sql` | Flyway chạy sạch trên DB trống và trên bản sao dữ liệu thật; app khởi động với `validate` |
| D2 | `KnowledgeIndexer`: đọc nguồn theo lô 200, dựng `content` (định dạng `prompt`/`options` của từng `ExerciseItemType`), băm, bỏ đoạn trùng hash, nhúng theo lô 100, upsert bằng `JdbcTemplate`, xóa đoạn có nguồn hết điều kiện; job theo `tutor.reindex-cron` + ShedLock; `POST /admin/tutor/reindex` | `service/tutor/KnowledgeIndexer.java`, `repository/tutor/KbChunkJdbcRepository.java`, `scheduler/TutorIndexJob.java` | Lần hai chạy không gọi embedding cho đoạn không đổi (test); bỏ nguồn `COURSE` scope |
| D3 | API hội thoại: tạo (gắn `materialId`, kiểm quyền), danh sách, lịch sử phân trang lùi, gửi tin (202), dừng (`tutor:cancel:{id}`), xóa; idempotency theo `clientMessageId`; `TutorGuard` (độ dài, khóa Redis `SET NX` TTL 130 giây, `Semaphore` chờ 2 giây) | `controller/tutor/TutorController.java`, `service/tutor/TutorConversationService.java`, `service/tutor/TutorGuard.java`, DTO trong `dto/request|response/tutor` | Test: gửi trùng `clientMessageId` không gọi AI lần hai; gửi khi đang trả lời → 9502; hội thoại người khác → 9500 |
| D4 | `KnowledgeRetriever`: tập khóa học được phép theo vai trò (qua `CourseAccessPort`, tính lại mỗi câu hỏi); một truy vấn CTE hai nhánh + RRF + cộng điểm CEFR + mở rộng `kb_relation` sâu 2; R6 | `service/tutor/KnowledgeRetriever.java`, `service/tutor/port/CourseAccessPort.java` + cài đặt ở `service/course` | Test tích hợp Postgres (theo R15): học viên khóa học A không thấy đoạn khóa học B; giáo viên khóa học khác không thấy; rời khóa học thì mất ngay; phạm vi một tài liệu luôn đủ 6 đoạn khi tài liệu có ≥ 6 đoạn |
| D5 | `TeachingMaterialChangedEvent` (tạo, thay file, xóa) phát trong `TeachingMaterialService`; listener `AFTER_COMMIT` đưa vào hàng; `DocumentProcessor` các bước TK §2.2 (tối đa 2 tài liệu cùng lúc, trạng thái trong DB, thử lại 3 lần); `aiStatus` trong `TeachingMaterialResponse` (R11) | `event/TeachingMaterialChangedEvent.java`, `service/tutor/DocumentProcessor.java`, `service/tutor/TextExtractor.java`, `service/tutor/DocumentChunker.java` | 5 tài liệu mẫu đúng trạng thái và đúng trang; thay file thì đọc lại và xóa `summary`; đổi tên không đọc lại; khởi động lại server làm tiếp dòng `PENDING` |
| D6 | File đính kèm: kiểm magic bytes, ≤ 10 MB, ≤ 3 file; Cloudinary `tutor-attachments`; xử lý như D5; sự kiện `tutor.document`; job hết hạn 7 ngày | `TutorController`, `service/tutor/TutorAttachmentService.java`, `scheduler/TutorCleanupJob.java` | File người khác không tìm được (test); hết hạn thì xóa cả dòng và file Cloudinary |
| D7 | Dọn dữ liệu: thêm SQL vào `AccountDataPurgeService` (lấy `cloudinary_public_id` trước khi xóa); job tin `STREAMING` quá 5 phút → `FAILED` | `service/user/AccountDataPurgeService.java`, `TutorCleanupJob` | Test xóa tài khoản học viên và giáo viên không vướng FK |
| D8 | `GET /admin/tutor/usage?from&to` theo TK §5.4 | `controller/admin/...`, `service/tutor/TutorUsageService.java` | Số liệu khớp dữ liệu mẫu |
| D9 | Changelog mobile + `ai_tutor_mobile_guide.md` | `docs/mobile/changelog/mobile_changes_<date>.md`, `docs/ai_tutor/` | Team Flutter đọc là tích hợp được |

### 8.2 Backend AI (Người 1)

| Mã | Việc | File chính | Xong khi |
|---|---|---|---|
| A1 | `TutorLlmClient`: `streamGenerateContent?alt=sse` qua `java.net.http.HttpClient`, đọc SSE từng dòng, bỏ phần `thought`, lấy `usageMetadata`, `thinkingLevel` có lùi khi bị từ chối (như `SpeakingAiClient`), hủy được giữa chừng | `service/tutor/TutorLlmClient.java` | Test với server giả: nhận đủ chữ, token, hủy giữa chừng thì đóng kết nối |
| A2 | `EmbeddingClient`: `batchEmbedContents`, 768 chiều, `taskType` theo R4, thử lại khi 429 | `service/tutor/EmbeddingClient.java` | Trả đúng 768 chiều; lô > 100 tự chia |
| A3 | `TutorOrchestrator` (virtual thread, `TutorContext` theo R12) + `TutorStreamPublisher` (gom 150 ms / 200 ký tự, `seq`, ghi DB mỗi 2 giây bằng UPDATE trực tiếp, kiểm cờ dừng); luôn nhả khóa và `Semaphore` trong `finally`; timeout 60/120 giây | `service/tutor/TutorOrchestrator.java`, `service/tutor/TutorStreamPublisher.java` | Rời màn hình giữa chừng, mở lại thấy đủ; dừng → `CANCELLED`; lỗi AI → `tutor.error` + `FAILED` |
| A4 | Prompt theo vai trò và chế độ (TK §4.4), khối TÀI LIỆU đánh số, ghi trang/slide | `resources/prompts/tutor/*.st`, `service/tutor/TutorPromptBuilder.java` | Câu ngoài chủ đề bị từ chối; câu không có nguồn ghi rõ "không có nguồn" |
| A5 | `LearnerSnapshotService` qua `LearnerDataPort` (cài đặt ở `service/adaptive`, `service/practice`, `service/vocabulary`), cache Redis 5 phút | `service/tutor/LearnerSnapshotService.java`, `service/tutor/port/LearnerDataPort.java` | Giáo viên/quản trị không bao giờ có khối dữ liệu học (test) |
| A6 | `TutorAnswerVerifier`: lọc `[n]` không có thật; tách `<action …>`, kiểm id tồn tại và người dùng mở được | `service/tutor/TutorAnswerVerifier.java` | Test với câu trả lời có id bịa |
| A7 | Tóm tắt hội thoại dài (> 12 tin) chạy nền sau khi trả lời | `service/tutor/ConversationSummarizer.java` | `summarized_until_id` cập nhật đúng |
| A8 | `DocumentSummarizer`: dùng lại bản lưu khi hash khớp; ≤ 300.000 ký tự gửi một lượt; lớn hơn map-reduce theo nhóm 20 trang (song song 3); khóa `tutor:summary:{documentId}` | `service/tutor/DocumentSummarizer.java`, `prompts/tutor/summary.st` | Lần tóm tắt thứ hai không tốn token (ĐT §10.10) |
| E1 | Bộ đánh giá: 40–60 câu kiến thức + 10 câu về 5 tài liệu mẫu, mỗi câu có nguồn mong đợi; script chạy và chấm tỉ lệ trích dẫn đúng, đo chữ đầu tiên p95 | `src/test/resources/tutor-eval/`, script chạy tay | Trích dẫn đúng ≥ 80%, p95 < 3 giây |

### 8.3 Client (Người 3)

| Mã | Việc | Xong khi |
|---|---|---|
| F1 | Flutter: danh sách hội thoại, màn chat, nhận `tutor.*` qua kết nối realtime sẵn có; bộ đệm theo `seq`, `tutor.done` thay toàn văn và chặn delta muộn | Chạy với mock đảo thứ tự vẫn hiện đúng |
| F2 | Nối API thật: 202, lịch sử phân trang lùi, tin `STREAMING` khi mở lại, nút dừng, thử lại, mã lỗi 9500–9511 | Kịch bản ĐT §3.6 chạy đúng |
| F3 | Trích dẫn, hành động gợi ý mở đúng màn hình (bài luyện, ngữ pháp, từ vựng, tài liệu đúng trang) | ĐT §10.8 |
| F4 | Nút "Hỏi AI về tài liệu này" theo `aiStatus`; chế độ tóm tắt | ĐT §3.3 |
| F5 | Đính kèm file (PDF, DOCX, PPTX, TXT) | ĐT §3.4 |
| W1 | Web: trang `/tutor` cho giáo viên, quản trị; thêm nhánh `tutor.*` trong `src/services/realtimeService.ts`; markdown an toàn | Như F1–F3 trên web |
| W2 | Web: nút "Hỏi AI" ở danh sách tài liệu khóa học (`src/components/resources/`) | Như F4 |
| W3 | Web: khối thống kê trên dashboard quản trị (chỉ thêm khối mới) | Hiện số liệu từ D8 |

---

## 9. Kiểm thử và nghiệm thu

| Tiêu chí (ĐT §10) | Kiểm bằng | Việc liên quan |
|---|---|---|
| 1. Mọi vai trò, mọi gói gửi được | Thủ công với 3 tài khoản Free/Pro ở 3 vai trò; kiểm không có `@RateLimitedAi` | D3 |
| 2. Chữ đầu tiên < 3 giây (p95), tóm tắt < 8 giây | Bộ đánh giá ghi `latency_ms` | A1, A3, E1 |
| 3. ≥ 80% trích dẫn đúng | Bộ đánh giá | A4, D4, E1 |
| 4. Nhắc câu sai thật của học viên | Tài khoản học viên có lịch sử làm bài sai | A5 |
| 5. Tài liệu khóa học đúng trang/slide | 5 tài liệu mẫu | D5, A8 |
| 6. Không ai tìm được tài liệu/file không có quyền | Test tích hợp Postgres (R15, chạy tay) + kiểm thủ công ngày 7 | D4, D6 |
| 7. Giáo viên, quản trị không nhận dữ liệu học viên | Test prompt builder + hỏi thử "học viên X hay sai gì" | A4, A5 |
| 8. Hành động mở đúng nội dung | Test verifier + bấm thử trên app/web | A6, F3 |
| 9. Mất kết nối/dừng | Tắt mạng giữa chừng; bấm dừng | A3, F2 |
| 10. Token, thời gian lưu; tóm tắt dùng lại | Truy vấn `ai_message`; tóm tắt hai lần | A3, A8 |

Quy tắc chung: mọi code (kể cả code AI sinh) phải qua `./mvnw test`, `./mvnw checkstyle:check@comment-policy`, `npm run build`, và một người khác đọc trước khi merge. Phần lọc quyền (D4, D6) bắt buộc có test tích hợp.

---

## 10. Nhánh và merge

| Quy tắc | Lý do |
|---|---|
| Backend: nhánh `feat/ai-tutor`, merge vào `main` theo từng mốc qua PR, CI xanh | Push `main` là deploy Azure |
| Migration `V137` merge một lần ở ngày 3, sau khi đã chạy trên bản sao DB thật | Không sửa migration đã merge; extension thiếu làm app không khởi động |
| Production đặt `TUTOR_ENABLED=false` tới ngày 8 | Code đã merge nhưng chưa mở cho người dùng |
| Nếu repo có migration mới khác trước khi merge, đổi số thành số kế tiếp ngay trước khi merge | Tránh trùng số Flyway |
| Web: nhánh riêng ở `english-app-frontend`, commit riêng | Quy ước workspace |

---

## 11. Thứ tự cắt khi trễ

1. File đính kèm trong chatbox (giữ tài liệu khóa học).
2. Map-reduce cho tài liệu rất dài (chỉ tóm tắt ≤ 300.000 ký tự, dài hơn báo chưa hỗ trợ).
3. Mở rộng theo `kb_relation`.
4. Hành động gợi ý.
5. Tóm tắt hội thoại dài (chỉ giữ 6 lượt gần nhất).
6. Khối thống kê trên dashboard (giữ endpoint).

Tool calling (mục 3) chỉ làm khi còn dư sau mốc 2.

---

## 12. Rủi ro

| Rủi ro | Khả năng | Xử lý |
|---|---|---|
| pgvector trên Supabase cũ hơn 0.8, hoặc extension nằm khác schema | Thấp (Supabase có sẵn cả hai extension) | Kiểm ở B1 ngày 1; phương án dự phòng ở B1; migration ghi rõ schema (R19) |
| Hết dung lượng Supabase (gói Free 500 MB) | Trung bình nếu đang ở gói Free | Đo ở B1; `halfvec`; không lưu toàn văn file đính kèm; theo dõi dung lượng sau mỗi lần nạp kho |
| Migration lỗi trên production làm app không khởi động | Thấp nếu làm đúng mục 10 | Chạy trên bản sao DB thật trước; bật extension trước khi deploy |
| Hết hạn mức Gemini vì không giới hạn câu hỏi, kéo theo luyện nói và tạo nội dung | Trung bình | Ghi hạn mức ở B3; dùng lại bản tóm tắt; theo dõi `/admin/tutor/usage`; `tutor.daily-limit` bật được ngay. Cân nhắc khóa API riêng cho gia sư |
| Sự kiện realtime đến sai thứ tự hoặc chậm | Chắc chắn xảy ra (R1) | Quy tắc `seq` + `tutor.done` ở client; mock đảo thứ tự từ ngày 1 |
| Lộ tài liệu khóa học, file người khác | Thấp, hậu quả lớn | Lọc quyền trong truy vấn; test tích hợp bắt buộc; kiểm thủ công ngày 7 |
| Chữ đầu tiên > 3 giây | Trung bình | Không tool calling; `thinkingLevel=minimal`; đo từ ngày 2 |
| AI bịa thông tin | Trung bình | Bắt buộc trích dẫn; verifier; bộ đánh giá |
| PDF scan, định dạng lạ | Chắc chắn có | `NO_TEXT` rõ ràng; OCR ngoài phạm vi |
| Một instance App Service không đủ khi tải tăng | Thấp trong đồ án | `Semaphore` 32, xử lý 2 tài liệu; hướng tách worker ở TK §0.1 |

---

## 13. Việc cần chốt

| # | Câu hỏi | Trạng thái |
|---|---|---|
| Q1 | DB production là gì? | **Đã chốt 25/11:** Supabase. Còn phải biết gói (Free/Pro) và phiên bản pgvector: trả lời bằng B1 |
| Q2 | Dùng chung khóa Gemini với luyện nói hay tạo khóa riêng cho gia sư? | Chưa chốt (trưởng nhóm) |
| Q3 | Bỏ tool calling ở bản đầu (C3), sửa TK lên v0.3? | **Đã chốt 25/11:** đồng ý; TK đã sửa |
| Q4 | Có môi trường staging tách khỏi production không? Nếu không, dùng cờ `TUTOR_ENABLED` + một tài khoản thử. Supabase có thể tạo project thứ hai làm staging | Chưa chốt (trưởng nhóm) |
