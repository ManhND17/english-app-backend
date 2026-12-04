# Vận hành job thông báo xếp hạng hằng ngày

Job `LeaderboardNotificationJob` chạy lúc 19:30 giờ VN, đã gắn ShedLock nên chạy nhiều instance vẫn chỉ một nơi thực thi. Mỗi lần chạy:
1. Xếp hạng XP tuần của toàn hệ thống và của từng khóa `IN_PROGRESS`.
2. So với snapshot của hôm qua (do chính job này lưu) để biết ai lên hay xuống hạng. Thứ Hai không so với tuần trước.
3. Lưu snapshot hôm nay (thay thế snapshot cùng ngày nếu chạy lại; giữ 14 ngày).
4. Đưa thông báo vào outbox với key `leaderboard:{global|course}:{yyyy-MM-dd}:{userId}`, nên chạy lại không gửi trùng.

Kết quả mỗi ngày nằm ở bảng `leaderboard_job_runs` (`SUCCESS`, `PARTIAL` nếu có khóa lỗi, `FAILED`).

## Cấu hình

| Thuộc tính | Mặc định | Ý nghĩa |
|---|---|---|
| `leaderboard.notification.enabled` | `false` | Công tắc chính. Tắt thì job không làm gì |
| `leaderboard.notification.dry-run` | `false` | Bật thì vẫn xếp hạng, lưu snapshot và ghi log/đếm số sẽ gửi, nhưng không gửi |
| `leaderboard.notification.cron` | `0 30 19 * * *` | Giờ chạy (giờ VN) |
| `leaderboard.notification.course-metric` | `XP` | `XP` hoặc `STUDY_TIME` cho thông báo khóa học |

Biến môi trường tương ứng: `LEADERBOARD_NOTIFICATION_ENABLED`, `LEADERBOARD_NOTIFICATION_DRY_RUN`, `LEADERBOARD_NOTIFICATION_CRON`, `LEADERBOARD_NOTIFICATION_COURSE_METRIC` (khai báo trong `application.yaml`).

## Triển khai an toàn

1. Deploy với `enabled=false`; migration V112–V114 tự chạy.
2. Bật `enabled=true`, `dry-run=true` trên staging vài ngày; kiểm tra `leaderboard_job_runs` và log `Leaderboard daily run`.
3. Ngày đầu tiên không có snapshot nên chưa có thông báo "lên/xuống hạng"; từ ngày thứ hai trở đi mới có.
4. Chuyển `dry-run=false` để gửi thật.

## Giới hạn đã biết

- Outbox gửi FCM tuần tự từng token; với vài chục nghìn người dùng, việc gửi hết có thể mất hàng chục phút sau 19:30. Nếu cần nhanh hơn, gộp gửi theo lô (`sendEachForMulticast`).
- Xếp hạng toàn hệ thống nạp toàn bộ người tham gia vào bộ nhớ một lần mỗi ngày; ổn tới khoảng vài trăm nghìn người.
- XP theo ngày chỉ có từ khi triển khai V112.

## API quản trị (ADMIN, web)

| Method | Endpoint | Mô tả |
|---|---|---|
| GET | `/api/v1/admin/leaderboards/global?metric=&period=&q=&page=&size=` | BXH toàn hệ thống có phân trang, tìm theo tên hoặc email (size tối đa 100). Hạng luôn là hạng thật, tìm kiếm không đổi hạng |
| GET | `/api/v1/admin/leaderboards/global/export?metric=&period=` | Xuất CSV (UTF-8 có BOM, tối đa 50.000 dòng, tên bắt đầu bằng `= + - @` được vô hiệu hóa công thức) |
| GET / POST / DELETE | `/api/v1/admin/leaderboards/exclusions[/{userId}]` | Danh sách, thêm (kèm lý do, lưu người thực hiện) và gỡ loại trừ; chỉ áp dụng cho học viên |
| GET | `/api/v1/admin/leaderboards/job-runs?limit=` | Lịch sử chạy job |
| POST | `/api/v1/admin/leaderboards/job-runs/rerun?dryRun=` | Chạy lại job của hôm nay ở nền (202). Chỉ hôm nay vì job xếp hạng theo thời điểm hiện tại. `dryRun=false` bị từ chối khi `leaderboard.notification.enabled=false`; 409 nếu job đang chạy |

Teacher dùng `GET /api/v1/leaderboards/global` (top 100, chỉ đọc), trang web ở menu **Bảng xếp hạng**.

## Giải đấu hằng tuần (league)

Job `LeagueJob` chạy lúc 00:05 giờ VN, có `@SchedulerLock`. Mặc định **tắt**.

| Thuộc tính | Mặc định | Ý nghĩa |
|---|---|---|
| `league.enabled` | `false` | Công tắc chính. Tắt thì job không chạy và `GET /leagues/me` trả 404 (mã 9473) |
| `league.cron` | `0 5 0 * * *` | Giờ chạy (giờ VN) |
| `league.cohort-size` | `30` | Số học viên mục tiêu mỗi nhóm; nhóm được chia đều, không nhóm nào vượt cỡ này |
| `league.promote-count` | `10` | Tối đa bao nhiêu người đầu nhóm lên hạng (không quá một phần ba nhóm) |
| `league.demote-count` | `5` | Tối đa bao nhiêu người cuối nhóm xuống hạng (không quá một phần sáu nhóm) |
| `league.min-xp-to-promote` | `10` | XP tối thiểu trong tuần để được lên hạng |

Bật bằng biến môi trường `LEAGUE_ENABLED=true` (giờ chạy: `LEAGUE_CRON`). Bốn giá trị nhóm/lên/xuống hạng ở trên chỉ là mặc định; admin sửa trong Cài đặt hệ thống, nhóm Giải đấu. Tab Giải đấu trên web hiện cảnh báo khi tính năng đang tắt (`enabled` trong `GET /admin/leagues/overview`).

Mỗi lần chạy (an toàn khi lặp lại, kết quả ghi trong `leaderboard_job_runs` với `job_type = LEAGUE_DAILY`):
1. Chốt mọi nhóm `ACTIVE` đã hết tuần: xếp hạng theo XP, lưu hạng, XP, kết quả và cập nhật hạng giải của từng người. Mỗi nhóm một transaction và có khóa trạng thái nên hai lần chạy không chốt trùng.
2. Thứ Hai và thứ Ba (hoặc khi tuần chưa có nhóm nào): xếp người có XP tuần trước vào nhóm mới theo hạng mới, chia ngẫu nhiên nhưng cố định theo tuần.
3. Xếp người có XP giữa tuần mà chưa có nhóm vào nhóm ít người nhất cùng hạng (khóa advisory theo tuần và hạng, nên nhiều yêu cầu cùng lúc không làm đầy quá cỡ hay tạo nhóm trùng).
4. Thứ Hai và thứ Ba: gửi `LEAGUE_RESULT` (khóa idempotent `league:result:{tuần}:{userId}`).

Trong bảng `leaderboard_job_runs` của job giải đấu: `global_notifications` = số thông báo, `course_count` = số nhóm đã chốt, `course_notifications` = số học viên đã xếp nhóm.

API quản trị giải đấu (chỉ ADMIN; teacher và học viên nhận 403). Web: Bảng xếp hạng, tab Giải đấu; vị trí đang xem (tuần, hạng, nhóm, học viên) nằm trong URL nên gửi link được.

| Method | Endpoint | Mô tả |
|---|---|---|
| GET | `/api/v1/admin/leagues/weeks?limit=` | Các tuần đã có nhóm, mới nhất trước; luôn gồm tuần hiện tại |
| GET | `/api/v1/admin/leagues/overview?weekStart=` | Số nhóm, số người theo hạng; tuần đã chốt có thêm lên/xuống/giữ hạng. Bỏ trống `weekStart` là tuần hiện tại. Sai tuần (không phải thứ Hai hoặc ở tương lai): 400, mã 9474 |
| GET | `/api/v1/admin/leagues/cohorts?tier=&weekStart=&page=&size=` | Các nhóm của một hạng trong tuần (phân trang, tối đa 100): số thứ tự nhóm, số người, tổng XP, XP cao nhất |
| GET | `/api/v1/admin/leagues/cohorts/{cohortId}` | Từng thành viên của nhóm: tên, email, XP, thứ hạng, vùng. Tuần đang diễn ra là vùng dự kiến theo luật của tuần đó; tuần đã chốt là kết quả đã lưu. Người bị loại, tự ẩn hoặc tài khoản khóa vẫn hiện, không có hạng, kèm lý do. Nhóm không tồn tại: 404, mã 9475 |
| GET | `/api/v1/admin/leagues/students?q=` | Tìm học viên theo tên hoặc email (tối đa 20): hạng và nhóm tuần này |
| GET | `/api/v1/admin/leagues/students/{userId}` | Hạng hiện tại, nhóm và thứ hạng tuần này, lịch sử các tuần đã chốt |
| GET | `/api/v1/admin/leagues/job-runs` | Lịch sử chạy job |
| POST | `/api/v1/admin/leagues/job-runs/rerun` | Chạy lại job của hôm nay (nền, an toàn khi lặp lại) |

Số thứ tự nhóm ("Nhóm 3") là vị trí của nhóm trong hạng và tuần đó, ổn định vì nhóm chỉ được thêm. Việc loại học viên khỏi bảng xếp hạng và đưa trở lại được ghi vào Nhật ký quản trị (`LEADERBOARD_EXCLUDED`, `LEADERBOARD_INCLUDED`).

### Triển khai

1. Deploy với `league.enabled=false`; migration V115 tự chạy.
2. Bật `league.enabled=true`. Học viên có XP sẽ được xếp nhóm ngay lần đầu mở màn Giải đấu hoặc ở job đêm đầu tiên. Tuần đầu tiên mọi người ở hạng Đồng; kết quả lên và xuống hạng đầu tiên xuất hiện sáng thứ Hai kế tiếp.
3. Nhóm nhỏ vào giữa tuần (ít người) có ít người lên hạng hơn theo quy tắc một phần ba; đây là chủ ý để không ai lên hạng chỉ vì nhóm quá vắng.

## Kết quả đo tải (100.000 học viên, 700.000 dòng hoạt động, Postgres 15 trong Docker trên máy phát triển)

Test `LeaderboardLoadPostgresIntegrationTest` (tắt mặc định; chạy với `LEADERBOARD_LOAD_TEST=true` trên DB dùng một lần):

| Thao tác | Thời gian |
|---|---|
| Top 50 và cửa sổ quanh người xem (XP tuần) | 0,5 giây |
| Chỉ hạng của người xem (widget Home) | 0,4 giây |
| Top 50 theo thời gian học | 0,4 giây |
| Xếp hạng đầy đủ cả 100.000 người (đầu vào job thông báo) | 1,0 giây |
| Trang admin ở offset 50.000 | 0,6 giây |
| Tìm theo tên ở trang admin | 0,5 giây |
| Xếp hạng mọi thời gian (hai tuần dữ liệu) | 0,5 giây |
| Job giải đấu hằng tuần: chốt 3.334 nhóm, xếp 99.995 người vào nhóm mới, tạo 99.979 thông báo (outbox giả) | 76 giây |
| Bảng xếp hạng một nhóm | 13 ms |

Lưu ý khi đọc số liệu:
- Đo trong một transaction duy nhất trên máy phát triển, nên môi trường thật có thể khác; hãy chạy lại trên bản sao dữ liệu thật trước khi bật ở quy mô lớn.
- Thời gian "tạo thông báo" dùng outbox giả. Trên thật, mỗi lần `enqueue` là một transaction và một sự kiện gửi riêng, nên với 100.000 người đây mới là phần chậm nhất (xem mục Giới hạn đã biết).
