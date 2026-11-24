# Thay đổi API cho mobile · tổng hợp sau đợt sửa lỗi hệ thống (29/10/2026)

> Quy ước chung (base path `/api/v1`, format lỗi `ErrorResponse`) như [mobile_api.md](../mobile_api.md).

Tài liệu này tổng hợp các điểm thay đổi hành vi API và logic hiển thị mà thành viên Frontend / Mobile Flutter cần nắm rõ để tránh lỗi phát sinh khi tích hợp với backend bản mới nhất.

---

## 1. Tóm tắt các thay đổi cần lưu ý

| Ưu tiên | API / Khu vực | Thay đổi chính | Flutter cần làm |
|---|---|---|---|
| **BẮT BUỘC** | `GET /ipa/tts/stream` | Yêu cầu `Authorization: Bearer <token>` (trước đây public `permitAll`) | Truyền Bearer token qua header của Audio Player |
| **BẮT BUỘC** | `PUT /users/profile` | `avatarUrl` chỉ nhận URL của file do chính user upload lên hệ thống | Đảm bảo luồng đổi avatar gọi upload file trước, lấy URL trả về rồi mới gọi update profile |
| **CẦN XỬ LÝ** | `POST /ipa/practice` | Bổ sung Rate limit AI (`429 TOO_MANY_REQUESTS`) | Hiển thị thông báo khi người dùng ấn luyện tập quá nhanh liên tục |
| **ĐÃ ĐỒNG BỘ** | Chuỗi Streak (`currentStreak`) | Thống nhất logic: trả về `0` nếu không học từ hôm kia trở về trước | Tránh hiểu nhầm là lỗi backend khi thấy chuỗi streak của user về 0 sau khi nghỉ học |
| **CẢI THIỆN** | `/skill-exercises/**` & `/ipa/practice` | Được tính vào ngày hoạt động học tập (`recordActivityDay`) | Học viên chỉ cần luyện kỹ năng hoặc IPA là được cộng ngày duy trì chuỗi Streak |
| **AN TOÀN** | `GET /onboarding/placement/result` | Điểm các kỹ năng trong `skillScores` không bao giờ null (mặc định 0) | An tâm parse int/short không lo crash 500 do null unboxing |
| **BỔ SUNG** | `POST /onboarding/goal-survey` | Hỗ trợ và lưu chính thức trường `otherGoalText` (tối đa 200 ký tự) | Có thể gửi text khi học viên chọn mục tiêu khác/tùy biến |

---

## 2. Chi tiết các thay đổi

### 2.1. Audio Stream TTS (`GET /ipa/tts/stream`) — **BẮT BUỘC TOKEN**

- **Hành vi cũ:** API này mở công khai (`permitAll()`).
- **Hành vi mới:** Bắt buộc gửi kèm Header `Authorization: Bearer <accessToken>`.
- **Lưu ý Flutter:**
  Nếu dùng thư viện audio (`just_audio`, `audioplayers`), cần truyền header khi load URL audio thay vì chỉ truyền link raw:

```dart
// Ví dụ với just_audio
final audioSource = AudioSource.uri(
  Uri.parse('$baseUrl/ipa/tts/stream?text=$encodedText&voice=$voice'),
  headers: {
    'Authorization': 'Bearer $accessToken',
  },
);
await player.setAudioSource(audioSource);
```

```dart
// Ví dụ với audioplayers
await audioPlayer.play(
  UrlSource(
    '$baseUrl/ipa/tts/stream?text=$encodedText&voice=$voice',
  ),
  headers: {
    'Authorization': 'Bearer $accessToken',
  },
);
```

---

### 2.2. Cập nhật Avatar (`PUT /users/profile`)

- **Hành vi cũ:** Cho phép truyền bất kỳ URL nào vào trường `avatarUrl`.
- **Hành vi mới:** Backend kiểm tra bảo mật nghiêm ngặt. `avatarUrl` phải là URL file thuộc quyền sở hữu của user đã được upload qua endpoint:
  `POST /api/v1/files/upload` (hoặc avatar mặc định từ Google OAuth).
- **Lưu ý Flutter:**
  - Không truyền link ảnh tùy ý từ internet hoặc link file của user khác.
  - Luồng đúng: Chọn ảnh -> Gọi `POST /api/v1/files/upload` -> Nhận `fileUrl` -> Gọi `PUT /api/v1/users/profile` với `avatarUrl = fileUrl`.

---

### 2.3. Luyện phát âm IPA (`POST /ipa/practice`)

- Đã được bọc cơ chế `@RateLimitedAi`: nếu người dùng nhấn ghi âm nộp bài liên tục vượt ngưỡng cho phép, backend sẽ trả về HTTP `429`:
  - `code`: `1015` hoặc `1016` (hoặc mã rate limit tương ứng)
  - `message`: Yêu cầu thử lại sau vài giây
- Flutter nên disable nút "Gửi bài / Chấm điểm" trong khi đang đợi kết quả để tránh spam request.
- XP nhận được đã có trần tối đa mỗi ngày và chỉ cộng khi điểm phát âm đạt chuẩn (không cộng nếu điểm quá thấp để chống spam farm điểm).

---

### 2.4. Hiển thị chuỗi học tập (Streak) trên Dashboard & Profile

- **Quy tắc mới:** Chuỗi streak chỉ được duy trì nếu học viên học trong ngày hôm nay hoặc hôm qua.
  - Nếu ngày hoạt động gần nhất cách hôm nay $\ge 2$ ngày: `currentStreak` sẽ tự động hiển thị là `0`.
  - Mọi màn hình gọi `TodayPlan`, `StudentStat`, `ProgressSummary`, `Course` đều hiển thị đồng nhất cùng một giá trị streak này.
- **Ghi nhận streak mới:** Giờ đây khi học viên nộp bài luyện kỹ năng (`/skill-exercises`) hoặc hoàn thành bài luyện phát âm IPA, backend đều tự động cập nhật ngày học hôm nay và duy trì chuỗi streak (trước đây chỉ minigame hoặc bài học khóa học mới ghi nhận).

---

### 2.5. Khảo sát mục tiêu Onboarding (`POST /onboarding/goal-survey`)

- Request body hỗ trợ thêm trường:
```json
{
  "learningGoal": "GENERAL",
  "otherGoalText": "Luyện thi học bổng du học đạt IELTS 7.0",
  "focusSkills": ["LISTENING", "SPEAKING"],
  "dailyStudyMinutes": 30
}
```
- `otherGoalText`: chuỗi tối đa 200 ký tự. Backend đã lưu vào profile học viên và đọc ra đầy đủ khi sinh kế hoạch học tập.

---

### 2.6. Điểm Placement Test (`GET /onboarding/placement/result`)

- Response mục `skillScores` và `skillResults`:
  - Luôn đảm bảo trả về số nguyên hợp lệ (`0` đến `100`), không bao giờ là `null` ngay cả khi học viên bỏ qua bài test hoặc chưa có dữ liệu chấm của một kỹ năng nào đó.
  - Flutter có thể parse trực tiếp thành `int` mà không cần fallback thủ công tránh lỗi crash unboxing.
