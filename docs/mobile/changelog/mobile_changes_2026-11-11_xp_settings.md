# Thay đổi API cho Mobile — XP và mục tiêu hằng ngày do admin cấu hình (11/11/2026)

> Base path: `/api/v1`, header `Authorization: Bearer <access-token>`, response bọc trong `ApiResponse<T>`.

## Tóm tắt

| Loại | Endpoint | Ghi chú |
|---|---|---|
| THAY ĐỔI | `GET /onboarding/status` | thêm field `dailyGoalOptions` (danh sách mức mục tiêu XP/ngày) |
| THAY ĐỔI | `POST /onboarding/settings` | `dailyGoalXp` phải thuộc `dailyGoalOptions`, không còn cố định 10/20/30/50 |
| THAY ĐỔI HÀNH VI | các API trả `xpEarned` | số XP mỗi hành động do admin cấu hình, không còn là hằng số |
| SỬA LỖI | `/leaderboard/*`, `/leagues/*` | XP từ speaking giờ được tính vào bảng xếp hạng tuần và giải đấu |
| THAY ĐỔI HÀNH VI | `GET /leagues/me` | số người mỗi nhóm, số người lên/xuống hạng và XP tối thiểu có thể khác nhau giữa các tuần |

Không có field nào bị đổi tên, xóa hay đổi kiểu. Không có thay đổi phá vỡ (breaking).

## 1. `GET /onboarding/status` — field mới `dailyGoalOptions`

```json
{
  "nextStep": "SETTINGS",
  "dailyGoalXp": null,
  "dailyGoalOptions": [10, 20, 30, 50]
}
```

- `dailyGoalOptions`: `number[]`, luôn có, từ 2 đến 6 phần tử, tăng dần. Mặc định `[10, 20, 30, 50]`; admin có thể đổi.
- App dựng màn chọn mục tiêu từ danh sách này, **không hard-code** 10/20/30/50.
- `dailyGoalXp` của học viên đã chọn trước đây vẫn giữ nguyên dù admin đã bỏ mức đó khỏi danh sách.

## 2. `POST /onboarding/settings`

Body không đổi:

```json
{ "dailyGoalXp": 20, "reminderTime": "20:30:00" }
```

| HTTP | code | message | Khi nào | Mobile nên làm gì |
|---|---|---|---|---|
| 400 | 4001 | Dữ liệu không hợp lệ | `dailyGoalXp` không thuộc `dailyGoalOptions` hiện tại | gọi lại `GET /onboarding/status`, cho học viên chọn lại từ danh sách mới |

Gửi lại đúng mục tiêu đã lưu sau khi onboarding hoàn tất vẫn trả thành công (idempotent), kể cả khi admin đã bỏ mức đó.

## 3. Số XP của từng hành động

Admin có thể đổi số XP cho: mini-game, ôn từ vựng (theo mức đánh giá), luyện phát âm (theo mức điểm và trần XP/ngày), speaking.

- **Luôn dùng `xpEarned` server trả về** để hiển thị "+N XP"; không tự tính hoặc hard-code số XP trên app.
- `speedBonus` (trong kết quả trả lời mini-game) là `true` khi câu đúng, đủ nhanh theo ngưỡng hiện hành **và** admin đang bật thưởng nhanh (số XP thưởng > 0). Ngưỡng "nhanh" (mặc định 3 giây) cũng do admin cấu hình, nên không hiển thị cứng "trả lời trong 3 giây".
- Thay đổi chỉ áp dụng cho XP nhận sau thời điểm admin lưu; XP đã nhận không bị tính lại.
- Có độ trễ tối đa khoảng 30 giây trước khi mọi máy chủ dùng giá trị mới.

## 4. Sửa lỗi: XP speaking trong bảng xếp hạng

Trước đây XP từ speaking được cộng vào tổng XP nhưng không vào XP theo ngày, nên bảng xếp hạng tuần/tháng và giải đấu hằng tuần bỏ sót. Giờ đã được tính; XP speaking từ lúc XP theo ngày bắt đầu được ghi nhận cũng đã được bù. Bảng xếp hạng có thể thay đổi thứ hạng so với trước.

## 5. Giải đấu: quy tắc do admin cấu hình, áp dụng từ tuần sau

Admin có thể đổi số người mỗi nhóm, số người lên hạng, số người xuống hạng và XP tối thiểu để lên hạng. Thay đổi **chỉ áp dụng từ tuần kế tiếp** (thứ Hai 00:00), không bao giờ đổi giữa tuần đang diễn ra; mỗi tuần được chốt theo đúng quy tắc của tuần đó.

- Shape của `GET /leagues/me` không đổi. Dùng các field trả về (`cohortSize`, `promoteSlots`, `demoteSlots`, `minXpToPromote`) để hiển thị, **không hard-code** 30/10/5/10 trong giao diện hay lời giải thích.
- Trong một tuần, các giá trị này không đổi; sang tuần mới có thể khác.

## Hành động cần làm phía mobile
- [ ] Màn chọn mục tiêu XP/ngày: đọc `dailyGoalOptions` từ `GET /onboarding/status` thay vì danh sách cố định.
- [ ] Xử lý `400 / 4001` ở `POST /onboarding/settings` bằng cách tải lại danh sách.
- [ ] Không hard-code số XP hay ngưỡng trả lời nhanh trong giao diện; dùng `xpEarned` và `speedBonus`.
- [ ] Giải đấu: hiển thị `cohortSize`, `promoteSlots`, `demoteSlots`, `minXpToPromote` từ `GET /leagues/me`, không hard-code.
