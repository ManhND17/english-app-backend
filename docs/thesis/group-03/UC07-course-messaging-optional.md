# UC07 · Nhắn tin với học viên (tùy chọn)

Phạm vi là hội thoại trực tiếp giữa Học viên và Giáo viên. UC07.01 là mục nghiệp vụ độc lập trong nhóm UC07. Bàn giao một sơ đồ riêng trong phụ lục. Mã trong ngoặc vuông trỏ đến bằng chứng ở mục E.

## A. Đặc tả Use Case

| Trường | Nội dung |
|---|---|
| Mã Use Case | UC07.01 |
| Tên Use Case | Trao đổi tin nhắn với Giáo viên hoặc Học viên |
| Mục tiêu | Hai người trao đổi và đọc lại nội dung của cùng một hội thoại. |
| Tác nhân chính/phụ | Học viên sử dụng Mobile, Giáo viên sử dụng Web. Mỗi người đều có thể chủ động gửi. |
| Kích hoạt | Người dùng chọn đối phương trong danh bạ hoặc mở hội thoại đã có. |
| Tiền điều kiện | Có phiên đăng nhập. Với hội thoại mới, cặp vai trò hợp lệ và Học viên có gói hiện hành bao phủ PRO_MAX. Để ghi tin mới, người gửi còn phải là thành viên hội thoại. [B1–B5] |
| Hậu điều kiện thành công | Tin có ID máy chủ, thuộc hội thoại, gắn ID người gửi. Backend cập nhật tin cuối và con trỏ đã đọc của người gửi. Đến được thiết bị nhận phụ thuộc kết nối. [B5–B7] |
| Hậu điều kiện thất bại | Tin mới không hợp lệ bị từ chối trước khi lưu. Khi mất phản hồi, Mobile có thể giữ trạng thái gửi chưa chắc chắn và đối soát lịch sử. [B5, M3] |
| Quy tắc nghiệp vụ | BR07-1 đến BR07-5 bên dưới. |

| Quy tắc | Điều kiện và ý nghĩa | Bằng chứng |
|---|---|---|
| BR07-1 | Danh bạ Học viên/Giáo viên dựa trên quan hệ học đang hoạt động, Khóa học đang hoạt động và chưa kết thúc theo truy vấn. Quyền chat trực tiếp giữa hai vai trò này kiểm tra gói hiện tại của Học viên. Không có điều kiện Khóa học chung phải yêu cầu PRO_MAX trong hàm xét cặp. | B1, B2, T1 |
| BR07-2 | Mỗi cặp trực tiếp dùng lại hội thoại theo cặp người dùng. Tạo mới khi chưa có, bảo đảm mỗi người có bản ghi thành viên. Lịch sử trước/sau con trỏ chỉ đọc được trong hội thoại mình tham gia. | B3, B9 |
| BR07-3 | Tin mới cần văn bản hợp lệ hoặc tệp đính kèm. Backend tra cặp người gửi và clientMessageId trước các kiểm tra của nhánh ghi mới. Khi đã có bản ghi, trả lại tin đã lưu. | B4, B5, B9 |
| BR07-4 | Đối với tin mới, Backend khóa hội thoại, kiểm tra thành viên, quyền gửi hiện hành và giới hạn tần suất. Giá trị mặc định là 20 tin/người/phút. Khi Redis kiểm tra tần suất gặp lỗi, dịch vụ cho phép tiếp tục. | B5, B10 |
| BR07-5 | Backend phát sự kiện tin mới sau commit. Việc nhận sự kiện và phản hồi HTTP là hai đường độc lập. Chỉ đánh dấu đã đọc khi con trỏ mới tiến lên, giới hạn bởi tin cuối thật của hội thoại. | B6–B8 |

## B. Kịch bản nghiệp vụ

### Luồng chính · Học viên gửi, Giáo viên đang mở hội thoại tương ứng

| Bước | Tác nhân | Hệ thống |
|---|---|---|
| 1 | Học viên mở danh bạ hoặc chọn Giáo viên trong chi tiết Khóa học. | Mobile xác định liên hệ và quyền mở. Với lối vào từ Khóa học, đối chiếu ID Giáo viên trong danh bạ. |
| 2 | Học viên mở cuộc trò chuyện với người đã chọn. | Mobile dùng hội thoại cũ hoặc yêu cầu tạo mới. Backend trả dữ liệu phù hợp với người dùng, Mobile lấy lịch sử. |
| 3 | Học viên nhập và gửi tin văn bản. | Mobile tạo định danh tin phía client, hiển thị tin đang gửi và gửi yêu cầu. |
| 4 | — | Backend xét trùng, kiểm tra quyền, lưu tin và cập nhật hội thoại trong giao dịch. |
| 5 | Học viên thấy trạng thái của tin. | Mobile hợp nhất tin đã xác nhận với tin chờ theo định danh. Sau commit, Backend cũng phát sự kiện tới các phiên liên quan. |
| 6 | Giáo viên đang xem đoạn mới nhất đọc tin trên Web. | Web ghép tin vào lịch sử, gửi con trỏ đã xem. Backend chỉ ghi nhận nếu con trỏ tiến lên. |

### Luồng thay thế

| ID | Bước rẽ nhánh | Điều kiện | Các bước | Quay về/kết thúc | Kết quả |
|---|---|---|---|---|---|
| A07-1 | 2 | Đã có hội thoại | Mobile dùng ID đã có, tìm qua trang danh sách hội thoại, đọc lịch sử bằng before/after khi cần. | 3 | Giữ lịch sử cũ. [M2, B3] |
| A07-2 | 4 | Gửi lại cùng ID đã lưu của người gửi | Backend trả lại bản ghi tương ứng. | 5 rồi kết thúc nhánh gửi lại | Không thêm tin hay phát lại sự kiện tạo mới theo nhánh này. [B5] |
| A07-3 | 5–6 | Web chưa nhận được sự kiện | Web kiểm tra các tin sau ID đã biết theo chu kỳ 4 giây khi đang xem phần mới nhất. Cứ ba nhịp, tải lại danh sách hội thoại. | 6 nếu có tin mới | Đọc bù bằng REST. [W3] |
| A07-4 | 3 | Giáo viên gửi từ Web | Web tạo tin chờ, gọi cùng API. Mobile đang mở hội thoại hợp nhất sự kiện hoặc đọc bù sau khi kết nối lại. | Kết thúc sau khi hiển thị | Cùng quy tắc gửi, chiều phân phối ngược lại. [W2, M3, M4] |

### Luồng ngoại lệ

| ID | Bước rẽ nhánh | Điều kiện | Các bước | Quay về/kết thúc | Kết quả |
|---|---|---|---|---|---|
| E07-1 | 1–2 hoặc 4 | Học viên thiếu quyền gói hiện hành | Lối từ Khóa học có thể chặn trên Mobile. Nếu gửi yêu cầu ghi mới, Backend kiểm tra lại cặp người dùng. | Kết thúc thao tác gửi | Hội thoại sẵn có có thể chỉ đọc. [M1, B2, B5] |
| E07-2 | 2 hoặc 4 | Không thuộc hội thoại | Backend không trả nội dung lịch sử hoặc từ chối ghi tin mới. | Kết thúc | Lỗi CHAT_CONVERSATION_NOT_FOUND tại kiểm tra thành viên. [B3, B5] |
| E07-3 | 3–4 | Nội dung trống không có tệp, vượt độ dài, hoặc vượt giới hạn tần suất | Client có thể chặn đầu vào. Nếu tới Backend, nhánh tương ứng trả CHAT_MESSAGE_INVALID, CHAT_MESSAGE_TOO_LONG hoặc CHAT_RATE_LIMIT. | Kết thúc lần gửi | Chưa ghi tin mới. [B5, B10, T2] |

### Đối chiếu kịch bản và mã nguồn

| Bước/nhánh/BR | API hoặc event | Symbol/file | Trạng thái và thay đổi dữ liệu | Evidence |
|---|---|---|---|---|
| 1, E07-1, BR07-1 | GET /api/v1/chat/contacts | ChatInboxCubit.courseTeacher, ChatService.getContacts | Mỗi liên hệ có counterpartId, canChat, cannotChatReason, conversationId nếu có. | M1, B1, B2 |
| 2, A07-1, E07-2, BR07-2 | POST /api/v1/chat/conversations với counterpartId hoặc GET /api/v1/chat/conversations, GET /api/v1/chat/conversations/{id}/messages | ChatRepositoryImpl.open, ChatService.getOrCreateConversation/getMessagesBefore | DIRECT, bản ghi thành viên, trang tin nhắn. | M2, B3, B4, B9 |
| 3–5, A07-2, E07-3, BR07-3/4 | POST /api/v1/chat/conversations/{id}/messages với clientMessageId, content | ChatDetailCubit._send, ChatService.sendMessage | Tin mới được lưu hoặc bản ghi cũ được trả lại. HTTP 201 trong cả hai nhánh. | M2, M3, B4, B5 |
| 5–6, A07-3/4, BR07-5 | POST /api/v1/realtime/ticket, WebSocket /api/v1/ws, chat.message, GET lịch sử | ChatEventListener.onMessageCreated, RealtimeClient.connect, useChatLiveUpdates | Đẩy qua Redis Pub/Sub tới phiên socket mở, hoặc client đọc bù. Backend thử gửi thông báo cho người nhận mà registry đánh giá ngoại tuyến. | B6, B8, W3, M4 |
| 6, BR07-5 | POST /api/v1/chat/conversations/{id}/read với lastReadMessageId, sự kiện chat.read | ChatService.markRead, ChatPage.markShownAsRead | Con trỏ của người đọc tiến lên. | B7, W2, W3 |

## C. Sơ đồ Use Case tùy chọn

| ID | Nhãn tiếng Việt | Kiểu | Biên | Vai trò/vị trí |
|---|---|---|---|---|
| HV | Học viên | actor | Ngoài NexLingo | Bên trái |
| GV | Giáo viên | actor | Ngoài NexLingo | Bên phải |
| UC07.01 | Trao đổi tin nhắn với Giáo viên hoặc Học viên | usecase | NexLingo | Trung tâm |

| Từ ID | Đến ID | Quan hệ | Điều kiện | Lý do | Bằng chứng |
|---|---|---|---|---|---|
| HV | UC07.01 | Association | Theo quyền đọc/gửi | Học viên dùng Mobile để mở và trao đổi tin. | M1–M4, B2 |
| GV | UC07.01 | Association | Theo quyền đọc/gửi | Giáo viên dùng Web để đọc và trả lời. | W1–W3, B2 |

## D. Dữ liệu sơ đồ tuần tự

| SD-ID | Tên sơ đồ | UC-ID | Kịch bản/bước | Mục tiêu |
|---|---|---|---|---|
| SD07.01 | Gửi tin và nhận trên hội thoại đang mở | UC07.01 | 3–6, A07-2 | Theo tin văn bản từ Mobile đến Web, tách xác nhận lưu và xác nhận đọc. |

| Alias | Nhãn hiển thị | Kiểu | Thành phần thật |
|---|---|---|---|
| HV | Học viên | actor | Người gửi trên Mobile |
| M | Mobile | boundary | ChatDetailPage, ChatDetailCubit |
| B | Backend | control | ChatController, ChatService, ChatEventListener và bộ phân phối WebSocket |
| W | Web | boundary | ChatPage, RealtimeClient |
| GV | Giáo viên | actor | Người nhận đang xem đoạn mới nhất |

| STT | Từ alias | Đến alias | Nhãn message | Loại | Frame/nhánh | Điều kiện guard | Kết quả | Bước UC | Evidence |
|---|---|---|---|---|---|---|---|---|---|
| 1 | HV | M | Gửi văn bản | sync | — | Hội thoại hiện có, được gửi | Tin đang gửi | 3 | M3 |
| 2 | M | B | Gửi nội dung và ID tin client | sync | — | — | POST tin nhắn | 3 | M2, B4 |
| 3 | B | B | Tra tin của người gửi theo ID client | sync | — | — | Xác định nhánh | 4 | B5 |
| 4 | B | M | Trả tin đã lưu | return | alt A | ID đã có | Ghép với tin chờ, kết thúc nhánh A | 5, A07-2 | B5, M3 |
| 5 | B | B | Xét nội dung, thành viên, quyền gửi và tần suất | sync | else B | ID mới, các điều kiện hợp lệ | Cho ghi | 4 | B5 |
| 6 | B | B | Lưu tin, cập nhật tin cuối và con trỏ, commit | sync | B | — | Tin có ID máy chủ | 4 | B5, B6 |
| 7 | B | W | Phát chat.message sau commit | async | B | Phiên nhận đang kết nối | Sự kiện đi tới Web | 5–6 | B6, B8, W3 |
| 8 | B | M | Trả tin đã xác nhận | return | B | — | Hợp nhất với tin chờ | 5 | B4, M3 |
| 9 | W | GV | Hiển thị tin đã ghép vào hội thoại | async | B | Đang ở cuối hội thoại | Tin hiện trên Web | 6 | W3 |
| 10 | W | B | Đánh dấu đã xem tới ID mới nhất | sync | B | Đang hiển thị tin mới của đối phương | Xét con trỏ | 6 | W2, B7 |
| 11 | B | W | Xác nhận yêu cầu đánh dấu đã xem | return | B | — | Con trỏ tăng nếu cần | 6 | B4, B7 |

Frame alt từ 4 đến 11. Bắt đầu activation của Backend tại 2, kết thúc tại 4 hoặc 8. Activation thứ hai từ 10 đến 11. Message 7 ký hiệu quá trình phân phối bất đồng bộ. Tác vụ phát được kích hoạt sau commit, còn thứ tự hai thiết bị thực sự nhận dữ liệu ở 7 và 8 phụ thuộc vận chuyển. Tiền cảnh Web đã mở socket bằng vé trước sơ đồ. Với phiên Mobile khác của cùng người gửi, listener cũng phát sự kiện sau commit. Không nối activation giữa lúc mở danh bạ và lúc hai người trao đổi.

## E. Bằng chứng và giới hạn

| Mã | Vị trí và symbol đã đối chiếu |
|---|---|
| M1 | MOBILE:lib/app/router/classroom_routes.dart:49-58 — chatActionBuilder. MOBILE:lib/app/router/chat_routes.dart:18-38 — chatRoutes. MOBILE:lib/features/chat/presentation/chat_inbox_cubit.dart:169-252 — _checkAccess, courseTeacher. MOBILE:lib/features/chat/presentation/chat_pages.dart:217-248 — _enter. |
| M2 | MOBILE:lib/features/chat/data/chat_repository_impl.dart:143-294 — contacts, conversations, conversation, open, messages, send, read, ticket. |
| M3 | MOBILE:lib/features/chat/presentation/chat_detail_cubit.dart:186-273 — backfill, _merge. MOBILE:lib/features/chat/presentation/chat_detail_cubit.dart:286-448 — send, retry, _send và xử lý lỗi. MOBILE:lib/features/chat/presentation/chat_detail_cubit.dart:458-513 — _flushRead và xử lý sự kiện. |
| M4 | MOBILE:lib/features/chat/data/chat_realtime_service.dart:155-201 — _connect. MOBILE:lib/features/chat/data/chat_realtime_service.dart:207-297 — _frame, _lost và kết nối lại. |
| W1 | WEB:src/services/authService.ts:12-40 — isWebRole, login. WEB:src/pages/DashboardPage.tsx:75-86 — menu Admin. WEB:src/pages/DashboardPage.tsx:124-135 — menu Giáo viên. WEB:src/pages/DashboardPage.tsx:368-374 — ChatPage. |
| W2 | WEB:src/pages/ChatPage.tsx:109-131 — markShownAsRead. WEB:src/pages/ChatPage.tsx:143-223 — loadSidebarData, loadLatest, handleSelectContact. WEB:src/pages/ChatPage.tsx:286-380 — sendOne, handleRetryMessage. WEB:src/services/chatService.ts:14-68 — getContacts, startConversation, getMessages, sendMessage. |
| W3 | WEB:src/services/realtimeService.ts:38-123 — getWsUrl, connect. WEB:src/hooks/useChatLiveUpdates.ts:24-77 — đăng ký sự kiện và bộ định giờ. WEB:src/pages/ChatPage.tsx:23-26 — POLL_MS. WEB:src/pages/ChatPage.tsx:534-583 — onMessage, onRead, onPoll. |
| B1 | BE:src/main/java/com/example/english_app/service/chat/ChatService.java:73-128 — getContacts. BE:src/main/java/com/example/english_app/repository/course/CourseStudentRepository.java:82-113 — findSharedActiveCourses, findActiveStudentsOfTeacher, findActiveTeachersOfStudent. |
| B2 | BE:src/main/java/com/example/english_app/service/chat/ChatAccessService.java:43-114 — canChat, cannotChatReason, studentHasProMax. BE:src/main/java/com/example/english_app/service/chat/ChatAccessService.java:146-161 — accessOf. |
| B3 | BE:src/main/java/com/example/english_app/service/chat/ChatService.java:193-277 — getOrCreateConversation, getConversation, getMessagesBefore/After. |
| B4 | BE:src/main/java/com/example/english_app/controller/chat/ChatController.java:27-44 — quyền và getAccess. BE:src/main/java/com/example/english_app/controller/chat/ChatController.java:158-232 — getContacts đến markRead. BE:src/main/java/com/example/english_app/dto/chat/SendMessageRequest.java:15-31 — clientMessageId và nội dung. |
| B5 | BE:src/main/java/com/example/english_app/service/chat/ChatService.java:334-421 — sendMessage. BE:src/main/java/com/example/english_app/service/chat/ChatService.java:524-572 — requireMember, requireCanSend, ensureMember. |
| B6 | BE:src/main/java/com/example/english_app/service/chat/ChatEventListener.java:31-55 — onMessageCreated, AFTER_COMMIT. |
| B7 | BE:src/main/java/com/example/english_app/service/chat/ChatService.java:468-496 — markRead. BE:src/main/java/com/example/english_app/service/chat/ChatEventListener.java:64-73 — onMessageRead. |
| B8 | BE:src/main/java/com/example/english_app/controller/chat/RealtimeController.java:18-34 — createTicket. BE:src/main/java/com/example/english_app/realtime/RealtimeTicketService.java:23-58 — createTicket, consumeTicket. BE:src/main/java/com/example/english_app/realtime/RealtimeWebSocketConfig.java:28-35 — registerWebSocketHandlers. BE:src/main/java/com/example/english_app/realtime/RedisRealtimePublisher.java:19-33 — sendToUser. BE:src/main/java/com/example/english_app/realtime/RedisRealtimeSubscriber.java:34-69 — onMessage. |
| B9 | BE:src/main/resources/db/migration/V112__teacher_student_chat.sql:3-29 — chat_conversations, chat_messages, hai ràng buộc duy nhất. BE:src/main/resources/db/migration/V124__chat_groups_members_and_message_actions.sql:1-42 — kiểu hội thoại và thành viên. |
| B10 | BE:src/main/java/com/example/english_app/service/chat/ChatRateLimiterService.java:18-46 — tryAcquire. |
| T1 | BE:src/test/java/com/example/english_app/service/chat/ChatAccessServiceTest.java:89-108 — các ca cặp Giáo viên–Học viên theo gói. |
| T2 | BE:src/test/java/com/example/english_app/service/chat/ChatServiceTest.java:111-213 — trùng ID, nội dung, quyền, tần suất, sự kiện. MOBILE:test/features/chat/chat_messaging_test.dart:206-223 — kiểm tra nội dung tin. |

**Mức phủ UC07.01.** Mobile CONFIRMED cho Học viên nhắn trực tiếp. Web CONFIRMED cho Giáo viên. Backend CONFIRMED cho điều kiện quyền, lưu, đọc và phân phối đã nêu. Kết nối thật giữa hai thiết bị và việc giao thông báo tới thiết bị ngoại tuyến là UNVERIFIED trong đợt khảo sát tĩnh này.

**Khác biệt cần giữ khi vẽ.** API accessOf phân biệt Học viên chưa từng có PRO_MAX với Học viên từng có gói nhưng đã hết quyền. API lịch sử xét thành viên. Lối mở từ Khóa học trên Mobile kiểm tra gói hiện tại, trong khi hộp thư có thể cho mở lịch sử khi đã nạp được hội thoại. Web có thêm tính năng nhóm. Phần mapping của Mobile yêu cầu counterpartId cho từng hội thoại, còn Backend chỉ gán trường này cho kiểu trực tiếp. Chưa đủ cơ sở để gán chức năng nhóm của Web cho Mobile. [B2, B3, M1, MOBILE:lib/features/chat/data/chat_mapper.dart:38-69 — conversation, page. BE:src/main/java/com/example/english_app/service/chat/ChatResponseAssembler.java:54-74 — toConversationResponse.]

Admin cũng có menu và API chat. UC07.01 chỉ xét cặp Giáo viên–Học viên được giao trong phạm vi đồ án. Thao tác gửi dùng HTTP. WebSocket chuyển sự kiện bằng vé có hạn (mặc định 30 giây). Web còn thăm dò REST ngay cả khi có WebSocket. [W1–W3, B4, B8]
