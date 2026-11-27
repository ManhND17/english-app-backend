# Mobile API integration notes

Tài liệu này tổng hợp các contract mobile đã thay đổi. Các đợt thay đổi gần đây:

- Đợt 03/11/2026 (Chi tiết âm tiết syllables & âm vị chuẩn IPA khi chấm phát âm): [mobile_changes_2026-11-03.md](changelog/mobile_changes_2026-11-03.md)
- Đợt 30/10/2026 (Báo cáo cuối khóa & tạo lộ trình tiếp theo): [mobile_changes_2026-10-30.md](changelog/mobile_changes_2026-10-30.md)
- Đợt 29/10/2026 (TTS token, avatar upload, rate-limit IPA, chuẩn hóa streak): [mobile_changes_2026-10-29.md](changelog/mobile_changes_2026-10-29.md)
- Đợt 28/10/2026 (Đăng ký xác minh OTP): [mobile_changes_2026-10-28.md](changelog/mobile_changes_2026-10-28.md)
- Đợt 27/10/2026 (Quên mật khẩu OTP): [mobile_changes_2026-10-27.md](changelog/mobile_changes_2026-10-27.md)
- Đợt 23/10/2026: [mobile_changes_2026-10-23.md](changelog/mobile_changes_2026-10-23.md)

Contract chuyên biệt:

- Onboarding/placement/weekly roadmap: [../onboarding/onboarding_placement_roadmap.md](../onboarding/onboarding_placement_roadmap.md)
- Today Plan và adaptive learning: [../adaptive_learning/adaptive_learning_mobile_guide.md](../adaptive_learning/adaptive_learning_mobile_guide.md)
- Custom speaking scenarios: [../speaking/custom_scenario_mobile_guide.md](../speaking/custom_scenario_mobile_guide.md)
- Luyện Đọc · Nghe · Ngữ pháp: [../skill_practice/skill_practice_mobile_guide.md](../skill_practice/skill_practice_mobile_guide.md)
- Thông báo và push: [notifications_mobile_guide.md](../notifications/notifications_mobile_guide.md)
- Khóa học (tuần học, giáo trình, tài liệu, bài tập, nộp bài): [course_mobile_guide.md](../course/course_mobile_guide.md)
- Chat Giáo viên – Học viên Pro Max (REST + WebSocket realtime + FCM): [../chat/chat_mobile_guide.md](../chat/chat_mobile_guide.md)
- Kiểm tra cuối khóa, báo cáo và lộ trình tiếp theo: [../final_assessment/final_assessment_mobile_guide.md](../final_assessment/final_assessment_mobile_guide.md)
- Lịch sử lộ trình và bài kiểm tra (xem lại từng câu): [student_history_mobile_guide.md](../onboarding/student_history_mobile_guide.md)

## 1. Quy ước chung

- Base path: `/api/v1`.
- API người dùng yêu cầu `Authorization: Bearer <access-token>`.
- Client xử lý lỗi theo `code`; `message` dùng để hiển thị, không dùng làm business key.
- Các trường mới nên được parse theo hướng backward-compatible trong giai đoạn rollout.

## 2. Danh sách API/contract cần lưu ý

| API | Thay đổi chính |
|---|---|
| `POST /ipa/phonemes/practice` | Bổ sung `syllables` chi tiết từng âm tiết, chuẩn hóa `phonemes` ký hiệu IPA |
| `GET /learner/study-time` | Phút học hôm nay và biểu đồ 1-30 ngày |
| `GET /learner/progress/summary` | Tóm tắt tiến bộ và mốc sắp đạt gần nhất |
| `GET /learner/progress/history` | Dữ liệu biểu đồ tiến bộ 7/30/90 ngày |
| `GET /learner/milestones` | Mốc đã đạt và tiến độ tới các mốc tiếp theo |
| `GET /onboarding/roadmap/history` | Danh sách version roadmap, mới đến cũ |
| `GET /onboarding/roadmap/history/{version}` | Snapshot roadmap cũ, chỉ để xem |
| `/me/speaking-scenarios` | CRUD kịch bản luyện nói cá nhân |
| `POST /me/speaking-scenarios/suggest` | AI gợi ý form, không tự lưu |
| `GET /me/ai-usage` | Quota AI và giới hạn custom scenario |
| `POST /users/me/deletion-request` | Xóa tài khoản durable, release identity ngay |
| `GET /subscription-plans[/{id}]` | Thêm giới hạn scenario và turn |
| Speaking session responses | Thêm `studentTurnLimit` |
| `/skill-exercises/**` | Mới: bài luyện Đọc, Nghe, Ngữ pháp (danh sách, làm bài, nộp, lịch sử) |
| `GET /recommendations/today` | Thêm loại mục `SKILL_EXERCISE`, route `SKILL_EXERCISE` |
| Bài tập khóa học | Thêm `moduleType` `READING`, `LISTENING`, `GRAMMAR`, tự chấm khi nộp |
| `GET /notifications`, push FCM | Thêm `target` (nơi mở khi chạm), loại `ANNOUNCEMENT`; xem mục 7 |

## 3. Study time và roadmap history

`GET /api/v1/learner/study-time?days=7`

- `days`: 1-30, mặc định 7.
- Dùng `today.totalMinutes` và `days[].totalMinutes` để hiển thị.
- Mảng `days` luôn đủ ngày, sắp từ cũ đến mới; ngày không học có giá trị 0.
- `4001` khi `days` ngoài phạm vi.

`GET /api/v1/onboarding/roadmap/history` trả mảng version từ mới đến cũ. Mỗi item có
`version`, `cefrLevel`, `generatedAt`, `supersededAt`, `current`, `completedModules`,
`totalModules`, `progressPercent`.

`GET /api/v1/onboarding/roadmap/history/{version}` trả `summary`, snapshot `roadmap` và
`modules`. Roadmap cũ chỉ dùng để xem, không mở bài học. Version không tồn tại trả `5014`.

## 4. Account deletion

Endpoint chuẩn:

```http
POST /api/v1/users/me/deletion-request
Authorization: Bearer <access-token>
Content-Type: application/json
```

```json
{
  "confirmation": "DELETE",
  "refreshToken": "<current-refresh-token>"
}
```

Response thành công là `202 Accepted`:

```json
{
  "success": true,
  "message": "Quyền truy cập đã được thu hồi; dữ liệu tài khoản đang được xóa",
  "data": {
    "requestId": 123,
    "status": "PENDING",
    "identityReleased": true,
    "requestedAt": "2026-10-09T21:00:00",
    "scheduledAt": "2026-10-09T21:00:00",
    "completedAt": null
  }
}
```

Ý nghĩa:

- `202`: yêu cầu không thể đảo ngược đã được commit.
- `identityReleased=true`: tài khoản cũ đã bị vô hiệu hóa và email/login đã được giải phóng;
  email đó có thể đăng ký tài khoản mới.
- `PENDING`/`PROCESSING`: background worker đang xóa dữ liệu; không có nghĩa tài khoản cũ
  còn đăng nhập được.
- `COMPLETED`: background erasure hoàn tất.
- Admin/Teacher không được tự xóa bằng luồng này.

Sau `202` và `identityReleased=true`, Flutter phải:

1. Xóa access/refresh token trong secure storage.
2. Xóa cache profile, onboarding và dữ liệu người dùng.
3. Reset navigation stack về Login.
4. Thông báo quyền truy cập đã bị thu hồi và dữ liệu đang được xóa nền.
5. Không retry chỉ vì trạng thái còn `PENDING`.

Nếu timeout trước khi nhận response, có thể retry bằng authenticated session hiện tại;
backend xử lý idempotent và đánh thức worker. Endpoint cũ
`DELETE /api/v1/users/me?refreshToken=<token>` vẫn tồn tại cho build cũ nhưng đã deprecated.

## 5. Custom speaking và quota

Chi tiết request/response CRUD nằm trong tài liệu Module 3. Các điểm mobile phải hỗ trợ:

- `GET /api/v1/me/speaking-scenarios`: danh sách có phân trang.
- `POST`, `PUT`, `DELETE /api/v1/me/speaking-scenarios[/{id}]`: quản lý scenario cá nhân.
- `POST /api/v1/me/speaking-scenarios/suggest`: trừ một lượt AI, không tự lưu; timeout
  phía app nên khoảng 60 giây.
- `GET /api/v1/me/ai-usage`: trả `dailyLimit`, `usedToday`, `remainingToday`,
  `customScenarioCount`, `customScenarioLimit`, `customSessionTurnLimit`, `resetAt`, `features[]`
  (từ 26/11, xem `docs/mobile/plan_limits_guide.md`).

Mã lỗi chính: `6001` hết quota AI, `8101` scenario không tồn tại/không thuộc user,
`8102` trùng tên, `8117` đạt giới hạn scenario, `8118` AI trả suggestion không hợp lệ.
Lỗi hết lượt (`6001`, `8116`, `8117`) có `data` dạng `LimitDetails` để hiện nút nâng cấp: xem
`docs/mobile/plan_limits_guide.md`.

## 6. Subscription và speaking session

Subscription plan thêm:

| Field | Ý nghĩa |
|---|---|
| `customScenarioLimit` | Số scenario cá nhân tối đa |
| `customSessionTurnLimit` | Số lượt nói tối đa trong một custom session |

`POST /speaking-session/start`, active session, report, recover và SSE snapshot thêm
`studentTurnLimit`:

- Custom scenario: giới hạn theo gói.
- System scenario: `null`, không giới hạn theo contract này.
- Số lượt còn lại = `studentTurnLimit - số turn có speaker == STUDENT`.
- Khi bằng 0, khóa gửi và mời kết thúc session.
- Backend trả `8116` nếu vẫn gửi audio/text sau khi hết lượt.
- Hints có thể trả `phrases: []`; Flutter hiển thị trạng thái không có gợi ý.

## 7. Thông báo

Xem [notifications_mobile_guide.md](../notifications/notifications_mobile_guide.md): API danh sách / đã đọc / token, `target` và bảng
`route`, các loại thông báo, thông báo tự động, dữ liệu push FCM.

## 8. Checklist release mobile

- Model parse được các field mới nhưng không crash khi backend cũ chưa trả field.
- Account deletion chỉ logout sau `202` và `identityReleased=true`.
- Roadmap history không cho điều hướng vào bài học cũ.
- UI custom speaking hiển thị quota và khóa gửi khi hết turn.
- Lỗi được xử lý bằng numeric `code`, không so sánh message.
- Luyện kỹ năng: theo checklist trong [../skill_practice/skill_practice_mobile_guide.md](../skill_practice/skill_practice_mobile_guide.md) mục 9.
- Thông báo: theo checklist trong [notifications_mobile_guide.md](../notifications/notifications_mobile_guide.md) mục 8.
