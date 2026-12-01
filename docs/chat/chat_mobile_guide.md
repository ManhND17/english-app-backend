# Hướng dẫn tích hợp Chat cho Mobile & Web

> **Tài liệu tham chiếu:**
> - Thiết kế hệ thống: [teacher_student_chat_design.md](teacher_student_chat_design.md)
> - Quy ước API chung: [mobile_api.md](../mobile/mobile_api.md)
> - Tích hợp thông báo & Push FCM: [notifications_mobile_guide.md](../notifications/notifications_mobile_guide.md)
> - Nghiệp vụ khóa học: [course_mobile_guide.md](../course/course_mobile_guide.md)
>
> Base path: `/api/v1`
> Xác thực REST: `Authorization: Bearer <access-token>`
> Xác thực WebSocket: vé dùng một lần qua query `?ticket=<ticket>`
> Mọi response REST bọc trong `{ "success", "message", "data" }`; các ví dụ dưới đây chỉ ghi phần `data`.

---

## 0. Thay đổi so với bản trước (đọc trước nếu đã tích hợp)

| Hạng mục | Trước | Hiện tại |
|---|---|---|
| Sự kiện WS `chat.message` | Tài liệu cũ ghi `data: { conversationId, message }` | `data` **chính là** `ChatMessageResponse` (đã có sẵn `conversationId`). Nên đọc cả hai dạng cho an toàn. |
| Sự kiện WS `chat.read` | `data.userId` | `data.readerId` |
| Trạng thái đã đọc | `isReadByCounterpart`, `studentLastReadId`, `teacherLastReadId` | Đã bỏ. Dùng `members[].lastReadId` trong `ChatConversationResponse` (mục 5). |
| Cờ tin của mình | `isMine` | JSON trả về khóa **`mine`**, và giá trị tính theo người nhận request. Trong sự kiện WS giá trị này tính theo **người gửi** → client hãy tự so `senderId == currentUserId`. |
| Lịch sử `GET .../messages` | Có lúc trả mới → cũ | Luôn trả **cũ → mới** (tăng dần theo `id`). |
| Điều kiện chat 1-1 | Học viên phải học khóa học Pro Max của giáo viên đó | Chỉ cần học viên có gói **Pro Max** còn hạn. Thêm quyền cho **Admin** (mục 1). |
| Mới | — | Chat nhóm, trả lời, sửa, thu hồi, tìm kiếm, nhảy tới tin cũ, đính kèm nhiều loại tệp, xóa đoạn chat phía mình, sự kiện `chat.message.updated` và `chat.conversation.updated`. |
| Admin trong danh bạ | Không có | Giáo viên và học viên đều thấy toàn bộ admin trong danh bạ (học viên cần Pro Max để nhắn). |
| Hiển thị chat cho học viên | Không quy định | Bắt buộc gọi `GET /chat/access` để ẩn/khóa chat (mục 1.4). |

---

## 1. Quy tắc quyền

### 1.1 Chat 1-1 (`type = DIRECT`)

| Cặp người dùng | Điều kiện |
|---|---|
| Giáo viên ↔ Học viên | Học viên có gói `PRO_MAX` còn hạn |
| Admin ↔ Học viên | Học viên có gói `PRO_MAX` còn hạn |
| Admin ↔ Giáo viên | Luôn được phép |
| Các cặp khác (HV↔HV, GV↔GV, Admin↔Admin) | Không được phép |

- Mỗi cặp người dùng chỉ có **một** hội thoại 1-1 (mở lại sẽ trả về hội thoại cũ).
- Khi điều kiện không còn (ví dụ học viên hết gói), hội thoại chuyển **chỉ đọc**: `canSend = false`, gửi/sửa tin bị chặn với `9451` hoặc `9457`. Vẫn xem được lịch sử.

### 1.2 Chat nhóm (`type = GROUP`)

- Chỉ **Giáo viên** và **Admin** được tạo nhóm. Người tạo là quản trị nhóm (`memberRole = ADMIN`).
- Chỉ thêm được người mà người thêm có quyền chat 1-1 (bảng 1.1). Nhóm cần **ít nhất 3 người** (người tạo + 2), tối đa **100**.
- Quản trị nhóm: đổi tên, thêm thành viên, xóa thành viên. Mọi thành viên: gửi tin, rời nhóm.
- Quản trị nhóm cuối cùng rời đi → thành viên tham gia lâu nhất được chuyển làm quản trị.
- Giáo viên và admin luôn gửi được tin trong nhóm. Học viên chỉ gửi được khi **đang có Pro Max**; hết hạn thì chỉ xem (`canSend = false`, gửi bị chặn với `9451`).

### 1.3 Danh bạ (`GET /chat/contacts`)

- Học viên: giáo viên các khóa học đang học **và toàn bộ admin**. Học viên không có Pro Max vẫn thấy nhưng `canChat = false`, `cannotChatReason = PLAN_REQUIRED`.
- Giáo viên: học viên các khóa học mình đang dạy (`canChat = true` với người có Pro Max) **và toàn bộ admin** (luôn `canChat = true`).
- Admin: toàn bộ giáo viên và học viên đang có Pro Max.
- Danh bạ cũng là nguồn chọn thành viên khi tạo/thêm nhóm (chỉ lấy người có `canChat = true`).

### 1.4 Hiển thị phần chat cho học viên (`GET /chat/access`)

App phải gọi API này để quyết định có hiện mục Chat cho học viên hay không:

```json
{ "canAccess": true, "canSend": false, "reason": "PLAN_REQUIRED" }
```

| Học viên | `canAccess` | `canSend` | App làm gì |
|---|---|---|---|
| Đang có Pro Max | `true` | `true` | Hiện đầy đủ chat |
| Từng có Pro Max, đã hết hạn | `true` | `false` | Hiện chat ở chế độ **chỉ xem**: xem danh sách và lịch sử, ẩn ô nhập, ẩn tạo/sửa/thu hồi/trả lời; hiện lời mời gia hạn |
| Chưa từng có Pro Max | `false` | `false` | **Ẩn** mục Chat (hoặc chỉ hiện màn hình giới thiệu gói Pro Max) |

- Giáo viên và admin luôn nhận `canAccess = canSend = true`.
- Gọi lại khi mở app và sau khi mua/gia hạn gói. Server vẫn tự chặn gửi tin, nên giao diện chỉ là lớp hiển thị.

---

## 2. Bảng API

| Endpoint | Method | Chức năng |
|---|---|---|
| `/chat/access` | GET | Quyền chat của người dùng hiện tại (mục 1.4) |
| `/chat/contacts` | GET | Danh bạ có thể chat |
| `/chat/conversations` | POST | Mở/tạo hội thoại 1-1 — body `{ counterpartId }` |
| `/chat/conversations?page=0&size=20` | GET | Danh sách hội thoại (mới nhất trước) |
| `/chat/conversations/{id}` | GET | Chi tiết hội thoại (kèm thành viên) |
| `/chat/conversations/{id}` | DELETE | Xóa đoạn chat **ở phía mình** (mục 4.7) |
| `/chat/conversations/{id}/messages?before=&after=&size=30` | GET | Lịch sử tin nhắn (cũ → mới) |
| `/chat/conversations/{id}/messages` | POST | Gửi tin nhắn |
| `/chat/conversations/{id}/messages/search?q=&size=30` | GET | Tìm tin theo từ khóa (mới → cũ, tối đa 50) |
| `/chat/conversations/{id}/messages/around?messageId=&size=20` | GET | Các tin quanh một tin (nhảy tới tin cũ) |
| `/chat/conversations/{id}/read` | POST | Đánh dấu đã đọc — body `{ lastReadMessageId }` |
| `/chat/messages/{messageId}` | PATCH | Sửa tin của mình — body `{ content }` |
| `/chat/messages/{messageId}` | DELETE | Thu hồi tin của mình với mọi người |
| `/chat/upload` | POST | Tải tệp đính kèm (multipart, field `file`) |
| `/chat/groups` | POST | Tạo nhóm — body `{ name, memberIds }` |
| `/chat/groups/{id}` | PATCH | Đổi tên nhóm — body `{ name }` |
| `/chat/groups/{id}/avatar` | PATCH | Đổi ảnh nhóm — body `{ avatarUrl }` (URL từ `POST /upload-image` của chính người gọi; `null` để xóa) |
| `/chat/groups/{id}/members` | POST | Thêm thành viên — body `{ memberIds }` |
| `/chat/groups/{id}/members/{memberId}` | DELETE | Xóa thành viên; `memberId` = chính mình là rời nhóm |
| `/chat/unread-count` | GET | Tổng tin chưa đọc (badge) |
| `/realtime/ticket` | POST | Lấy vé WebSocket (hiệu lực 30 giây, dùng 1 lần) |

---

## 3. DTO

### 3.1 `ChatContactResponse`

```json
{
  "counterpartId": 15,
  "fullName": "Cô Lan",
  "email": "lan@school.vn",
  "avatarUrl": "https://res.cloudinary.com/...",
  "role": "TEACHER",
  "courseNames": ["IELTS 6.5 - Tối thứ 3"],
  "canChat": true,
  "cannotChatReason": null,
  "conversationId": 1
}
```

- `cannotChatReason`: `PLAN_REQUIRED` (học viên chưa có Pro Max) | `NOT_ALLOWED` (cặp vai trò không được chat) | `null`.
- `conversationId`: id hội thoại 1-1 đã có với người này, `null` nếu chưa từng nhắn.

### 3.2 `ChatConversationResponse`

```json
{
  "id": 7,
  "type": "GROUP",
  "name": "Khóa học IELTS 6.5 - Tối T3",
  "avatarUrl": null,
  "memberCount": 4,
  "createdById": 15,
  "counterpartId": null,
  "counterpartName": null,
  "counterpartEmail": null,
  "counterpartAvatar": null,
  "counterpartRole": null,
  "lastMessageId": 120,
  "lastMessageSenderId": 102,
  "lastMessageContent": "Trần Thị Hồng: Em cảm ơn cô ạ",
  "lastMessageAt": "2026-11-12T22:27:00",
  "unreadCount": 1,
  "canSend": true,
  "myLastReadId": 118,
  "myClearedBeforeId": 0,
  "members": [
    { "userId": 15,  "fullName": "Cô Lan",         "email": "...", "avatarUrl": null, "role": "TEACHER", "memberRole": "ADMIN",  "lastReadId": 120 },
    { "userId": 102, "fullName": "Trần Thị Hồng",  "email": "...", "avatarUrl": null, "role": "STUDENT", "memberRole": "MEMBER", "lastReadId": 120 }
  ]
}
```

- `name` / `avatarUrl`: tên và ảnh để hiển thị — tên nhóm, hoặc tên/ảnh người kia với hội thoại 1-1.
- `counterpart*`: chỉ có ở hội thoại 1-1 (`null` với nhóm).
- `lastMessageContent`: đã định dạng sẵn để hiển thị ở danh sách: `"Bạn: ..."` nếu là tin của mình, `"Tên: ..."` trong nhóm, `[Hình ảnh]` / `[Video]` / `[Tệp âm thanh]` / `[Tệp đính kèm]` với tin chỉ có tệp, `"Tin nhắn đã bị thu hồi"`, hoặc nội dung tin hệ thống.
- `unreadCount`: số tin của người khác có `id > myLastReadId` (không tính tin đã thu hồi và tin hệ thống).
- `members[].lastReadId`: con trỏ đã đọc của từng thành viên — dùng cho chỉ báo "đã xem" (mục 5).
- `myClearedBeforeId`: các tin có `id` ≤ giá trị này đã bị người dùng hiện tại xóa khỏi phía mình (mục 4.7); `0` nếu chưa từng xóa.

### 3.3 `ChatMessageResponse`

```json
{
  "id": 121,
  "conversationId": 7,
  "senderId": 15,
  "senderName": "Cô Lan",
  "senderAvatar": null,
  "clientMessageId": "a1b2c3d4-e5f6-4a8b-9c0d-1e2f3a4b5c6d",
  "content": "Slide bài giảng đây",
  "attachmentUrl": "https://res.cloudinary.com/.../raw/upload/...pptx",
  "attachmentName": "Unit5_Vocabulary.pptx",
  "attachmentType": "FILE",
  "attachmentSize": 3400000,
  "kind": "USER",
  "replyTo": {
    "id": 119,
    "senderId": 102,
    "senderName": "Trần Thị Hồng",
    "content": "Cô gửi slide giúp em với ạ",
    "attachmentType": null,
    "attachmentName": null,
    "deleted": false
  },
  "editedAt": null,
  "deleted": false,
  "createdAt": "2026-11-12T22:28:10",
  "mine": true
}
```

| Trường | Ý nghĩa |
|---|---|
| `kind` | `USER` (người viết) hoặc `SYSTEM` (ghi chú sự kiện nhóm: tạo nhóm, đổi tên, thêm/xóa/rời). Tin `SYSTEM` hiển thị căn giữa, không có thao tác. |
| `attachmentType` | `IMAGE` \| `VIDEO` \| `AUDIO` \| `FILE` \| `null` |
| `replyTo` | Bản xem trước tin được trả lời (nội dung cắt ≤ 140 ký tự). `deleted = true` nếu tin gốc đã bị thu hồi. |
| `editedAt` | Khác `null` khi tin đã được sửa → hiển thị "Đã chỉnh sửa". |
| `deleted` | `true` khi đã thu hồi: `content = ""`, các trường `attachment*` và `replyTo` = `null` → hiển thị "Tin nhắn đã bị thu hồi". |
| `mine` | Xem mục 0 — nên tự tính `senderId == currentUserId`. |

### 3.4 `ChatMessageWindowResponse` (nhảy tới tin cũ)

```json
{ "messages": [ /* ChatMessageResponse, cũ → mới, có chứa tin đích */ ], "hasMoreBefore": true, "hasMoreAfter": true }
```

### 3.5 `ChatAttachmentResponse` (kết quả `POST /chat/upload`)

```json
{ "url": "https://res.cloudinary.com/...", "name": "Bai_tap_tuan_3.pdf", "type": "FILE", "size": 1258291 }
```

---

## 4. Luồng nghiệp vụ

### 4.1 Tải lịch sử & phân trang

- Mở hội thoại: `GET .../messages?size=30` → 30 tin mới nhất, **cũ → mới**, render từ trên xuống.
- Cuộn lên: `before = id tin nhỏ nhất đang hiển thị`. Còn tin cũ nếu nhận đủ `size` bản ghi.
- Lấy bù tin mới: `after = id tin lớn nhất đang hiển thị` (dùng sau khi reconnect, hoặc khi đang xem một "cửa sổ" cũ).
- `size` tối đa 100.

### 4.2 Gửi tin nhắn

```json
POST /chat/conversations/{id}/messages
{
  "clientMessageId": "uuid-v4-do-client-tạo",
  "content": "Em cảm ơn cô ạ",
  "attachmentUrl": null,
  "attachmentName": null,
  "attachmentType": null,
  "attachmentSize": null,
  "replyToId": 119
}
```

- `clientMessageId` bắt buộc; gửi lại cùng giá trị sẽ nhận lại tin đã lưu (chống gửi đúp khi mạng chập chờn).
- Phải có `content` (≤ 2000 ký tự) hoặc `attachmentUrl`.
- `attachmentUrl` phải là link Cloudinary lấy từ `POST /chat/upload`; gửi kèm `attachmentName/Type/Size` từ kết quả upload.
- `replyToId`: tin cần trả lời, phải cùng hội thoại.
- Giới hạn 20 tin/phút/người.
- **Optimistic UI**: hiển thị tin tạm trạng thái "đang gửi" ngay; thành công thì thay bằng tin thật (khớp theo `clientMessageId`); lỗi thì cho "Thử lại" với **cùng** `clientMessageId`.

### 4.3 Đính kèm tệp

1. `POST /chat/upload` (multipart, field `file`). Hỗ trợ: ảnh (jpg, jpeg, png, gif, webp, bmp), `pdf`, `doc`, `docx`, `xls`, `xlsx`, `ppt`, `pptx`, `mp4`, `mp3`. Tối đa **25 MB**/tệp.
2. Gửi tin với thông tin từ bước 1.
3. Nhiều tệp: mỗi tệp là **một tin**; nội dung chữ và `replyToId` đi kèm tệp đầu tiên.
4. Hiển thị theo `attachmentType`: `IMAGE` ảnh (gửi riêng thì không cần khung bong bóng), `VIDEO` trình phát video, `AUDIO` trình phát âm thanh, `FILE` thẻ tệp (tên + dung lượng, chạm để mở/tải).

### 4.4 Sửa & thu hồi

- Sửa: `PATCH /chat/messages/{id}` `{ "content": "..." }` — chỉ người gửi, tin `USER` chưa thu hồi; hội thoại 1-1 phải còn quyền gửi. Trả về tin đã sửa (`editedAt` được đặt).
- Thu hồi: `DELETE /chat/messages/{id}` — chỉ người gửi, áp dụng với mọi người, gọi lại không lỗi. Trả về tin với `deleted = true`.
- Server phát `chat.message.updated` cho mọi thành viên (mục 6.3). Nhớ cập nhật cả các tin đang **trích dẫn** tin bị sửa/thu hồi (`replyTo.id`).

### 4.5 Tìm kiếm & nhảy tới tin cũ

1. `GET .../messages/search?q=bài tập` → tin khớp nội dung hoặc tên tệp, mới → cũ (bỏ qua tin đã thu hồi và tin hệ thống). Nên debounce khi người dùng gõ.
2. Chạm một kết quả (hoặc chạm vào phần trích dẫn của tin trả lời):
   - Tin đã có trong danh sách đang hiển thị → cuộn tới và làm nổi bật.
   - Chưa có → `GET .../messages/around?messageId=...` → thay danh sách bằng `messages`, cuộn tới tin đích.
3. Khi `hasMoreAfter = true` (đang xem cửa sổ cũ): hiển thị nút "Về tin mới nhất"; tin mới đến qua WS **không** nối vào cuối mà chỉ tăng chưa đọc — khi người dùng về cuối thì tải lại trang mới nhất. Gửi tin trong trạng thái này: tải lại trang mới nhất trước rồi mới gửi.

### 4.6 Nhóm

```json
POST /chat/groups            { "name": "Khóa học IELTS 6.5 - Tối T3", "memberIds": [102, 103] }   → 201 ChatConversationResponse
PATCH /chat/groups/{id}      { "name": "Tên mới" }                                            → ChatConversationResponse
PATCH /chat/groups/{id}/avatar { "avatarUrl": "https://res.cloudinary.com/..." }             → ChatConversationResponse
POST /chat/groups/{id}/members { "memberIds": [104] }                                         → ChatConversationResponse
DELETE /chat/groups/{id}/members/{memberId}                                                   → 200, data = null
```

- Mỗi thay đổi tạo một tin `SYSTEM` trong nhóm và phát `chat.conversation.updated` (mục 6.4).
- Thành viên mới xem được lịch sử cũ nhưng lịch sử đó không tính là chưa đọc.
- Bị xóa khỏi nhóm: các API của nhóm trả `9453` → đóng màn hình nhóm, quay về danh sách.

### 4.7 Xóa đoạn chat (phía mình)

`DELETE /chat/conversations/{id}` → `200`, `data = null`. Dùng được cho cả 1-1 và nhóm (với nhóm vẫn là thành viên).

- Toàn bộ tin hiện có bị ẩn **chỉ với người xóa**; những người khác vẫn xem đầy đủ. Không hoàn tác được.
- Hội thoại biến khỏi `GET /chat/conversations` của người xóa cho tới khi có tin mới; khi đó nó hiện lại và chỉ chứa các tin **sau** thời điểm xóa.
- Lịch sử, lấy bù, tìm kiếm, nhảy tới tin và trả lời đều bỏ qua phần đã xóa (nhảy tới / trả lời tin đã xóa trả `9460`). Phần đã xóa không tính là chưa đọc.
- Con trỏ đã đọc **không** đổi, nên người khác không thấy "đã xem" cho các tin người xóa chưa từng đọc.
- Mở lại từ danh bạ (`POST /chat/conversations`) trả về đúng hội thoại cũ với lịch sử trống.
- Server phát `chat.conversation.updated` cho các thiết bị khác của chính người xóa (mục 6.2).
- Gợi ý UI: hỏi xác nhận trước khi xóa; xóa xong thì gỡ khỏi danh sách và đóng nếu đang mở.

---

## 5. Đã đọc & chỉ báo "đã xem"

- Mở hội thoại / có tin mới khi đang mở: gọi `POST .../read` với `id` tin **thật** mới nhất đang hiển thị. Con trỏ chỉ tăng; giá trị lớn hơn tin mới nhất bị server cắt về tin mới nhất. Nên debounce khi cuộn nhanh.
- Chỉ báo kiểu Messenger, tính từ `members` (trừ chính mình):
  - Với mỗi thành viên, tìm tin mới nhất đang hiển thị có `id <= member.lastReadId`; đặt avatar nhỏ của họ dưới tin đó, **sát lề phải**.
  - Bỏ qua nếu tin đó do chính thành viên ấy gửi (đã gửi thì hiển nhiên đã xem).
  - Tin cuối cùng của hội thoại là của mình và chưa ai xem → hiện "Đã gửi".
- Cập nhật `members[].lastReadId` khi nhận `chat.read` (mục 6.2).

---

## 6. WebSocket realtime

### 6.1 Kết nối & giữ kết nối

1. `POST /realtime/ticket` (Bearer) → `{ "ticket": "...", "expiresIn": 30 }`.
2. Mở `wss://<host>/api/v1/ws?ticket=<ticket>` (dev: `ws://localhost:8080/api/v1/ws?...`). Vé bị hủy ngay khi dùng.
3. Server gửi `{"type":"system.ping", ...}` mỗi ~25 giây → client trả lời text `{"type":"pong"}` để giữ trạng thái online (server chỉ bắn FCM khi người nhận offline).
4. Mất kết nối: reconnect lùi dần 1s → 2s → 4s … tối đa 30s, mỗi lần lấy vé mới; sau khi nối lại gọi `GET .../messages?after=<id lớn nhất>` để lấy bù.
5. Khuyến nghị thêm **polling dự phòng** (khoảng 4 giây gọi `after` cho hội thoại đang mở, ~12 giây làm mới danh sách hội thoại) cho môi trường chặn WebSocket. Gộp tin theo `id`/`clientMessageId` để không trùng.

Mọi frame có dạng:

```json
{ "eventId": "uuid", "type": "chat.message", "sentAt": "2026-11-12T15:22:15Z", "targetUserId": 102, "data": { } }
```

### 6.2 Các sự kiện

| `type` | Gửi tới | `data` | Client xử lý |
|---|---|---|---|
| `chat.message` | Người gửi (đồng bộ thiết bị khác) và mọi thành viên khác | `ChatMessageResponse` | Đang mở hội thoại đó → nối vào cuối (gộp với tin tạm cùng `clientMessageId`) và gọi `read` nếu không phải tin của mình. Nếu không → tăng `unreadCount`, cập nhật dòng xem trước, đưa hội thoại lên đầu. Hội thoại chưa có trong danh sách → tải lại danh sách. |
| `chat.message.updated` | Mọi thành viên | `ChatMessageResponse` (đã sửa / đã thu hồi) | Thay tin cùng `id`; cập nhật trích dẫn và dòng xem trước nếu là tin cuối. |
| `chat.read` | Các thành viên khác | `{ conversationId, readerId, lastReadMessageId }` | Cập nhật `members[readerId].lastReadId`. |
| `chat.conversation.updated` | Mọi thành viên (kể cả người vừa bị xóa); hoặc chỉ người dùng khi họ xóa đoạn chat ở thiết bị khác | `{ conversationId }` | Tải lại danh sách hội thoại; nếu đang mở hội thoại đó → `GET /chat/conversations/{id}`: lỗi `9453` nghĩa là đã bị xóa khỏi nhóm; `myClearedBeforeId` tăng nghĩa là đã xóa đoạn chat ở thiết bị khác → đóng màn hình; còn lại thì lấy bù tin mới để thấy tin `SYSTEM`. |
| `system.ping` | Mọi phiên | `{}` | Trả `{"type":"pong"}`. |

---

## 7. Thông báo đẩy (FCM)

- Chỉ gửi khi người nhận **offline** (không có phiên WebSocket).
- Tiêu đề: tên người gửi; trong nhóm là `"Tên người gửi • Tên nhóm"`.
- Nội dung: chữ của tin (cắt ≤ 100 ký tự) hoặc `[Hình ảnh]` / `[Video]` / `[Tệp âm thanh]` / `[Tệp đính kèm]`.
- Payload: `{ "route": "CHAT", "conversationId": "<id>" }` → chạm thông báo thì mở thẳng hội thoại đó.
- Tin `SYSTEM` của nhóm không gửi push.

---

## 8. Mã lỗi

| HTTP | Code | Error Code | Ý nghĩa | Gợi ý UI |
|---|---|---|---|---|
| 403 | 9451 | `CHAT_PLAN_REQUIRED` | Học viên cần gói Pro Max (kể cả khi gửi tin trong nhóm) | Mời nâng cấp/gia hạn gói |
| 403 | 9452 | `CHAT_NOT_ALLOWED` | Cặp người dùng không được chat | Toast lỗi |
| 404 | 9453 | `CHAT_CONVERSATION_NOT_FOUND` | Hội thoại không tồn tại hoặc không còn là thành viên | Quay về danh sách |
| 400 | 9454 | `CHAT_MESSAGE_INVALID` | Tin rỗng | Chặn từ client |
| 429 | 9455 | `CHAT_RATE_LIMIT` | Gửi quá 20 tin/phút | Toast "đang gửi quá nhanh" |
| 401 | 9456 | `REALTIME_TICKET_INVALID` | Vé WS sai/hết hạn/đã dùng | Lấy vé mới rồi nối lại |
| 403 | 9457 | `CONVERSATION_READ_ONLY` | Hội thoại 1-1 đang chỉ đọc | Khóa ô nhập, hiện dải thông báo |
| 400 | 9458 | `CHAT_ATTACHMENT_INVALID` | Tệp sai định dạng, quá 25 MB, hoặc URL không phải Cloudinary | Hiện `message` của server |
| 400 | 9459 | `CHAT_MESSAGE_TOO_LONG` | Nội dung quá 2000 ký tự | Chặn từ client |
| 404 | 9460 | `CHAT_MESSAGE_NOT_FOUND` | Tin không tồn tại (hoặc tin trả lời ở hội thoại khác) | Toast lỗi |
| 403 | 9461 | `CHAT_MESSAGE_FORBIDDEN` | Sửa/thu hồi tin của người khác | Ẩn thao tác với tin không phải của mình |
| 400 | 9462 | `CHAT_MESSAGE_NOT_EDITABLE` | Tin đã thu hồi hoặc là tin hệ thống | Ẩn thao tác |
| 403 | 9463 | `CHAT_GROUP_FORBIDDEN` | Không phải quản trị nhóm | Ẩn nút đổi tên/thêm/xóa |
| 400 | 9464 | `CHAT_GROUP_INVALID` | Thiếu tên, ít hơn 3 người, quá 100 người, hoặc có người không được thêm | Hiện `message` của server |
| 400 | 9465 | `CHAT_NOT_A_GROUP` | Gọi API nhóm với hội thoại 1-1 | — |
| 403 | 9466 | `CHAT_GROUP_CREATE_FORBIDDEN` | Học viên tạo nhóm | Ẩn nút tạo nhóm với học viên |
