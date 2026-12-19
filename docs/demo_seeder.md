# Dữ liệu người dùng mô phỏng

Tạo một tập người dùng mô phỏng có lịch sử nhiều tháng để hệ thống trông như đang vận hành thật: học viên, giáo viên, khóa học, bài nộp, gói trả phí, bảng xếp hạng và giải đấu tuần. Nội dung học (từ vựng, ngữ pháp, bài luyện) **không** do seeder tạo; seeder chỉ dùng nội dung đã xuất bản.

Mỗi tài khoản seeder tạo ra được ghi vào bảng `demo_seed_accounts`. Lần tạo lại chỉ xóa đúng các tài khoản này cùng dữ liệu của chúng (khóa học của giáo viên mô phỏng, bài nộp, đơn mua…), không bao giờ xóa tài khoản thật. Lưu ý: phần dựng lại giải đấu các tuần cũ cũng xếp nhóm cho học viên thật nếu họ có XP trong các tuần đó.

## Bật

| Biến môi trường | Mặc định | Ý nghĩa |
|---|---|---|
| `DEMO_SEEDER_ENABLED` | `false` | Bật seeder và endpoint admin |
| `DEMO_SEEDER_PASSWORD` | trống | Mật khẩu chung của nhân vật chính, giáo viên và học viên đăng nhập bằng e-mail (bắt buộc) |
| `DEMO_SEEDER_RUN_ON_STARTUP` | `false` | Tự tạo khi khởi động nếu chưa có tài khoản mô phỏng nào |
| `DEMO_SEEDER_LEARNER_COUNT` | `296` | Số học viên nền (ngoài 4 nhân vật chính) |
| `DEMO_SEEDER_TEACHER_COUNT` | `8` | Số giáo viên |
| `DEMO_SEEDER_HISTORY_DAYS` | `182` | Ngày đăng ký trải đều trong ngần này ngày gần nhất |
| `DEMO_SEEDER_PAYING_SHARE` | `0.18` | Tỉ lệ học viên từng mua gói trả phí |
| `LEAGUE_ENABLED` | `false` | Cần `true` để app hiển thị giải đấu |

Tạo lại bằng tay: `POST /api/v1/admin/demo-seed` (ADMIN), chạy nền và trả về ngay (202); xem tiến độ và kết quả (gồm e-mail giáo viên) bằng `GET /api/v1/admin/demo-seed`. Endpoint chỉ tồn tại khi `DEMO_SEEDER_ENABLED=true`.

## Tài khoản

| E-mail | Hồ sơ |
|---|---|
| `minhanh.nguyen2004@gmail.com` | Học 6 tháng, chuỗi ~120 ngày, A2 lên B1 qua bài kiểm tra cuối kỳ |
| `tranquocbao.97@gmail.com` | Học 3 tháng, lúc học lúc nghỉ |
| `lethuha.0312@gmail.com` | Mới học 2 tuần, A1 |
| `phamduchuy.hn@gmail.com` | Học 2 tháng rồi bỏ 3 tuần nay |
| Giáo viên | Tên và e-mail sinh ngẫu nhiên (cố định theo `randomSeed`), xem trong kết quả `GET /api/v1/admin/demo-seed` |
| Học viên nền | Tên Việt, e-mail Gmail; ~40% đăng nhập Google (không đăng nhập được bằng mật khẩu) |

Tài khoản mô phỏng mang địa chỉ Gmail trông thật. Vì vậy chức năng quên mật khẩu không gửi mã cho các tài khoản này, để chủ thật của địa chỉ không chiếm được tài khoản.

## Cách dựng lịch sử

- **Nhân vật chính**: mỗi ngày học, từ vựng được ôn theo FSRS thật (`WordMemory`). Bài luyện, phát âm và luyện nói tạo bản ghi thật (lượt làm bài và câu trả lời, nhật ký phát âm, buổi nói có lượt thoại và báo cáo). Sự kiện học được chạy qua đúng các consumer thật (`LearningEventProcessor`), nên thời gian học, kỹ năng, mốc thành tích và ảnh chụp tiến độ khớp như học viên thật.
- **Học viên nền**: cùng loại bản ghi, nhưng cả lịch sử được tính trong bộ nhớ rồi ghi một lần cho mỗi người. Sự kiện học lưu ở trạng thái đã xử lý; thời gian học theo đúng quy tắc của consumer thời gian học. Có 4 kiểu người học: bỏ ngang sau vài ngày, thỉnh thoảng, đều đặn, rất chăm. Lượng đăng ký tăng dần về gần đây, và ngày cuối tuần ít người học hơn.
- **Khóa học**: giáo viên mô phỏng có khóa học ở nhiều trạng thái (đã kết thúc, đang học, đang tuyển sinh, nháp), với tuần học, hoạt động, bài tập gắn nội dung thật, học viên ghi danh, yêu cầu vào khóa, bài nộp và điểm chấm.
- **Gói trả phí**: thuê bao Google Play mô phỏng (môi trường PRODUCTION) với đơn mua theo từng kỳ (mua mới, gia hạn), một số huỷ, hoàn tiền hoặc gia hạn lỗi. Dữ liệu này hiện trong thống kê doanh thu của trang tổng quan.
- Giải đấu được dựng lại từng ngày bằng `LeagueService.replay` (cùng luật chia nhóm, lên/xuống hạng; không gửi thông báo).
- Không tạo lộ trình học; không đụng `item_difficulties` và `today_plans`.
- Cùng `randomSeed` cho cùng lịch sử, nên kịch bản demo không đổi giữa các lần tạo lại.

## Tài khoản demo đầy đủ

Thêm đúng một học viên đã dùng mọi phần của ứng dụng, **không đụng tới tài khoản hay dữ liệu khác** (khác với tạo lại toàn bộ ở trên). Cần `DEMO_SEEDER_ENABLED=true`; không cần `DEMO_SEEDER_PASSWORD` vì mật khẩu nằm trong yêu cầu.

`POST /api/v1/admin/demo-seed/showcase` (ADMIN), chạy nền và trả về ngay (202); xem kết quả bằng `GET /api/v1/admin/demo-seed/showcase`.

```json
{"email": "demo2004@gmail.com", "fullName": "Nguyễn Văn Nam", "password": "..."}
```

- Lộ trình đầu (A2, mục tiêu giao tiếp) học xong hết các chặng; lộ trình mới (B1 lên B2) được tạo bằng bộ sinh lộ trình thật, đang học dở khoảng 35%.
- Mỗi ngày học làm đúng nội dung của một ngày trong chặng (từ vựng, bài đọc, nghe, ngữ pháp, phát âm, luyện nói) qua cùng sự kiện học và consumer như người dùng thật, nên tiến độ lộ trình do chính hệ thống tính. Thêm luyện tập ngoài lộ trình, chuỗi 24 ngày học tới hôm nay và gói trả phí còn hạn.
- Gọi lại sẽ thay đúng tài khoản này (tìm theo e-mail trong `demo_seed_accounts`); e-mail của tài khoản thật thì bị từ chối.
- Tài khoản mang kiểu `PERSONA`, nên lần tạo lại toàn bộ ở trên sẽ xóa nó; gọi lại endpoint này để thêm lại.
- Không tạo khóa học, giải đấu, báo cáo bài kiểm tra cuối kỳ cho tài khoản này.

Hai trường tùy chọn:

- `level` (mặc định `A2`): cấp của lộ trình đầu; lộ trình sau lên một cấp.
- `readyForFinalTest` (mặc định `false`): `true` thì học viên dừng khi vừa học xong lộ trình đầu, **chưa làm bài đánh giá cuối lộ trình** (để tự demo phần đó), không có lộ trình thứ hai. Vẫn có chuỗi ngày học, ôn từ vựng theo lịch FSRS, luyện tập ngoài lộ trình và gói trả phí.

```json
{"email": "...", "fullName": "...", "password": "...", "level": "B1", "readyForFinalTest": true}
```

Mỗi e-mail có lịch sử học riêng (bộ sinh ngẫu nhiên lấy hạt giống theo e-mail), nên tạo nhiều tài khoản không bị trùng nhịp học.

## Hoàn thành lộ trình của một học viên có sẵn

Dùng khi cần một tài khoản thật (đã làm bài xếp lớp, đã có lộ trình) ở trạng thái "học xong lộ trình, chưa làm bài kiểm tra cuối khóa" để tự demo phần kiểm tra. Cần `DEMO_SEEDER_ENABLED=true`.

`POST /api/v1/admin/demo-seed/complete-roadmap` với `{"email": "..."}` (ADMIN), chạy nền; xem kết quả bằng `GET /api/v1/admin/demo-seed/complete-roadmap`.

- Nội dung trong lộ trình đã bị xóa hoặc gỡ xuất bản sau khi tạo lộ trình (bài đó không bao giờ hoàn thành được, nên lộ trình không bao giờ xong) được thay bằng nội dung cùng loại, cùng cấp chưa có trong lộ trình; số bài bị thay nằm ở `replacedContent`. Phát âm không thay.
- Chỉ làm các bài **chưa xong** của lộ trình hiện tại; dữ liệu đã có được giữ nguyên, nên gọi lại không làm thêm gì.
- Bài học rải từ ngày tạo lộ trình đến **hôm qua** (lộ trình mới tạo thì nhiều ngày học dồn vào một ngày), qua cùng sự kiện học và consumer như người dùng thật; hôm nay để trống để học viên tự học tiếp chuỗi ngày.
- Không phát sự kiện bài kiểm tra cuối khóa và không tạo lộ trình mới.
- Tài khoản **không** được ghi vào `demo_seed_accounts`, nên lần tạo lại toàn bộ không xóa nó.
- Không nên dùng app bằng tài khoản đó trong lúc chạy (vài phút): sự kiện phát sinh trong khoảng này cũng bị lùi ngày.

## Tắt sau khi tạo

Sau khi dữ liệu đã tạo xong, có thể đặt lại `DEMO_SEEDER_ENABLED=false`: dữ liệu vẫn còn, chỉ endpoint tạo lại biến mất. Muốn làm mới (vì lịch sử tính theo "hôm nay"), bật lại rồi gọi `POST /api/v1/admin/demo-seed`.
