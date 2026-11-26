# Thay đổi API cho Mobile — Mô tả gói cước điền số theo giới hạn của gói (26/11/2026)

> Base path: `/api/v1`. Không có thay đổi phá vỡ: app mobile không cần sửa gì.

## Tóm tắt
| Loại | Endpoint | Ghi chú |
|---|---|---|
| HÀNH VI | `GET /subscription-plans`, `GET /subscription-plans/{id}` | `description` giờ là chữ **đã điền số** theo giới hạn hiện tại của gói |
| HÀNH VI | `GET /iap/google/products` (danh sách sản phẩm) | `products[].description` cũng đã điền số |
| THÊM | `SubscriptionPlanResponse.descriptionTemplate` | Mô tả gốc còn biến; chỉ màn sửa gói của admin dùng, **app bỏ qua** |
| THAY ĐỔI | `POST`, `PUT /subscription-plans` (admin) | `description` là mẫu có biến; biến không có thật trả 400, mã 4000 |

## Điều app cần biết
Mô tả gói là một đoạn văn tách thành gạch đầu dòng theo câu. Admin viết số giới hạn bằng biến để chữ luôn khớp ô giới hạn của gói. Server thay biến trước khi trả `description`, nên app chỉ hiển thị chuỗi như trước:

| Admin viết | App nhận |
|---|---|
| `Bạn có thể hỏi gia sư AI {tutorDailyLimit:câu} mỗi ngày.` | `Bạn có thể hỏi gia sư AI 50 câu mỗi ngày.` |
| cùng câu, gói không đặt giới hạn | `Bạn có thể hỏi gia sư AI không giới hạn mỗi ngày.` |

Biến dùng được: `aiPromptLimit`, `customScenarioLimit`, `customSessionTurnLimit`, `tutorDailyLimit`. Phần sau dấu hai chấm là đơn vị, đi sau con số. Gói trả phí luôn không giới hạn lượt AI mỗi ngày (`aiPromptLimit`).

Mô tả đang lưu không có biến thì trả y nguyên. Mỗi gói đã được thêm một câu về gia sư AI ở cuối mô tả (migration `V141`).

## Hành động cần làm phía mobile
Không có. Nếu app đang tự ghép số giới hạn vào mô tả gói, nên bỏ phần đó và dùng `description` như đã nhận.
