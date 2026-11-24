# Thay đổi API cho mobile · đợt sửa lỗi 23/10/2026

> Quy ước chung (base path `/api/v1`, `Authorization: Bearer <access-token>`, body lỗi `ErrorResponse`) như
> [mobile_api.md](../mobile_api.md). Tất cả thay đổi dưới đây đã lên `main` và tự deploy lên server.

## 1. Tóm tắt việc cần làm

| Ưu tiên | Việc | Mục |
|---|---|---|
| **Bắt buộc** | Đổi mật khẩu: lưu cặp token mới trả về | [2.1](#21-đổi--đặt-lại-mật-khẩu) |
| **Bắt buộc** | Đặt lại mật khẩu: gửi JSON body thay cho query string | [2.1](#21-đổi--đặt-lại-mật-khẩu) |
| **Bắt buộc** | Mua gói Google Play: truyền `obfuscatedAccountId` khi mở luồng mua | [2.2](#22-mua-gói-google-play) |
| **Bắt buộc** | Luyện nói: hiển thị lượt nói `SKIPPED` (ghi âm không có tiếng) | [2.3](#23-luyện-nói-lượt-ghi-âm-im-lặng) |
| **Bắt buộc** | Bài tập Đọc / Nghe / Ngữ pháp: nộp lượt làm **đầu tiên** sau khi được giao | [2.4](#24-nộp-bài-tập-lớp) |
| Kiểm tra | Phân trang: `currentPage` của mọi API đều đếm từ 0 | [3.1](#31-phân-trang) |
| Kiểm tra | Bài tập Phát âm / Luyện nói: chỉ nhận kết quả làm sau khi giao, mỗi kết quả nộp một lần | [2.4](#24-nộp-bài-tập-lớp) |
| Kiểm tra | Luyện nói: nút "Thử lại" có giới hạn và trừ hạn mức AI | [3.2](#32-thử-lại-luyện-nói) |
| Kiểm tra | Thông báo: thêm đích mở cho "Đã có điểm", nhắc nộp bài, thông báo lớp | [3.3](#33-đích-mở-của-thông-báo) |
| Kiểm tra | Mã lỗi: vài mã đổi số; 401 / 403 giờ có body JSON | [3.4](#34-mã-lỗi) |
| Kiểm tra | Quên mật khẩu luôn trả 200 | [3.5](#35-quên-mật-khẩu) |
| Kiểm tra | Ảnh tải lên: chỉ JPEG, PNG, WebP | [3.6](#36-ảnh-tải-lên) |
| Kiểm tra | Refresh token không dùng làm Bearer được nữa | [3.7](#37-token) |
| Kiểm tra | Danh sách bài tập ẩn lớp mà gói hiện tại không mở được | [3.8](#38-bài-tập-theo-gói-hiện-tại) |

## 2. Bắt buộc sửa

### 2.1. Đổi / đặt lại mật khẩu

**`POST /auth/change-password`** — body không đổi, **response đổi**: `data` giờ là cặp token mới, cùng dạng với
`/auth/login`.

```json
{
  "success": true,
  "message": "Đổi mật khẩu thành công",
  "data": {
    "accessToken": "eyJ...",
    "refreshToken": "eyJ...",
    "tokenType": "Bearer",
    "expiresIn": 3600,
    "userId": 42,
    "email": "student@example.com",
    "role": "STUDENT"
  }
}
```

App **phải lưu** `data.accessToken` và `data.refreshToken` thay cho cặp cũ: đổi hoặc đặt lại mật khẩu thu hồi mọi
token cũ trên mọi thiết bị, nên nếu không lưu, chính máy vừa đổi mật khẩu sẽ nhận 401 `TOKEN_REVOKED` (1004) ở request
kế tiếp và bị đăng xuất. Nên báo người dùng: "Các thiết bị khác đã bị đăng xuất."

**`POST /auth/reset-password`** — trước nhận `?token=...&newPassword=...` trên query; giờ chỉ nhận **JSON body**:

```http
POST /api/v1/auth/reset-password
Content-Type: application/json

{ "token": "<token trong link email>", "newPassword": "Abc@1234" }
```

- Mật khẩu mới theo đúng quy tắc khi đăng ký: 8–72 ký tự, có chữ hoa, chữ thường, số, một ký tự đặc biệt trong
  `@#$%^&+=!`, không khoảng trắng. Sai quy tắc → 400 `VALIDATION_FAILED` (4000), hiển thị `message`.
- Link hết hạn / sai → 400 `INVALID_RESET_LINK` (1006) như cũ.

### 2.2. Mua gói Google Play

`POST /iap/google/verify` với giao dịch thật (không phải giao dịch test) mà **thiếu** `obfuscatedAccountId` giờ bị từ
chối: 400 `IAP_INVALID_PURCHASE`. Trước đây ai giữ được `purchaseToken` và xác minh trước sẽ nhận gói.

Khi mở luồng mua, truyền giá trị lấy từ `GET /iap/google/products`:

```kotlin
val params = BillingFlowParams.newBuilder()
    .setProductDetailsParamsList(listOf(productDetailsParams))
    .setObfuscatedAccountId(products.obfuscatedAccountId) // từ GET /iap/google/products
    .build()
```

- Giao dịch mua bằng bản app chưa truyền giá trị này sẽ **không khôi phục (restore)** được qua `verify`.

### 2.3. Luyện nói: lượt ghi âm im lặng

Bản ghi không có tiếng nói trước đây làm lượt đó `FAILED` và khoá cả phiên (mọi lượt sau bị `SPEAKING_CONFLICT`). Giờ
lượt đó được bỏ qua:

| Trường của lượt học viên | Giá trị |
|---|---|
| `status` | `"SKIPPED"` |
| `errorCode` | `"SPEAKING_AUDIO_NO_SPEECH"` |
| `evaluationStatus` | `"NOT_APPLICABLE"` |
| `transcriptText` | `""` |

Xuất hiện trong `turns` của SSE `/speaking-session/{id}/stream-response`, `GET /speaking-session/{id}/report` và
`GET /speaking-session/active`.

App cần:

- Hiển thị lượt `SKIPPED` như một gợi ý, không phải lỗi: "Không nghe thấy bạn nói, hãy thử lại", và cho ghi âm lại
  ngay.
- **Không** chờ câu trả lời của AI cho lượt này (AI không trả lời lượt `SKIPPED`), **không** hiện nút "Thử lại" cho
  nó.

Hệ quả khác: lượt `SKIPPED` không tính vào giới hạn số lượt (`studentTurnLimit`) và không vào báo cáo cuối phiên. Kết
thúc phiên khi chỉ có lượt `SKIPPED` → phiên `CANCELLED`, không có báo cáo (giống rời phiên trước khi nói).

### 2.4. Nộp bài tập lớp

`POST /student/courses/{courseId}/assignments/{assignmentId}/submit` với `{ "resultRefId": <id> }` kiểm tra chặt hơn:

| Loại bài (`moduleType`) | `resultRefId` hợp lệ | Sai thì |
|---|---|---|
| `READING`, `LISTENING`, `GRAMMAR` — **bắt buộc sửa** | `attemptId` của lượt nộp **đầu tiên** cho bài đó **sau** khi bài được giao (hoặc sau lần giáo viên đổi nội dung gần nhất) | 400 `ASSIGNMENT_RESULT_NOT_FIRST_ATTEMPT` (9016) |
| `PRONUNCIATION` — kiểm tra | Lượt luyện làm **sau** khi giao bài | 400 `INVALID_REQUEST` (4001) |
| `SPEAKING` — kiểm tra | Phiên luyện nói **bắt đầu sau** khi giao bài, đã `COMPLETED` | 400 `INVALID_REQUEST` (4001) |
| Mọi loại | Kết quả chưa nộp cho một bài tập khác cùng loại | 400 `INVALID_REQUEST` (4001) |

Lý do bài Đọc / Nghe / Ngữ pháp: nộp một lượt sẽ thấy đáp án và giải thích, nên lượt làm lại sau đó không được tính.

App cần:

- Bài Đọc / Nghe / Ngữ pháp: gửi `attemptId` của lượt nộp đầu tiên sau khi được giao, **không** phải lượt mới nhất
  hay điểm cao nhất. Nên báo học viên trước khi làm: "Lần nộp đầu tiên sẽ được tính cho bài tập."
- Màn chọn kết quả để nộp (Phát âm, Luyện nói): chỉ đưa ra kết quả làm sau thời điểm giao bài và chưa dùng cho bài
  khác.
- Mọi lỗi 400 ở trên: hiển thị `message`.

## 3. Cần kiểm tra

### 3.1. Phân trang

Mọi API phân trang giờ dùng một quy ước: tham số `page` gửi lên **và** `currentPage` trong response **đều đếm từ 0**.
Gửi `page=2` thì nhận `currentPage=2`. Các trường `pageSize`, `totalPages`, `totalElements`, `content` không đổi.

API **trước trả `currentPage` từ 1, giờ từ 0**:

| API | Màn hình |
|---|---|
| `GET /student/courses` | Khoá học của tôi |
| `GET /student/assignments`, `GET /student/courses/{courseId}/assignments` | Bài tập |
| Bài nộp của tôi | Bài tập đã nộp |
| `GET /vocabularies/minigames/rounds` | Lịch sử mini-game |
| `GET /skill-exercises/attempts` | Lịch sử bài luyện kỹ năng |

Nếu app đọc `currentPage`:

- trang kế tiếp: `page = currentPage + 1`;
- còn trang: `currentPage + 1 < totalPages`;
- số hiển thị cho người dùng: `currentPage + 1`.

### 3.2. Thử lại luyện nói

`POST /speaking-session/{id}/retry` và `POST /speaking-session/{id}/turns/{turnId}/retry`:

- Mỗi lần gọi trừ **1 lượt** hạn mức AI ngày (gói BASIC; gói trả phí không giới hạn). Hết → 403 `QUOTA_EXCEEDED`
  (6001), xử lý như các API AI khác.
- Mỗi bước xử lý của phiên được gọi tối đa 9 lần (3 lần đầu + 2 lần thử lại). Hết → 409
  `SPEAKING_RETRY_LIMIT_REACHED` (8119): phiên không cứu được. Ẩn nút "Thử lại", gợi ý bắt đầu phiên mới.

### 3.3. Đích mở của thông báo

Thêm `target` (xem [notifications_mobile_guide.md](../../notifications/notifications_mobile_guide.md)) cho các thông báo trước đây không
có:

| Thông báo | `type` | `target` |
|---|---|---|
| Đã có điểm | `GRADE` | `{"route": "ASSIGNMENT", "courseId": 10, "assignmentId": 3}` |
| Nhắc nộp bài do giáo viên gửi | `ASSIGNMENT_DUE` | `{"route": "ASSIGNMENT", "courseId": 10, "assignmentId": 3}` |
| Thông báo gửi cho một lớp | `ANNOUNCEMENT` | `{"route": "COURSE", "courseId": 10}` |

Hai route `ASSIGNMENT` và `COURSE` đã dùng từ trước (nhắc bài tự động, "đã vào lớp"); chỉ cần kiểm tra chạm vào mở
đúng màn.

### 3.4. Mã lỗi

Mọi lỗi đều trả body `ErrorResponse` (`status`, `code`, `message`, `path`, …), kể cả 401 / 403 do token (trước đây
body rỗng):

| Tình huống | HTTP | `code` |
|---|---|---|
| Token sai / hết hạn | 401 | `INVALID_TOKEN` (1003) |
| Token đã bị thu hồi (đổi mật khẩu) | 401 | `TOKEN_REVOKED` (1004) |
| Không gửi token | 401 | `UNAUTHORIZED` (1007) |
| Không đủ quyền | 403 | `ACCESS_DENIED` (1005) |

Mã **đổi số** (trước trùng với mã khác):

| Lỗi | Mã cũ | Mã mới |
|---|---|---|
| Thiếu tham số bắt buộc | 4002 | 4004 `MISSING_PARAMETER` |
| Sai kiểu tham số | 4003 | 4005 `PARAMETER_TYPE_MISMATCH` |
| File vượt giới hạn upload của server | 5011 | 4009 `FILE_TOO_LARGE` (HTTP 413) |

4002 / 4003 / 5011 vẫn tồn tại nhưng chỉ còn nghĩa: ảnh không hợp lệ / audio không hợp lệ / audio quá 5 MB.

Kiểm tra app không so sánh `code == 4002 / 4003 / 5011` cho các trường hợp trên.

### 3.5. Quên mật khẩu

`POST /auth/forgot-password` luôn trả 200 với `message` "Nếu email đã đăng ký, hướng dẫn đặt lại mật khẩu đã được gửi
tới email đó", kể cả email chưa đăng ký hoặc tài khoản Google (không gửi email). Trước đây trả 404
`USER_NOT_FOUND` / 400 `GOOGLE_PASSWORD_RESET_NOT_ALLOWED`. Nếu app dựa vào hai lỗi đó để báo "email chưa đăng ký" /
"tài khoản Google" thì bỏ đi, hiển thị `message` trả về.

### 3.6. Ảnh tải lên

Ảnh đại diện và các ảnh khác chỉ nhận **JPEG, PNG, WebP** (WebP trước đây luôn bị từ chối). Loại khác (GIF, HEIC,
SVG…) → 400 `INVALID_IMAGE_FILE` (4002). Nên lọc ở bộ chọn ảnh và chuyển HEIC sang JPEG trước khi gửi.

### 3.7. Token

- Chỉ **access token** dùng được trong `Authorization: Bearer`. Gửi refresh token làm Bearer → 401 `INVALID_TOKEN`.
  Refresh token chỉ dùng cho `POST /auth/refresh-token`.
- Endpoint thử `POST /notifications/test-send` đã bị xoá (404).

### 3.8. Bài tập theo gói hiện tại

Khi gói hết hạn hoặc hạ gói, bài tập của lớp yêu cầu gói cao hơn không còn hiện trong `GET /student/assignments`
(mọi bộ lọc), trong mục bài tập của `GET /recommendations/today` và trong `activeAssignments` ở màn chủ đề từ vựng.
Trước đây vẫn hiện, chạm vào bị 409 `STUDENT_PLAN_TOO_LOW`. Gia hạn xong thì bài hiện lại. Không đổi API.
