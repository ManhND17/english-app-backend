# Thay đổi API cho Mobile — Khám phá khóa học (catalog) & sửa `canRequest` (10/11/2026)

> Base path: `/api/v1`, header `Authorization: Bearer <access-token>`. Mọi response bọc trong `ApiResponse<T>` (`success`, `message`, `data`, `timestamp`). Người dùng thấy chữ **"Khóa học"**; route/JSON vẫn là `courses`.

## Tóm tắt
| Loại | Endpoint | Ghi chú |
|---|---|---|
| MỚI | `GET /student/courses/catalog` | Danh sách khóa học để quảng bá, **trả dữ liệu cho cả gói BASIC**; backend quyết định nút bấm (`cta`) |
| SỬA GIÁ TRỊ | `GET /student/courses/available` | `canRequest` giờ đúng với những gì POST chấp nhận (không đổi field/kiểu) |
| KHÔNG ĐỔI | `GET /student/courses/available` cho BASIC | Vẫn trả `[]` (đúng nghiệp vụ). Dùng `/catalog` cho màn hình khám phá |
| ĐÍNH CHÍNH TÀI LIỆU | `mobile_changes_2026-11-07_to_11-08_classroom_full.md` | Học viên **không tự** vào được danh sách chờ (xem mục 3) |
| THÊM FIELD (admin web) | `CourseResponse` / `CourseRequest` | `shortDescription`, `thumbnailUrl`, `isFeatured`, `featuredOrder` (nullable, additive) |

## 1. Khám phá khóa học (`GET /student/courses/catalog`)

Dùng cho banner/màn hình "Khám phá các khóa học" ở Home. Role `STUDENT` (BASIC cũng là STUDENT). **Chỉ là dữ liệu giới thiệu: không cấp quyền học, không có nội dung bài giảng, không có link live, không có email giáo viên.**

**Request:** query `page` (từ 0, mặc định 0), `size` (mặc định 10, **tối đa 20**, lớn hơn bị cắt về 20).

**Danh sách trả về**
- Chỉ khóa `is_active`, trạng thái `ENROLLING`/`IN_PROGRESS`, đang mở đăng ký **hoặc sắp mở** (`enrollmentOpenAt` ở tương lai). Không có khóa nháp, đã kết thúc hay đã đóng đăng ký.
- Không có khóa học viên đang học (đã nằm trong "Khóa học của tôi").
- **Không lọc theo CEFR**; CEFR chỉ để gợi ý thứ tự (`cefrMatch`).
- Thứ tự: khóa nổi bật (`featured`, theo thứ tự admin đặt) → khớp CEFR → còn chỗ → id.

**Response** (`data` là `PageResponse`)
```json
{
  "success": true,
  "data": {
    "currentPage": 0,
    "pageSize": 10,
    "totalPages": 1,
    "totalElements": 1,
    "content": [
      {
        "id": 15,
        "name": "IELTS Speaking Intensive B2",
        "shortDescription": "Luyện nói 1-1 với giáo viên",
        "thumbnailUrl": null,
        "cefrTarget": "B2",
        "requiredPlan": "PRO_MAX",
        "status": "ENROLLING",
        "featured": true,
        "teacher": { "id": 7, "fullName": "Nguyễn A", "avatarUrl": null },
        "enrollmentOpenAt": null,
        "enrollmentCloseAt": "2026-11-20",
        "startDate": "2026-11-17",
        "endDate": "2027-01-25",
        "maxStudents": 15,
        "seatsLeft": 3,
        "full": false,
        "planEligible": false,
        "cefrMatch": true,
        "requestStatus": "NONE",
        "requestId": null,
        "cta": { "action": "UPGRADE_PLAN", "label": "Nâng cấp gói Pro Max để đăng ký" }
      }
    ]
  }
}
```
Field có thể `null`: `shortDescription` (không có mô tả), `thumbnailUrl`, `teacher`, các ngày. `shortDescription` luôn có nếu khóa có mô tả (cắt ~200 ký tự khi admin chưa nhập bản ngắn). `requestStatus`: `NONE`, `PENDING`, `WAITLISTED`, `APPROVED`, `REJECTED`, `CANCELLED`.

### `cta.action` — Mobile **không tự suy** nút bấm
| `action` | Khi nào | Mobile làm gì |
|---|---|---|
| `UPGRADE_PLAN` | Gói hiện tại không đủ (`planEligible=false`) và chưa có yêu cầu đang mở. Thắng các lý do khác (đầy chỗ, đã đóng) | Mở màn hình gói (`GET /subscription-plans`), gợi ý gói `requiredPlan`; mua xong tải lại catalog |
| `REQUEST_ENROLLMENT` | Được phép gửi yêu cầu | Gọi `POST /student/courses/{id}/enrollment-requests` |
| `VIEW_REQUEST` | Đã có yêu cầu `PENDING`/`WAITLISTED` (luôn thắng các điều kiện khác) | Mở yêu cầu, cho hủy qua `DELETE /student/enrollment-requests/{requestId}` |
| `NOT_AVAILABLE` | Đầy chỗ / chưa mở đăng ký / đã đóng / đạt giới hạn số yêu cầu chờ | Nút vô hiệu, hiển thị `cta.label` |

Thứ tự quyết định: (1) có yêu cầu `PENDING`/`WAITLISTED` thì `VIEW_REQUEST`; (2) được phép gửi thì `REQUEST_ENROLLMENT`; (3) gói không đủ thì `UPGRADE_PLAN`; (4) còn lại `NOT_AVAILABLE`.

Luôn hiển thị `cta.label` (đã là tiếng Việt). Không dựa vào `full` để quyết định nút Đăng ký.

**Lỗi:** `401` chưa đăng nhập; `403` không phải STUDENT / tài khoản bị khóa (`ACCESS_DENIED`). Catalog không bao giờ trả `9407/9409/...`; các mã đó chỉ xuất hiện khi gọi POST.

## 2. `GET /student/courses/available` — `canRequest` chính xác hơn
Cấu trúc response **không đổi**. Giá trị `canRequest` giờ dùng chung quy tắc với POST, nên:
- `requestStatus = "WAITLISTED"` → `canRequest=false` (trước đây vẫn `true`, bấm vào nhận lỗi `9411`).
- Học viên đã đạt giới hạn yêu cầu đang chờ (`9413`) → `canRequest=false` cho mọi khóa.
- Khóa đầy → `canRequest=false` (như cũ).

## 3. Quy tắc đầy chỗ & danh sách chờ (đính chính)
Khi nhiều điều kiện cùng đúng, backend trả lỗi đầu tiên theo thứ tự: `9407` (gói) → `9410` (đóng) → `9409` (đầy) → `9414` (đang học) → `9411` (đã có yêu cầu) → `9413` (giới hạn). Ví dụ khóa đầy mà bạn đã có yêu cầu `PENDING` nhận `9409`.

| Tình huống | `full` | `canRequest` | `POST .../enrollment-requests` |
|---|---|---|---|
| Còn chỗ, chưa có yêu cầu | false | true | 200, `status=PENDING` |
| Đã đầy | true | **false** | **409 `9409`** (từ chối, **không** tạo yêu cầu) |
| Đã có `PENDING`/`WAITLISTED` | tùy | false | 409 `9411` |
| Đang học khóa này | — | — | 409 `9414` |
| Đạt giới hạn yêu cầu chờ | tùy | false | 409 `9413` |
| Khóa đóng/hết hạn đăng ký | tùy | false | 409 `9410` |
| Gói không đủ | tùy | (không có trong `/available`) | 409 `9407` |

- `WAITLISTED` do **hệ thống** gán cho yêu cầu `PENDING` đã gửi khi lớp vừa đầy. Học viên **không tự đăng ký** vào danh sách chờ.
- Admin duyệt thủ công; **không có** tự động đẩy hàng chờ lên khi có chỗ → đừng hiển thị lời hứa "sẽ tự động được nhận".
- Học viên hủy được cả `PENDING` lẫn `WAITLISTED`; người khác hủy hộ nhận `403`.

## 4. Field mới ở `CourseResponse` (admin web, mobile bỏ qua được)
`shortDescription` (≤300 ký tự), `thumbnailUrl` (https), `isFeatured`, `featuredOrder`. Tất cả nullable/mặc định `false`.

## Hành động cần làm phía mobile
- [ ] Home/Explore gọi `GET /student/courses/catalog` thay vì `/available` cho BASIC; hiển thị `cta.label`, điều hướng theo `cta.action`.
- [ ] `UPGRADE_PLAN` mở màn hình gói rồi **tải lại** catalog sau khi thanh toán.
- [ ] Bỏ logic tự suy nút từ `full`/`planEligible`; dùng `cta`.
- [ ] Xử lý `thumbnailUrl == null` bằng ảnh placeholder.
- [ ] Không hiển thị nút "Đăng ký danh sách chờ"; học viên chỉ thấy `WAITLISTED` khi hệ thống đã chuyển yêu cầu của họ.
