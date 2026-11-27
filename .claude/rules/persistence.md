---
paths:
  - "src/main/java/**/entity/**/*.java"
  - "src/main/java/**/repository/**/*.java"
  - "src/main/java/**/service/**/*.java"
  - "src/main/resources/db/migration/**"
---

# Quy tắc persistence (JPA + PostgreSQL + Flyway)

## Schema
- `spring.jpa.hibernate.ddl-auto=validate`: mọi thay đổi entity **phải** đi kèm migration Flyway (skill `flyway-migration`).
- Không sửa/xóa/đổi tên migration đã merge vào `main` — checksum sẽ lệch trên production. Sửa lỗi bằng migration mới.
- Enum lưu DB dạng chuỗi: `@Enumerated(EnumType.STRING)`, không bao giờ `ORDINAL`.
- Cột thời gian: `TIMESTAMP` (wall-clock theo `AppTimeZone`), map sang `LocalDateTime`/`LocalDate`.
- Tiền tệ: `NUMERIC`/`BigDecimal` hoặc `BIGINT` đơn vị nhỏ nhất, không dùng `double`.

## Entity
- Quan hệ `@ManyToOne`/`@OneToOne` mặc định `fetch = FetchType.LAZY`.
- Không dùng `@Data` trên entity (equals/hashCode/toString làm nổ lazy loading, vòng lặp) — dùng `@Getter @Setter`.
- Không `CascadeType.ALL`/`orphanRemoval` trừ khi con thực sự thuộc vòng đời của cha.

## Truy vấn
- Cảnh giác N+1: khi map list → dùng `JOIN FETCH`, `@EntityGraph`, hoặc truy vấn gom (`... WHERE x.id IN :ids`) rồi ghép bằng `Map`.
- Danh sách có thể lớn → luôn phân trang; không `findAll()` trên bảng nghiệp vụ.
- Query tổng hợp/thống kê → projection (interface/record) hoặc `COUNT`/`SUM` ở DB, không load entity về RAM để đếm.
- Native query chỉ khi JPQL không làm được; tham số luôn bind (`:param`), không nối chuỗi.
- Cột dùng trong `WHERE`/`JOIN`/`ORDER BY` thường xuyên phải có index (tạo trong migration).

## Transaction
- `@Transactional` đặt ở service public method; method chỉ đọc dùng `@Transactional(readOnly = true)`.
- Không gọi API ngoài (OpenAI, Azure, FCM, email, VNPay) bên trong transaction giữ lock — dùng event/outbox (`NotificationOutboxScheduler`, `LearningEventWorker`) hoặc tách bước.
- Thao tác cạnh tranh (đếm chỗ trống khóa học, thanh toán, điểm, streak) → khóa (`@Lock(PESSIMISTIC_WRITE)` / `@Version` / advisory lock) và test concurrency.
- Endpoint thanh toán / webhook phải idempotent (xem `IdempotencyCleanupScheduler`).
