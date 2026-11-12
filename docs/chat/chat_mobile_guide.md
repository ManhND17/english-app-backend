# Hướng dẫn tích hợp Chat Giáo viên – Học viên (Pro Max) cho Mobile & Web

> **Tài liệu tham chiếu:**
> - Thiết kế hệ thống: [teacher_student_chat_design.md](teacher_student_chat_design.md)
> - Quy ước API chung: [mobile_api.md](../mobile_api.md)
> - Tích hợp thông báo & Push FCM: [notifications_mobile_guide.md](../notifications_mobile_guide.md)
> - Nghiệp vụ lớp học: [classroom_mobile_guide.md](../classroom_mobile_guide.md)
>
> Base path: `/api/v1`  
> Xác thực REST: `Authorization: Bearer <access-token>`  
> Xác thực WebSocket: Single-use ticket qua query parameter `?ticket=<ticket>`

---

## 1. Tổng quan kiến trúc & Nghiệp vụ

Tính năng Chat là **đặc quyền độc quyền dành cho học viên đăng ký gói `PRO_MAX`** và đang tham gia lớp học Pro Max của giáo viên phụ trách.

```
┌────────────────────────────────────────────────────────────────────────┐
│                          KIẾN TRÚC HYBRID                              │
│                                                                        │
│  [Mobile / Web Client]                                                 │
│       │                                                                │
│       ├── (1) Gửi tin, lấy danh bạ, lấy lịch sử (REST)                 │
│       │        ──▶ POST/GET /api/v1/chat/... ──▶ Postgres DB           │
│       │                                               │                │
│       │                                       (sau transaction commit) │
│       │                                               ▼                │
│       │                                      Redis Pub/Sub             │
│       │                                               │                │
│       ├── (2) Nhận tin realtime khi App mở (WS)       ▼                │
│       │        ◀── wss://.../api/v1/ws ◀── RealtimePublisher           │
│       │                                                                │
│       └── (3) Nhận thông báo khi App đóng (FCM)                        │
│                ◀── FCM Push Notification ◀── ChatNotificationService   │
└────────────────────────────────────────────────────────────────────────┘
```

### Nguyên tắc nghiệp vụ cốt lõi:
1. **Kiểm tra quyền ở mọi thao tác (`ChatAccessService`)**:
   - Học viên phải có gói `PRO_MAX` còn hạn.
   - Học viên đang có trạng thái `ACTIVE` trong một lớp Pro Max đang hoạt động (`isActive = true`, chưa qua `endDate`) do giáo viên đó giảng dạy.
2. **Một luồng hội thoại duy nhất cho mỗi cặp `(student, teacher)`**:
   - Dù học viên học nhiều lớp của cùng một giáo viên, tin nhắn vẫn gom chung trong một luồng duy nhất (`chat_conversations`).
3. **Chế độ chỉ đọc (`readOnly = true`)**:
   - Khi khóa học Pro Max kết thúc hoặc học viên hết hạn gói/rời lớp, cuộc trò chuyện **chuyển sang chỉ đọc**.
   - Học viên và giáo viên vẫn có thể xem lại toàn bộ lịch sử trò chuyện cũ, nhưng thao tác gửi tin nhắn mới sẽ bị chặn với mã lỗi `9457` (`CONVERSATION_READ_ONLY`).
4. **Gửi tin nhắn qua REST, nhận tin qua WebSocket**:
   - Gửi tin qua REST đảm bảo tính nhất quán (idempotency qua `clientMessageId`), khóa bi quan chống race-condition, kiểm tra rate limit (tối đa 20 tin/phút).
   - WebSocket chỉ đóng vai trò đẩy sự kiện từ server về client (server-to-client). Nếu mất kết nối WebSocket, client vẫn gửi được tin qua REST và lấy bù tin nhắn khi kết nối lại.
5. **Thông báo đẩy thông minh (FCM)**:
   - Chỉ bắn FCM push khi người nhận **offline** (không có phiên WebSocket đang hoạt động).
   - Gom nhóm thông báo bằng collapse key `chat-{conversationId}` và **không ghi vào hộp thư thông báo in-app** để tránh rác hộp thư.

---

## 2. Bảng tổng hợp API

| Endpoint | Method | Chức năng | Mô tả & Lưu ý |
|---|---|---|---|
| `/api/v1/chat/contacts` | `GET` | Lấy danh bạ chat | Học viên thấy danh sách GV các lớp Pro Max; GV thấy danh sách HV Pro Max đang học. |
| `/api/v1/chat/conversations` | `POST` | Mở/Tạo hội thoại | Body `{ counterpartId }`. Idempotent: nếu đã có hội thoại thì trả về hội thoại hiện tại. |
| `/api/v1/chat/conversations` | `GET` | Danh sách hội thoại | Phân trang `page`, `size`. Sắp xếp theo tin nhắn mới nhất giảm dần. |
| `/api/v1/chat/conversations/{id}/messages` | `GET` | Lịch sử tin nhắn | Cursor pagination: `before` (lấy tin cũ hơn), `after` (lấy tin mới hơn), `size`. |
| `/api/v1/chat/conversations/{id}/messages` | `POST` | Gửi tin nhắn | Body `{ clientMessageId, content, attachmentUrl }`. Rate limit 20 tin/phút. |
| `/api/v1/chat/conversations/{id}/read` | `POST` | Đánh dấu đã đọc | Body `{ lastReadMessageId }`. Cập nhật con trỏ đọc của người dùng. |
| `/api/v1/chat/unread-count` | `GET` | Tổng tin chưa đọc | Trả về tổng số tin nhắn chưa đọc của người dùng hiện tại (hiển thị badge). |
| `/api/v1/realtime/ticket` | `POST` | Lấy vé WebSocket | Vé có hiệu lực 30s, dùng 1 lần để handshake kết nối WebSocket `/api/v1/ws`. |

---

## 3. Chi tiết Contract & DTO

### 3.1 Danh bạ chat (`GET /api/v1/chat/contacts`)

Trả về danh sách những người mà người dùng hiện tại có thể nhắn tin.

**Response `200 OK`:**
```json
{
  "success": true,
  "message": "Thành công",
  "data": [
    {
      "id": 15,
      "fullName": "Thầy John Smith",
      "email": "john.smith@example.com",
      "avatarUrl": "https://res.cloudinary.com/demo/image/upload/avatar.jpg",
      "role": "TEACHER",
      "activeCourses": [
        {
          "id": 5,
          "name": "Tiếng Anh Giao Tiếp Pro Max K01"
        }
      ],
      "canChat": true,
      "cannotChatReason": null
    }
  ]
}
```

> **Giải thích trường:**
> - `canChat`: `true` nếu hiện tại được phép gửi tin nhắn; `false` nếu đã bị khóa (chỉ xem lại lịch sử).
> - `cannotChatReason`: `PLAN_REQUIRED` (học viên chưa nâng cấp gói Pro Max) hoặc `NOT_ALLOWED` (không có lớp Pro Max đang hoạt động chung).

---

### 3.2 Mở hoặc tạo hội thoại (`POST /api/v1/chat/conversations`)

Dùng khi bấm vào một người trong danh bạ hoặc bấm nút "Nhắn tin cho giáo viên" từ màn hình chi tiết lớp học.

**Request Body:**
```json
{
  "counterpartId": 15
}
```

**Response `201 Created`:**
```json
{
  "success": true,
  "message": "Thành công",
  "data": {
    "id": 1,
    "student": {
      "id": 102,
      "fullName": "Nguyễn Văn A",
      "avatarUrl": "https://..."
    },
    "teacher": {
      "id": 15,
      "fullName": "Thầy John Smith",
      "avatarUrl": "https://..."
    },
    "lastMessage": {
      "id": 88,
      "senderId": 15,
      "content": "Chào em, bài tập tuần này em làm rất tốt!",
      "createdAt": "2026-11-12T14:20:00"
    },
    "studentLastReadId": 88,
    "teacherLastReadId": 88,
    "lastMessageAt": "2026-11-12T14:20:00",
    "readOnly": false,
    "canChat": true,
    "cannotChatReason": null,
    "unreadCount": 0
  }
}
```

---

### 3.3 Danh sách cuộc trò chuyện (`GET /api/v1/chat/conversations?page=0&size=20`)

**Response `200 OK` (`PageResponse<ChatConversationResponse>`):**
```json
{
  "success": true,
  "message": "Thành công",
  "data": {
    "currentPage": 0,
    "pageSize": 20,
    "totalPages": 1,
    "totalElements": 1,
    "content": [
      {
        "id": 1,
        "student": { "id": 102, "fullName": "Nguyễn Văn A", "avatarUrl": "..." },
        "teacher": { "id": 15, "fullName": "Thầy John Smith", "avatarUrl": "..." },
        "lastMessage": {
          "id": 88,
          "senderId": 15,
          "content": "Chào em...",
          "createdAt": "2026-11-12T14:20:00"
        },
        "studentLastReadId": 88,
        "teacherLastReadId": 85,
        "lastMessageAt": "2026-11-12T14:20:00",
        "readOnly": false,
        "canChat": true,
        "cannotChatReason": null,
        "unreadCount": 2
      }
    ]
  }
}
```

---

### 3.4 Lấy lịch sử tin nhắn (`GET /api/v1/chat/conversations/{id}/messages`)

Hỗ trợ lấy tin nhắn phân trang dạng cursor:
- **Tải lịch sử ban đầu**: Gọi không truyền tham số `before`/`after` (hoặc chỉ truyền `size=30`) -> Trả về 30 tin nhắn mới nhất, sắp xếp theo thời gian tăng dần (`createdAt ASC`) để render trực tiếp từ trên xuống dưới màn hình.
- **Cuộn lên để tải tin cũ hơn (Load earlier)**: Truyền `before={id_tin_nhắn_nhỏ_nhất_đang_hiển_thị}`.
- **Lấy bù tin mới khi Reconnect WebSocket (Backfill)**: Truyền `after={id_tin_nhắn_lớn_nhất_đang_hiển_thị}`.

**Response `200 OK` (`List<ChatMessageResponse>`):**
```json
{
  "success": true,
  "message": "Thành công",
  "data": [
    {
      "id": 87,
      "conversationId": 1,
      "senderId": 102,
      "senderName": "Nguyễn Văn A",
      "senderAvatarUrl": "https://...",
      "clientMessageId": "a1b2c3d4-e5f6-7a8b-9c0d-1e2f3a4b5c6d",
      "content": "Thầy ơi cho em hỏi câu 3 bài tập tuần 2 với ạ.",
      "attachmentUrl": null,
      "createdAt": "2026-11-12T14:15:30",
      "isMine": true,
      "isReadByCounterpart": true
    },
    {
      "id": 88,
      "conversationId": 1,
      "senderId": 15,
      "senderName": "Thầy John Smith",
      "senderAvatarUrl": "https://...",
      "clientMessageId": "f9e8d7c6-b5a4-3210-fedc-ba9876543210",
      "content": "Chào em, bài tập tuần này em làm rất tốt!",
      "attachmentUrl": "https://res.cloudinary.com/demo/image/upload/solution.png",
      "createdAt": "2026-11-12T14:20:00",
      "isMine": false,
      "isReadByCounterpart": false
    }
  ]
}
```

> **Ghi chú về cờ tiện ích:**
> - `isMine`: `true` nếu tin nhắn do chính user hiện tại gửi (tiện render bóng chat bên phải/trái).
> - `isReadByCounterpart`: `true` nếu đối phương đã đọc qua tin nhắn này (dựa trên `lastReadId` của đối phương).

---

### 3.5 Gửi tin nhắn (`POST /api/v1/chat/conversations/{id}/messages`)

**Request Body:**
```json
{
  "clientMessageId": "a1b2c3d4-e5f6-7a8b-9c0d-1e2f3a4b5c6d",
  "content": "Dạ em hiểu rồi, em cảm ơn thầy ạ!",
  "attachmentUrl": null
}
```

**Ràng buộc validation:**
- `clientMessageId`: Bắt buộc, định dạng UUID v4 do client tự tạo. Server dùng trường này để chống gửi đúp (idempotent). Nếu gửi lại cùng `clientMessageId`, server trả về tin nhắn đã lưu trước đó thay vì tạo mới.
- `content`: Tối đa 2000 ký tự. Ít nhất một trong hai trường `content` hoặc `attachmentUrl` phải có nội dung.
- `attachmentUrl`: Link ảnh/file đã upload lên Cloudinary (`https://res.cloudinary.com/...`).

**Response `201 Created` (`ChatMessageResponse`):**
```json
{
  "success": true,
  "message": "Thành công",
  "data": {
    "id": 89,
    "conversationId": 1,
    "senderId": 102,
    "senderName": "Nguyễn Văn A",
    "senderAvatarUrl": "https://...",
    "clientMessageId": "a1b2c3d4-e5f6-7a8b-9c0d-1e2f3a4b5c6d",
    "content": "Dạ em hiểu rồi, em cảm ơn thầy ạ!",
    "attachmentUrl": null,
    "createdAt": "2026-11-12T14:22:15",
    "isMine": true,
    "isReadByCounterpart": false
  }
}
```

---

### 3.6 Đánh dấu đã đọc (`POST /api/v1/chat/conversations/{id}/read`)

Gọi khi người dùng mở màn hình chat hoặc cuộn tới tin nhắn mới. Con trỏ đọc chỉ tăng đơn điệu (gửi `lastReadMessageId` nhỏ hơn giá trị hiện tại sẽ bị bỏ qua).

**Request Body:**
```json
{
  "lastReadMessageId": 89
}
```

**Response `200 OK`:**
```json
{
  "success": true,
  "message": "Đánh dấu đã đọc thành công",
  "data": null
}
```

---

### 3.7 Tổng tin chưa đọc (`GET /api/v1/chat/unread-count`)

Dùng để hiển thị badge số lượng tin chưa đọc trên thanh điều hướng hoặc icon chat.

**Response `200 OK`:**
```json
{
  "success": true,
  "message": "Thành công",
  "data": {
    "unreadCount": 3
  }
}
```

---

## 4. Tích hợp WebSocket Realtime

WebSocket được dùng để nhận tin nhắn mới và cập nhật trạng thái "đã đọc" ngay lập tức mà không cần polling liên tục.

### 4.1 Quy trình kết nối (Handshake qua Ticket)

Do trình duyệt và thư viện WebSocket client không thể gửi header `Authorization: Bearer <token>` tiêu chuẩn khi kết nối WS, đồng thời không được đưa token bí mật lên query string (tránh lộ vào log hệ thống), hệ thống sử dụng cơ chế **One-time Ticket**:

```
Client                             Backend
  │                                   │
  │── (1) POST /api/v1/realtime/ticket ──▶ (Có Bearer JWT)
  │◀── 200 { ticket, expiresIn: 30 } ──│ (Cấp vé 1 lần, TTL 30s)
  │                                   │
  │── (2) Mở WebSocket:               │
  │   wss://host/api/v1/ws?ticket=... ─▶ (Thu hồi vé ngay, bind userId)
  │◀── 101 Switching Protocols ───────│
  │                                   │
```

**Chi tiết Bước 1:**
- Gọi `POST /api/v1/realtime/ticket` (header `Authorization: Bearer <jwt>`).
- Nhận response:
  ```json
  {
    "success": true,
    "data": {
      "ticket": "9426fdf2-d273-455b-b997-15104d55b0a1",
      "expiresInSeconds": 30
    }
  }
  ```

**Chi tiết Bước 2:**
- Kết nối tới: `wss://<domain>/api/v1/ws?ticket=9426fdf2-d273-455b-b997-15104d55b0a1` (hoặc `ws://localhost:8080/api/v1/ws?ticket=...` khi dev local).

---

### 4.2 Giữ kết nối (Heartbeat & Ping/Pong)

- Server duy trì ping/heartbeat định kỳ mỗi **25 giây**.
- Client có thể phản hồi pong frame tiêu chuẩn (hoặc gửi message chuỗi text `"pong"`).
- Khi kết nối còn sống, server tự động duy trì key trạng thái online trong Redis (`realtime:online:{userId}`) để bỏ qua push FCM.

---

### 4.3 Định dạng sự kiện nhận từ Server

Server gửi xuống các frame văn bản dạng JSON envelope:

#### A. Sự kiện tin nhắn mới (`chat.message`)
Được bắn khi đối phương vừa gửi một tin nhắn mới:
```json
{
  "eventId": "e93a6125-3b9e-4a6c-94d3-11bb9e54a0f1",
  "type": "chat.message",
  "sentAt": "2026-11-12T14:22:15",
  "targetUserId": 102,
  "data": {
    "conversationId": 1,
    "message": {
      "id": 89,
      "conversationId": 1,
      "senderId": 15,
      "senderName": "Thầy John Smith",
      "senderAvatarUrl": "https://...",
      "clientMessageId": "a1b2c3d4-...",
      "content": "Dạ em hiểu rồi, em cảm ơn thầy ạ!",
      "attachmentUrl": null,
      "createdAt": "2026-11-12T14:22:15",
      "isMine": false,
      "isReadByCounterpart": false
    }
  }
}
```

> **Xử lý trên Client:**
> 1. Kiểm tra `conversationId`. Nếu người dùng đang mở đúng màn hình cuộc trò chuyện này:
>    - Thêm tin nhắn vào danh sách tin nhắn hiển thị.
>    - Tự động gọi `POST /api/v1/chat/conversations/{id}/read` với `lastReadMessageId = message.id`.
> 2. Nếu người dùng đang ở màn hình danh sách hội thoại hoặc màn hình khác:
>    - Tăng `unreadCount` của hội thoại tương ứng lên +1.
>    - Cập nhật dòng xem trước tin nhắn mới nhất (`lastMessage`).

#### B. Sự kiện đối phương đã đọc (`chat.read`)
Được bắn khi đối phương vừa mở xem tin nhắn:
```json
{
  "eventId": "f120aa22-5401-447a-9db1-182379d71c45",
  "type": "chat.read",
  "sentAt": "2026-11-12T14:22:30",
  "targetUserId": 102,
  "data": {
    "conversationId": 1,
    "userId": 15,
    "lastReadMessageId": 89
  }
}
```

> **Xử lý trên Client:**
> - Cập nhật trạng thái tin nhắn trong danh sách hiển thị: Tất cả tin nhắn có `id <= lastReadMessageId` của chính mình chuyển sang trạng thái "Đã đọc" (`isReadByCounterpart = true`).

---

### 4.4 Chiến lược Reconnect & Backfill (Bù tin nhắn khi mất mạng)

Khi thiết bị tắt màn hình, chuyển mạng Wi-Fi/4G hoặc mất sóng, WebSocket sẽ bị ngắt. Client cần xử lý theo luồng:

1. **Lắng nghe sự kiện `onClose` / `onError` của WebSocket.**
2. **Thực hiện Exponential Backoff Reconnect:** Thử kết nối lại sau 1s, 2s, 4s, tối đa 30s.
3. Mỗi lần kết nối lại:
   - Gọi lại `POST /api/v1/realtime/ticket` để lấy ticket mới.
   - Mở kết nối WebSocket mới.
4. **Lấy bù tin nhắn bị lỡ (Backfill):**
   - Nếu đang mở màn hình chat của cuộc trò chuyện `{id}`:
     - Lấy ID tin nhắn mới nhất đang có trên màn hình (`lastKnownId`).
     - Gọi `GET /api/v1/chat/conversations/{id}/messages?after={lastKnownId}`.
     - Nối thêm các tin nhắn mới nhận được vào danh sách hiển thị.

---

## 5. Tích hợp Thông báo đẩy (FCM Push Notification)

Khi người dùng **không mở app** hoặc **không có kết nối WebSocket**, server tự động gửi thông báo đẩy qua Firebase Cloud Messaging (FCM).

### Payload Data của FCM:
```json
{
  "route": "CHAT",
  "conversationId": "1",
  "senderId": "15"
}
```

### Cách xử lý trên Mobile Client:
1. **Khi app đang ở background / bị kill**:
   - Hệ điều hành hiển thị thông báo với tiêu đề là tên người gửi và nội dung tin nhắn.
   - Do có `collapse_key = "chat-1"`, các tin nhắn mới từ cùng một cuộc trò chuyện sẽ tự động gom đè thông báo cũ trên khay thông báo, không gây tràn màn hình.
2. **Khi người dùng chạm vào thông báo**:
   - Đọc payload `route == "CHAT"` và lấy `conversationId`.
   - Điều hướng trực tiếp người dùng vào màn hình Chat của cuộc trò chuyện đó (`conversationId: 1`).

---

## 6. Danh mục Mã lỗi (Error Codes) & Xử lý UI

| Mã HTTP | Mã code | Error Code | Ý nghĩa | Hành động trên Client / UI |
|---|---|---|---|---|
| `403` | `9451` | `CHAT_PLAN_REQUIRED` | Học viên chưa đăng ký gói Pro Max | Hiển thị modal/banner giới thiệu nâng cấp gói Pro Max (`route: SUBSCRIPTION`). |
| `403` | `9452` | `CHAT_NOT_ALLOWED` | Không đủ điều kiện chat (sai role hoặc không học chung lớp) | Thông báo: "Bạn không có quyền nhắn tin với người dùng này". |
| `404` | `9453` | `CHAT_CONVERSATION_NOT_FOUND` | Hội thoại không tồn tại hoặc user không phải thành viên | Báo lỗi và quay lại danh sách cuộc trò chuyện. |
| `400` | `9454` | `CHAT_MESSAGE_INVALID` / `CHAT_MESSAGE_TOO_LONG` / `CHAT_ATTACHMENT_INVALID` | Tin nhắn rỗng, vượt quá 2000 ký tự hoặc URL ảnh sai | Validate chặn ngay tại client; nếu server báo về thì hiển thị toast lỗi cụ thể. |
| `429` | `9455` | `CHAT_RATE_LIMIT` | Gửi quá nhanh (>20 tin/phút) | Hiển thị toast cảnh báo: "Bạn đang gửi tin nhắn quá nhanh, vui lòng chờ giây lát". |
| `401` | `9456` | `REALTIME_TICKET_INVALID` | Vé WebSocket sai, hết hạn (>30s) hoặc đã dùng | Lấy lại vé mới qua `/api/v1/realtime/ticket` và thử lại kết nối. |
| `403` | `9457` | `CONVERSATION_READ_ONLY` | Khóa học đã kết thúc, hội thoại chuyển sang chỉ đọc | **Khóa ô nhập liệu (disable input/send button)**, hiển thị dải thông báo màu xám: *"Khóa học đã kết thúc. Cuộc trò chuyện đã chuyển sang chế độ chỉ đọc."* |

---

## 7. Khuyến nghị triển khai UI / UX (Best Practices)

1. **Gửi tin nhắn lạc quan (Optimistic UI)**:
   - Khi người dùng bấm nút Gửi:
     - Tạo ngay một tin nhắn tạm trên UI với trạng thái `SENDING` (icon đồng hồ nhỏ / mờ nhẹ).
     - Tạo `clientMessageId = uuidv4()`.
     - Gọi `POST /api/v1/chat/conversations/{id}/messages`.
     - Khi API thành công: Cập nhật tin nhắn với `id` thật từ server và đổi trạng thái thành `SENT`.
     - Nếu lỗi (mất mạng): Đổi trạng thái thành `FAILED` kèm nút "Thử lại" (gửi lại đúng `clientMessageId` cũ để an toàn).
2. **Quản lý con trỏ đọc (`markRead`)**:
   - Sử dụng debounce (khoảng 500ms - 1s) khi người dùng đang cuộn nhanh để tránh spam API `POST /read`.
   - Chỉ gọi `markRead` khi tin nhắn mới nhất hiển thị trên màn hình có ID lớn hơn `lastReadMessageId` hiện tại của người dùng.
3. **Upload ảnh đính kèm**:
   - Client upload ảnh lên Cloudinary qua API upload có sẵn của hệ thống trước (`/api/v1/upload/...`), lấy về URL `https://res.cloudinary.com/...` rồi mới truyền vào `attachmentUrl` của `SendMessageRequest`.

