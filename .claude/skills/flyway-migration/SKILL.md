---
name: flyway-migration
description: Tạo migration Flyway PostgreSQL an toàn cho production (thêm bảng/cột/index, đổi kiểu, seed, backfill dữ liệu). Dùng khi thay đổi entity JPA, schema database, hoặc người dùng yêu cầu "thêm cột", "tạo bảng", "migration".
---

# Tạo Flyway migration

Thư mục: `src/main/resources/db/migration/`. Cấu hình: `ddl-auto: validate`, `baseline-on-migrate: true`, `out-of-order: true`.

## 1. Lấy số version tiếp theo
```bash
ls src/main/resources/db/migration | sed -E 's/^V([0-9]+)__.*/\1/' | sort -n | tail -1
```
Version mới = số lớn nhất + 1. Tên file: `V<n>__<snake_case_mo_ta>.sql` (2 dấu gạch dưới), vd `V111__course_week_lock_flag.sql`.
Nếu đang làm song song nhánh khác, kiểm tra `git fetch && git ls-tree -r --name-only origin/main src/main/resources/db/migration` để tránh trùng số.

## 2. Nguyên tắc viết
- **Không bao giờ sửa migration đã có trên `main`.** Cần sửa → migration mới.
- Idempotent khi có thể: `CREATE TABLE IF NOT EXISTS`, `ADD COLUMN IF NOT EXISTS`, `CREATE INDEX IF NOT EXISTS`.
- Thêm cột `NOT NULL` vào bảng có dữ liệu: thêm nullable/`DEFAULT` → backfill `UPDATE` → `SET NOT NULL`.
- Đổi tên/xóa cột mà code đang chạy dùng: làm 2 pha (expand → deploy code mới → contract ở migration sau), vì Azure deploy có thể chạy code cũ trên schema mới trong lúc chuyển.
- Enum lưu dạng `VARCHAR(n)`; nếu có `CHECK` constraint liệt kê giá trị thì cập nhật khi thêm giá trị enum.
- Khóa ngoại có `ON DELETE` rõ ràng; index cho mọi cột FK và cột lọc thường xuyên.
- Thời gian: `TIMESTAMP` (không time zone) — wall-clock `Asia/Ho_Chi_Minh`, nhất quán với `AppTimeZone`.
- Cú pháp PostgreSQL 17 (cùng bản với Supabase production). Cẩn thận phép toán ngày giờ (`now() - interval '7 days'`, không trừ số trực tiếp vào timestamp).
- Seed dữ liệu lớn: tách migration riêng (`V<n>__seed_...`), dùng `ON CONFLICT DO NOTHING`.
- Bảng lớn: tránh lock dài — `CREATE INDEX CONCURRENTLY` không chạy được trong transaction của Flyway; nếu cần, ghi chú và tách migration với `-- flyway:executeInTransaction=false`.

## 3. Đồng bộ entity
Cập nhật entity tương ứng (tên cột, kiểu, nullable, độ dài) — `validate` sẽ fail khi khởi động nếu lệch.

## 4. Kiểm tra
```bash
docker compose up -d postgres
./mvnw spring-boot:run -Dspring-boot.run.profiles=local   # Flyway migrate + Hibernate validate khi boot
```
Xác nhận log có `Successfully applied 1 migration` và app khởi động không lỗi `SchemaManagementException`. Nếu không chạy được DB local, nói rõ với người dùng rằng migration chưa được kiểm chứng.
