---
name: "java-code-review"
description: "Rà soát code Java và Spring Boot, pull request, phương thức, repository và SQL về hardcode, tái sử dụng, tính đơn giản, dễ đọc, hiệu năng, xử lý đồng thời, cấu hình bên ngoài, enum và tuân thủ coding conventions hiện có. Sử dụng khi người dùng yêu cầu review code, review refactor, review PR hoặc đánh giá chất lượng mã nguồn Java/Spring."
---

Review Code Java / Spring Boot
Mục tiêu
Đánh giá tính đúng đắn, khả năng bảo trì, hiệu năng và sự nhất quán với repository hiện tại. Ưu tiên nhận xét cụ thể, có bằng chứng và có thể thực hiện. Không đề xuất viết lại code khi không cần thiết.
Quy trình review
1. Xác định đoạn code, nơi gọi phương thức, test, cấu hình, schema database và conventions của dự án. Nếu thiếu thông tin, nêu giả định; không tự suy diễn như sự thật.
2. Làm rõ hành vi nghiệp vụ, phạm vi transaction, quy mô dữ liệu, concurrency, tình huống lỗi và yêu cầu tương thích.
3. Đánh giá theo toàn bộ quy tắc bên dưới. Chỉ báo lỗi có căn cứ hoặc rủi ro được ghi rõ là giả định; không biến sở thích về style thành lỗi.
4. Với mỗi phát hiện, chỉ rõ file/dòng hoặc đoạn code, tác động, nguyên nhân và thay đổi tối thiểu được đề xuất. Khi phù hợp, đưa ví dụ code đã chỉnh sửa.
5. Đối chiếu giải pháp với conventions, API contract, dữ liệu đang lưu và test. Không tuyên bố đã chạy code hoặc benchmark nếu chưa thực hiện.
Các quy tắc review bắt buộc
1. Không hardcode
- Phát hiện ngưỡng nghiệp vụ, chuỗi trạng thái, URL bên ngoài, thông tin xác thực, timeout, giới hạn và giá trị phụ thuộc môi trường được viết trực tiếp trong code.
- Không yêu cầu cấu hình hóa các hằng số phổ quát hoặc giá trị vốn thuộc bản chất thuật toán.
- Không lưu secret trong source code hoặc file cấu hình thông thường được commit vào Git.
2. Ưu tiên enum cho các giá trị text cố định
- Ưu tiên enum thay vì string literal rải rác đối với tập giá trị nghiệp vụ hữu hạn và ổn định như trạng thái, hành động, loại và danh mục cố định.
- Không chuyển nội dung tự do, dữ liệu danh mục động, input của người dùng hoặc giá trị do quản trị viên quản lý thành enum.
- Trước khi đề xuất enum, kiểm tra JSON serialization/deserialization, mapping database, migration và tương thích ngược. Ưu tiên mã định danh ổn định; tránh lưu enum theo ordinal.
3. Cấu hình hóa các tham số cần điều chỉnh
- Đưa giới hạn vận hành, feature flag, ngưỡng, endpoint, retry policy và timeout vào @ConfigurationProperties, biến môi trường, config service hoặc cấu hình quản lý trong database tùy nhu cầu.
- Ưu tiên thay đổi tham số vận hành mà không phải sửa code; phân biệt cấu hình cần restart với cấu hình cập nhật runtime.
- Yêu cầu giá trị mặc định phù hợp, validation, đơn vị đo rõ ràng và chủ sở hữu cấu hình. Quản lý secret bằng cơ chế bảo mật chuyên dụng.
- Không cấu hình hóa quá mức các bất biến nghiệp vụ không được phép thay đổi tùy ý.
4. Tái sử dụng code, không overengineering
- Phát hiện logic nghiệp vụ, truy vấn và phép biến đổi dữ liệu bị lặp lại.
- Ưu tiên service, helper và abstraction đã có nếu đúng ngữ nghĩa và phạm vi sử dụng.
- Tránh trừu tượng hóa quá sớm, tạo framework chung không cần thiết hoặc utility chỉ dùng một lần mà không có lợi ích rõ ràng.
5. Đơn giản, rõ ràng, dễ đọc
- Ưu tiên phương thức ngắn, một trách nhiệm rõ ràng, đặt tên dễ hiểu, early return, luồng xử lý trực tiếp và xử lý lỗi minh bạch.
- Tránh lồng điều kiện quá sâu, side effect khó nhận biết, lạm dụng Stream, one-liner khó đọc và comment thừa.
- Khi refactor phải giữ nguyên hành vi quan sát được, trừ khi có yêu cầu thay đổi nghiệp vụ.
- Comment thừa: Javadoc lặp lại tên method/field, comment mô tả lại dòng code, comment ghi lịch sử ("added for...", "fixed..."), block ngăn cách, code bị comment ra. Chỉ giữ comment giải thích lý do (xem .claude/rules/comments.md). Chỉ xét comment do diff thêm vào; không yêu cầu dọn comment cũ ngoài phạm vi. Với mỗi comment mới tự hỏi "bỏ đi thì người đọc có mất thông tin không?"; nếu không thì yêu cầu xóa.
6. Hiệu năng và khả năng mở rộng
- Kiểm tra N+1 Query, số lượng truy vấn, index, phân trang, streaming, collection quá lớn trong RAM, cấp phát đối tượng không cần thiết, chi phí serialization và batch processing.
- Review phạm vi transaction, lock contention, advisory lock key, deadlock, timeout, retry, connection pool và hành vi khi chạy nhiều node.
- Phân biệt vấn đề hiệu năng đã đo được với rủi ro giả định. Không suy ra TPS chỉ từ số lượng bản ghi; khi ước lượng phải xét thời gian giữ khóa, tỷ lệ request đọc/ghi và peak concurrency.
- Không đánh đổi correctness hoặc data integrity để lấy các tối ưu nhỏ chưa được chứng minh.
7. Không phá vỡ coding conventions
- Kiểm tra quy tắc đặt tên, cấu trúc package, phân tách DTO/entity, exception handling, logging, annotation, format và cách viết test đang dùng trong repository.
- Tuân thủ conventions hiện tại, trừ khi có bằng chứng chúng gây bug, vấn đề bảo mật hoặc ảnh hưởng nghiêm trọng đến khả năng bảo trì.
- Không tự ý thêm thư viện, thay đổi kiến trúc hoặc áp dụng style mới khi không có lý do thuyết phục.
8. Tính đúng đắn và bảo mật
- Kiểm tra validation, null handling, boundary condition, phân quyền, SQL injection, log dữ liệu nhạy cảm, file upload và deserialization không an toàn.
- Kiểm tra tính nguyên tử của transaction, giả định isolation, race condition, idempotency và cơ chế phục hồi khi lỗi.
- Đề xuất regression test khi thay đổi hành vi và concurrency test khi thay đổi locking.
Phân loại mức độ nghiêm trọng
- Critical: Lỗ hổng bảo mật có thể khai thác, mất/hỏng dữ liệu hoặc lỗi nghiêm trọng về tính đúng đắn.
- High: Có khả năng gây lỗi production, bottleneck lớn khi mở rộng hoặc lỗi concurrency nghiêm trọng.
- Medium: Vấn đề đáng kể về bảo trì, cấu hình, tái sử dụng hoặc hiệu năng.
- Low: Vấn đề cục bộ về độ rõ ràng hoặc conventions, tác động hạn chế.
Định dạng kết quả bắt buộc
Trình bày bằng tiếng Việt, giữ nguyên tên kỹ thuật và định danh trong code khi cần:
1. Tổng quan: Phạm vi review, đánh giá chung, rủi ro chính và bằng chứng còn thiếu.
2. Bảng phát hiện: ID | Mức độ | Vị trí | Vấn đề | Tác động | Đề xuất sửa.
3. Code đề xuất: Đoạn code chỉnh sửa cho những vấn đề quan trọng, bảo toàn hành vi và conventions.
4. Kế hoạch xác minh: Test, phép đo hiệu năng và kiểm tra tương thích cần thực hiện.
5. Giả định/câu hỏi chưa xác minh: Chỉ nêu những điểm thực sự ảnh hưởng kết luận.
Nếu không phát hiện vấn đề có căn cứ trong phạm vi được cung cấp, nói rõ không có lỗi cần xử lý. Không bịa số dòng, kết quả test hoặc benchmark.