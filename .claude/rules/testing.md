---
paths:
  - "src/test/**/*.java"
  - "src/main/java/**/service/**/*.java"
  - "src/main/java/**/controller/**/*.java"
---

# Quy tắc test

- Test nằm cùng package với class được test, tên `XxxTest` (unit) hoặc `XxxContractTest` (khóa hợp đồng: phân quyền, shape JSON, ErrorCode).
- Tên method mô tả hành vi bằng tiếng Anh: `enrollingStudentsIsRestrictedToAdmins`, `rejectsWhenCourseIsFull`.
- AssertJ (`assertThat`) cho assertion; Mockito cho mock repository/service ngoài.
- Không gọi dịch vụ thật (OpenAI, Azure, FCM, VNPay, SMTP) trong test — mock hoặc stub.

## Khi nào bắt buộc viết test
| Thay đổi | Test tối thiểu |
|---|---|
| Endpoint mới / đổi `@PreAuthorize` | Contract test phân quyền |
| Logic nghiệp vụ có nhánh (giới hạn, trạng thái, deadline) | Unit test service cho từng nhánh + boundary |
| Sửa bug | Regression test tái hiện bug |
| Locking / đếm chỗ / thanh toán | Test concurrency hoặc idempotency |
| Response DTO mobile dùng | Contract test field quan trọng |

- Chạy `./mvnw test -Dtest=<Class>` cho class liên quan trước khi báo hoàn thành; báo trung thực nếu không chạy được.
- CI chạy `mvn verify` (test + Checkstyle) cho PR vào `main` và trước khi deploy, **kèm PostgreSQL pgvector** nên các `*PostgresIntegrationTest` cũng chạy; vẫn chạy test liên quan ở local trước khi push (lệnh dựng DB ở `CLAUDE.md`).
- Migration, SQL native, truy vấn pgvector/full-text → viết hoặc cập nhật `*PostgresIntegrationTest`: mock không bắt được lỗi SQL.
