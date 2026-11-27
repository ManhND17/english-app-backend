# Chat học sinh – giáo viên · Thiết kế

> Phạm vi: Backend (DB + API + nền WebSocket dùng chung). Không mô tả giao diện mobile/web.
> Liên quan: [course_plan_tiers.md](../course/course_plan_tiers.md) (gói khóa học), [notifications_mobile_guide.md](../notifications/notifications_mobile_guide.md) (FCM).
> Các con số là giá trị mặc định của cấu hình, đổi được qua biến môi trường.

**Đề xuất chốt (2026-11-07):**
- Chat là quyền lợi của **khóa học Pro Max** (quyền lợi đi theo loại khóa học, xem [weekly_course_design.md](../course/weekly_course/weekly_course_design.md) mục 2): học viên của khóa học Pro Max (bắt buộc có gói `PRO_MAX` còn hạn) chat với giáo viên của khóa học đó.
- Chỉ chat với giáo viên của một khóa học đang hoạt động mà học sinh là thành viên `ACTIVE`.
- REST là nguồn dữ liệu chính, WebSocket chỉ để đẩy sự kiện realtime, FCM để báo khi app đóng.

---

## 1. Ý tưởng giải pháp

```
Mobile/Web ──REST──▶ ChatController ──▶ ChatService ──▶ Postgres (chat_conversations, chat_messages)
                                             │ sau commit
                                             ▼
                                      RealtimePublisher.sendToUser(userId, event)
                                             │ Redis pub/sub (mọi instance)
                         ┌───────────────────┴───────────────────┐
                         ▼                                       ▼
              Người nhận đang mở WebSocket          Người nhận offline
              → nhận sự kiện chat.message           → FCM push (không lưu vào danh sách thông báo)
```

**Nguyên tắc:**
1. **Gửi tin qua REST, không gửi qua WebSocket.** Kiểm tra quyền, idempotency, lưu DB và mã lỗi đi theo đúng một đường giống các API khác. Mất WebSocket thì vẫn gửi được.
2. **WebSocket chỉ đẩy sự kiện một chiều (server → client)** và là kênh "best-effort". Mỗi lần kết nối lại, client gọi `GET .../messages?after={lastId}` để lấy bù, nên không mất tin.
3. **Kiểm tra quyền ở mỗi request**, giống [course_plan_tiers.md](../course/course_plan_tiers.md) mục 6: gói hết hạn thì request kế tiếp bị chặn, gia hạn thì mở lại ngay. Không cần job.
4. **Một hội thoại cho mỗi cặp (học sinh, giáo viên)**, không tách theo khóa học: học sinh học nhiều khóa học của cùng giáo viên vẫn chỉ có một luồng chat.
5. **Mất quyền thì hội thoại chuyển sang chỉ đọc**: lịch sử vẫn xem được, không gửi tin mới.
6. **Nền WebSocket không biết gì về chat.** Nó chỉ có `sendToUser(userId, event)`, để các module khác (thông báo, khóa học, luyện nói) dùng lại.

## 2. Điều kiện được chat

`ChatAccessService.canChat(studentId, teacherId)` trả `true` khi đủ tất cả:

| # | Điều kiện | Lấy từ |
|---|---|---|
| 1 | Học sinh có role `STUDENT`, giáo viên có role `TEACHER` | `users.role` |
| 2 | Gói hiện tại của học sinh bao gồm `PRO_MAX` | `PlanAccessService.currentPlan(studentId).covers(PlanName.PRO_MAX)` (gói `ACTIVE` và `end_date > now`) |
| 3 | Học sinh là thành viên `ACTIVE` của ít nhất một khóa học **loại `PRO_MAX`** (`courses.required_plan = PRO_MAX`), **đang hoạt động** và **chưa kết thúc** (`status <> ENDED`), do giáo viên đó dạy | Truy vấn mới trong `CourseStudentRepository` (lọc theo loại khóa học, `is_active`, `status`) |

- Học viên Pro Max học khóa học Premium **không** được chat với giáo viên khóa học đó (quyền lợi theo loại khóa học). Giáo viên không cần gói.
- Khóa kết thúc thì hội thoại chuyển chỉ đọc.
- Gửi tin (cả hai phía) và tạo hội thoại đều yêu cầu `canChat = true`.
- Xem danh sách và lịch sử hội thoại chỉ yêu cầu là người trong hội thoại (xem nguyên tắc 5).
- Admin không tham gia chat ở bản đầu (xem mục 10).

## 3. Dữ liệu (Flyway `V103__chat.sql`)

### 3.1 Bảng `chat_conversations` 🆕

| Cột | Kiểu | Ý nghĩa |
|---|---|---|
| `id` | bigint, PK | |
| `student_id` | bigint, FK `users` | Học sinh |
| `teacher_id` | bigint, FK `users` | Giáo viên |
| `last_message_id` | bigint, null | Tin mới nhất, để sắp xếp và hiển thị dòng xem trước |
| `last_message_at` | timestamp, null | Thời điểm tin mới nhất |
| `student_last_read_id` | bigint, mặc định 0 | Tin cuối học sinh đã đọc |
| `teacher_last_read_id` | bigint, mặc định 0 | Tin cuối giáo viên đã đọc |
| `created_at` | timestamp | |

- **Ràng buộc:** `UNIQUE (student_id, teacher_id)`, để tạo hội thoại là idempotent.
- **Index:** `(student_id, last_message_at DESC)` và `(teacher_id, last_message_at DESC)` cho danh sách hội thoại của mỗi người.

### 3.2 Bảng `chat_messages` 🆕

| Cột | Kiểu | Ý nghĩa |
|---|---|---|
| `id` | bigint identity, PK | Tăng dần, dùng làm con trỏ phân trang và để lấy bù tin |
| `conversation_id` | bigint, FK `chat_conversations` (`ON DELETE CASCADE`) | |
| `sender_id` | bigint, FK `users` | Người gửi |
| `client_message_id` | uuid | Do client sinh. Gửi lại cùng giá trị thì trả về tin đã có, không tạo trùng |
| `content` | text | Nội dung, tối đa `chat.message-max-length` ký tự |
| `attachment_url` | varchar(1000), null | Ảnh đã upload qua `POST /api/v1/upload-image` (giai đoạn 3) |
| `created_at` | timestamp | |

- **Ràng buộc:** `UNIQUE (sender_id, client_message_id)`.
- **Index:** `(conversation_id, id DESC)` cho lịch sử và đếm tin chưa đọc.
- **Đếm tin chưa đọc của một người:** số tin có `id > my_last_read_id` và `sender_id <> me`. Đếm dựa trên index trên, không cần bảng riêng.

### 3.3 Enum và code

| Thành phần | Thay đổi |
|---|---|
| `NotificationType` | ✏️ thêm `CHAT_MESSAGE` |
| Route thông báo | ✏️ thêm `CHAT` với `target = {route: "CHAT", conversationId}` |
| Entity | 🆕 `ChatConversation`, `ChatMessage` (package `entity/chat`) |

## 4. API REST

Tất cả nằm dưới `/api/v1/chat`, cần đăng nhập, trả về `ApiResponse`. `@PreAuthorize("hasAnyRole('STUDENT','TEACHER')")`.

| # | Method + đường dẫn | Mô tả | Quy tắc |
|---|---|---|---|
| 4.1 | `GET /contacts` | Học sinh: các giáo viên của khóa học mình đang học. Giáo viên: học sinh của các khóa học mình dạy. Mỗi người có cờ `canChat` | Học sinh chưa có `PRO_MAX` vẫn thấy danh sách, nhưng `canChat=false` và có `reason=PLAN_REQUIRED` để app mời nâng cấp |
| 4.2 | `POST /conversations` body `{counterpartId}` | Lấy hoặc tạo hội thoại với người kia | Yêu cầu `canChat`. Gọi lại trả về hội thoại cũ |
| 4.3 | `GET /conversations?page&size` | Danh sách hội thoại, mới nhất trước: người kia, tin cuối, `unreadCount`, `canSend` | `PageResponse`. `canSend` tính lại theo mục 2 |
| 4.4 | `GET /conversations/{id}/messages?before={id}&size=30` | Lịch sử cũ hơn một tin (cuộn lên) | Chỉ người trong hội thoại. `size` tối đa `chat.page-size-max` |
| 4.5 | `GET /conversations/{id}/messages?after={id}` | Tin mới hơn một tin (lấy bù sau khi kết nối lại) | Trả tối đa `size` tin, kèm `hasMore` |
| 4.6 | `POST /conversations/{id}/messages` body `{clientMessageId, content, attachmentUrl?}` | Gửi tin, trả về tin đã lưu (201) | Yêu cầu `canChat`. Idempotent theo `clientMessageId`. Giới hạn tốc độ (mục 7) |
| 4.7 | `POST /conversations/{id}/read` body `{lastReadMessageId}` | Đánh dấu đã đọc tới tin này | Chỉ tăng, không giảm. Đẩy sự kiện `chat.read` cho người kia |
| 4.8 | `GET /unread-count` | Tổng số tin chưa đọc, cho badge | |
| 4.9 | `POST /api/v1/realtime/ticket` | Lấy vé kết nối WebSocket (mục 5.2) | Mọi người dùng đã đăng nhập. Không riêng cho chat |

**Khi gửi tin (4.6), trong một transaction:**
1. Khóa dòng hội thoại.
2. Kiểm tra `canChat` và giới hạn tốc độ.
3. Lưu tin, cập nhật `last_message_*`.
4. Coi như người gửi đã đọc tin của mình (`*_last_read_id = id`).

Sau khi commit:
- đẩy `chat.message` cho cả hai người, để thiết bị khác của người gửi cũng thấy tin;
- gửi FCM cho người nhận (mục 6).

## 5. Nền WebSocket dùng chung

**Có nên xây nền dùng chung không: nên, với điều kiện giữ thật mỏng.** Nền chỉ lo kết nối, xác thực, giữ kết nối sống và đưa sự kiện tới đúng người. Không có logic nghiệp vụ, không nhận lệnh nghiệp vụ từ client. Sau chat có thể dùng lại cho:
- badge thông báo realtime;
- thông báo của khóa học (bài tập mới, điểm);
- thay SSE của luyện nói về sau, nếu cần.

### 5.1 Lựa chọn kỹ thuật

| Phương án | Ưu | Nhược | Chọn |
|---|---|---|---|
| **WebSocket thuần (`spring-boot-starter-websocket`, `TextWebSocketHandler`) + gói JSON tự định nghĩa** | Đơn giản, client Flutter/web chỉ cần WebSocket chuẩn. Mỗi người dùng có một "kênh riêng" ngầm định, không cần subscribe | Tự viết heartbeat và registry (ít code) | ✅ |
| STOMP + simple broker | Có topic, subscribe sẵn | Nhiều instance cần broker relay (RabbitMQ) hoặc tự fan-out. Client phải có thư viện STOMP. Thừa tính năng khi chỉ đẩy theo người dùng | |
| Dịch vụ ngoài (Azure Web PubSub, Firebase) | Không phải tự vận hành | Thêm chi phí và phụ thuộc. Phải đồng bộ quyền với hệ thống | Cân nhắc khi quy mô lớn |

### 5.2 Xác thực: vé ngắn hạn

Trình duyệt không gửi được header `Authorization` khi mở WebSocket. Đưa access token lên URL thì token sẽ nằm trong log.

1. Client gọi `POST /api/v1/realtime/ticket` (có Bearer), nhận về `{ticket, expiresIn: 30}`.
   - Vé là chuỗi ngẫu nhiên, lưu Redis `realtime:ticket:{ticket} → userId` với TTL `realtime.ws.ticket-ttl`.
   - Vé chỉ dùng được một lần, lấy ra bằng `GETDEL`.
2. Client mở `wss://<host>/api/v1/ws?ticket=...`.
   - Handshake interceptor đổi vé lấy `userId`.
   - Kiểm tra tài khoản còn hoạt động, như `ActiveAccountFilter`.
   - Vé sai hoặc hết hạn thì trả 401.
3. Server đóng kết nối khi tài khoản bị khóa hoặc thu hồi token (`token_version` đổi). Việc này được phát hiện ở lần heartbeat hoặc lần gửi sự kiện kế tiếp.

**Cấu hình bảo mật cần đổi:**
- `/api/v1/ws` cho `permitAll` ở tầng HTTP, vì vé đã thay cho token.
- Origin cho phép dùng lại `app.cors.allowed-origins`.

### 5.3 Gói sự kiện

Mọi sự kiện server gửi có cùng dạng:

```json
{ "eventId": "uuid", "type": "chat.message", "sentAt": "2026-11-07T20:00:00Z", "data": { } }
```

| `type` | `data` | Module |
|---|---|---|
| `chat.message` | Tin vừa lưu (như phần tử của 4.4) | chat |
| `chat.read` | `{conversationId, readerId, lastReadMessageId}` | chat |
| `system.ping` | `{}` | nền |
| `system.error` | `{code, message}`, gửi trước khi đóng kết nối vì lỗi | nền |

**Client chỉ gửi lên `{"type":"pong"}`.** Mọi frame khác bị bỏ qua. Thay đổi dữ liệu luôn đi qua REST.

### 5.4 Thành phần (package `realtime/`)

| Thành phần | Trách nhiệm |
|---|---|
| `RealtimeWebSocketConfig` | Đăng ký handler tại `/api/v1/ws`, interceptor, giới hạn kích thước frame (8 KB) |
| `RealtimeTicketService` + `RealtimeController` | Cấp vé (4.9), đổi vé lấy userId |
| `RealtimeSessionRegistry` | Ánh xạ `userId → các WebSocketSession` **trên instance hiện tại**. Tối đa `realtime.ws.max-sessions-per-user` kết nối mỗi người, quá thì đóng kết nối cũ nhất |
| `RealtimePublisher` (interface) | `sendToUser(userId, type, data)`. Các module chỉ phụ thuộc interface này |
| `RedisRealtimePublisher` | Publish lên kênh Redis `realtime:events`. Mọi instance nhận được thì gửi cho các session cục bộ. Dùng `RedisMessageListenerContainer` đã có trong `RedisConfig` |
| `RealtimeHeartbeat` | Gửi `system.ping` mỗi `realtime.ws.heartbeat` giây, đóng session không trả `pong` sau 2 chu kỳ |

**Sự kiện gửi sau khi commit:** module gọi publisher trong `@TransactionalEventListener(AFTER_COMMIT)`, giống cách worker luyện nói được đánh thức. Nhờ vậy client không nhận sự kiện cho dữ liệu bị rollback.

**Biết ai đang online (cho mục 6):** mỗi session còn sống làm mới key Redis `realtime:online:{userId}` (TTL bằng 2 chu kỳ heartbeat). Như vậy instance nào cũng kiểm tra được.

### 5.5 Azure App Service

- Bật **Web sockets = On** trong Configuration.
- Không cần bật ARR affinity, vì Redis đã đưa sự kiện tới mọi instance.
- Load balancer cắt kết nối im lặng sau khoảng 4 phút. Heartbeat 25 s là đủ.

## 6. Thông báo đẩy (FCM)

- Người nhận **đang online** (có key `realtime:online:{userId}`): không gửi FCM, vì WebSocket đã đưa tin tới.
- Người nhận **offline**: gửi FCM qua `FcmService` trực tiếp.
  - Không đi qua `NotificationOutboxService.enqueue`, vì đường đó tạo một dòng trong danh sách thông báo cho mỗi tin nhắn.
  - Payload: `type=CHAT_MESSAGE`, `route=CHAT`, `target={conversationId}`, title là tên người gửi, body là 100 ký tự đầu của tin.
  - Gom theo hội thoại: cùng `collapse_key`/`tag = chat-{conversationId}`, để nhiều tin liên tiếp chỉ hiện một thông báo.
- Gửi FCM lỗi thì chỉ ghi log, không làm hỏng việc gửi tin. Người nhận vẫn thấy tin khi mở app.

## 7. Bảo mật và giới hạn

| Rủi ro | Biện pháp |
|---|---|
| Xem hội thoại của người khác | Mọi API theo `{id}` kiểm tra người gọi là `student_id` hoặc `teacher_id`. Sai thì trả 404 `CHAT_CONVERSATION_NOT_FOUND`, không để lộ hội thoại có tồn tại hay không |
| Gửi tin khi đã mất quyền | Kiểm tra `canChat` ở mỗi lần gửi (mục 2) |
| Spam | Giới hạn `chat.rate-limit.per-minute` tin/phút cho mỗi người gửi, đếm bằng Redis `INCR` + `EXPIRE`, giống `AiRateLimiterService` |
| Nội dung quá dài hoặc rỗng | Bỏ khoảng trắng hai đầu. Không cho phép rỗng khi không có ảnh. Tối đa `chat.message-max-length` |
| Link ảnh tùy ý | `attachmentUrl` phải là URL Cloudinary của hệ thống, kiểm tra theo prefix cấu hình |
| Lộ nội dung trong log | Không log `content`, chỉ log id |
| Kết nối WebSocket bị chiếm | Vé dùng một lần, TTL 30 s, chỉ lấy qua Bearer. WSS bắt buộc |

## 8. Cấu hình

| Khóa | Mặc định | Ý nghĩa |
|---|---|---|
| `chat.required-plan` | `PRO_MAX` | Loại khóa học và gói học sinh được chat |
| `chat.message-max-length` | `2000` | Ký tự mỗi tin |
| `chat.page-size-max` | `100` | Số tin tối đa mỗi trang |
| `chat.rate-limit.per-minute` | `20` | Số tin mỗi người gửi mỗi phút |
| `chat.attachment-url-prefix` | URL Cloudinary của hệ thống | Prefix hợp lệ cho ảnh đính kèm |
| `realtime.ws.ticket-ttl` | `30s` | Hạn của vé kết nối |
| `realtime.ws.heartbeat` | `25s` | Chu kỳ ping |
| `realtime.ws.max-sessions-per-user` | `5` | Số kết nối đồng thời mỗi người |

## 9. Mã lỗi mới (dải 9451–9460; 9401–9420 dành cho khóa học theo tuần)

| Mã | Tên | HTTP | Khi nào |
|---|---|---|---|
| 9451 | `CHAT_PLAN_REQUIRED` | 403 | Học sinh không có gói `PRO_MAX` còn hạn, hoặc không học khóa học Pro Max nào của giáo viên đó |
| 9452 | `CHAT_NOT_ALLOWED` | 403 | Hai người không cùng một khóa học đang hoạt động, hoặc sai role |
| 9453 | `CHAT_CONVERSATION_NOT_FOUND` | 404 | Không tồn tại hoặc không phải người trong hội thoại |
| 9454 | `CHAT_MESSAGE_INVALID` | 400 | Rỗng, quá dài, hoặc link ảnh không hợp lệ |
| 9455 | `CHAT_RATE_LIMITED` | 429 | Gửi quá giới hạn |
| 9456 | `REALTIME_TICKET_INVALID` | 401 | Vé WebSocket sai, hết hạn hoặc đã dùng |

## 10. Cần chốt

| # | Câu hỏi | Đề xuất |
|---|---|---|
| 1 | ~~Học sinh `PRO_MAX` chat được với giáo viên của mọi khóa học, hay chỉ khóa học Pro Max?~~ | **Đã chốt:** chỉ khóa học Pro Max |
| 2 | Khi học sinh hết gói, giáo viên còn được nhắn không? | Không. Hội thoại chỉ đọc cho cả hai phía |
| 3 | Giáo viên có được bắt đầu hội thoại không? | Có, với học sinh đủ điều kiện (`canChat`) |
| 4 | Có cho sửa, xóa, thu hồi tin không? | Bản đầu: không |
| 5 | Admin có xem được hội thoại (khiếu nại, kiểm duyệt) không? | Chưa làm ở bản đầu. Nếu cần thì thêm API chỉ đọc cho admin, có ghi log truy cập |
| 6 | Lưu tin bao lâu? | Lưu vĩnh viễn ở bản đầu. Xóa theo tài khoản khi người dùng xóa tài khoản (`ON DELETE CASCADE` qua `users`) |
| 7 | Có cần "đang gõ…" và trạng thái online không? | Để giai đoạn sau. Nền WebSocket đã có chỗ cho các sự kiện này |

## 11. Triển khai theo giai đoạn

| Giai đoạn | Nội dung | Client cần làm |
|---|---|---|
| 1. Chat qua REST | V103, entity, `ChatAccessService`, API 4.1–4.8, FCM khi gửi tin (luôn gửi, chưa biết ai online), mã lỗi, test | Màn hình chat. Khi đang mở màn hình thì lấy tin mới bằng `after` mỗi 3–5 s |
| 2. Nền WebSocket | `realtime/`, vé (4.9), Redis fan-out, heartbeat, khóa online; chat đẩy `chat.message`/`chat.read`; FCM bỏ qua người đang online | Mở WebSocket khi app ở foreground. Bỏ việc lấy tin định kỳ, chỉ lấy bù khi kết nối lại |
| 3. Mở rộng | Ảnh đính kèm. Badge thông báo realtime dùng chung nền. Đang gõ/online nếu chốt ở mục 10 | Tùy tính năng |

Giai đoạn 1 đã dùng được một mình. Giai đoạn 2 không đổi API REST, chỉ thêm kênh đẩy.

## 12. Kiểm thử

- **Quyền:**
  - học sinh `PREMIUM` bị 9451;
  - học sinh `PRO_MAX` nhưng không cùng khóa học bị 9452;
  - khóa học đã tắt bị 9452;
  - gói hết hạn thì gửi bị 9451 nhưng vẫn xem được lịch sử;
  - người ngoài hội thoại bị 9453.
- **Idempotency:** gửi hai lần cùng `clientMessageId` chỉ tạo một tin, và hai lần đều trả về cùng một tin. Tạo hội thoại hai lần trả cùng `id`.
- **Phân trang:** `before`/`after` đúng thứ tự, không trùng, không sót, kể cả khi có tin mới chen vào giữa.
- **Chưa đọc:** `unreadCount` đúng sau khi gửi và sau khi đọc. `read` với id nhỏ hơn không làm giảm.
- **Đồng thời:** hai người gửi cùng lúc thì `last_message_id` là tin có id lớn hơn.
- **WebSocket:**
  - vé dùng lần hai bị từ chối, vé quá 30 s bị từ chối;
  - sự kiện chỉ tới đúng người;
  - sự kiện không được gửi khi transaction rollback;
  - hai instance (hai listener Redis) đều đưa sự kiện tới session cục bộ;
  - session không trả `pong` thì bị đóng.
- **FCM:** người nhận online thì không gửi, offline thì gửi một lần. FCM lỗi không làm hỏng việc gửi tin.
