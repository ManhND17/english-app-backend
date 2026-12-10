# Thay đổi API cho mobile · Luyện nói với AI nhanh hơn (07/11/2026)

> **Cập nhật 2026-12-02:** mục 3.2 (đọc từng câu, SSE `audio-segment`, endpoint `audio/segments/{index}`, cờ `SPEAKING_SEGMENTED_AUDIO`) đã bị gỡ vì chưa app nào dùng; sự kiện `audio` không còn trường `segmentCount`. Bảng `speaking_turn_audio_segments` bị xóa ở V156.

> Quy ước chung (base path `/api/v1`, `ApiResponse<T>`, `ErrorResponse`) như [mobile_api.md](../mobile_api.md). Luồng đầy đủ xem [../../speaking/speaking_mobile_guide.md](../../speaking/speaking_mobile_guide.md).

Backend đã phát hành phần tối ưu luyện nói. Có hai nhóm thay đổi:

- **Có hiệu lực ngay** khi BE deploy, không cần cờ. Đa số tương thích với app hiện tại; riêng mục 2.1 nên cập nhật sớm.
- **Bật bằng cờ phía BE:** `SPEAKING_AI_AUDIO_UPLOAD`, `SPEAKING_SEGMENTED_AUDIO`. Mặc định giữ hành vi cũ. BE chỉ bật cờ sau khi bản app hỗ trợ đã phát hành.

## 1. Tóm tắt

| # | Thay đổi | Hiệu lực | Flutter cần làm |
|---|---|---|---|
| 2.1 | Ghi âm im lặng hoặc quá ngắn → SSE gửi `error` ngay (`errorCode: SPEAKING_AUDIO_NO_SPEECH`). Trước đây stream treo tới khoảng 115 s rồi tự đóng | **Ngay** | Bắt `error` có `turnId` là lượt của học viên → báo "Không nghe rõ, hãy nói lại" và cho ghi âm lại. **Không** gọi retry |
| 2.2 | Sau `POST /end`, stream SSE **mở tiếp trong lúc chấm** và gửi `session` với `COMPLETED` hoặc `EVALUATION_FAILED` rồi mới đóng | **Ngay** | Không bắt buộc. Nên dùng sự kiện này thay cho việc gọi `/report` liên tục |
| 2.3 | Câu AI chưa bắt đầu khi người học bấm kết thúc sẽ bị bỏ: lượt AI có `status: SKIPPED` | **Ngay** | Chấp nhận `SKIPPED` cho cả lượt AI: ẩn đi, không coi là lỗi |
| 2.4 | Sự kiện `audio` có thêm trường `segmentCount` | **Ngay** | Bỏ qua được. Dùng khi hỗ trợ mục 3.2 |
| 2.5 | Báo cáo không còn chờ giọng AI: một câu AI lỗi tạo giọng không làm báo cáo lỗi | **Ngay** | Không cần làm gì |
| 3.1 | `audioUrl` của câu AI là **đường dẫn BE cần Bearer**, không còn là link Cloudinary. Câu trả lời sẵn sàng sớm hơn khoảng 2 s | Cờ `SPEAKING_AI_AUDIO_UPLOAD=false` | Phát audio bằng base URL + đường dẫn tương đối, kèm header `Authorization` |
| 3.2 | AI đọc **từng câu** ngay khi viết xong: SSE `audio-segment` | Cờ `SPEAKING_SEGMENTED_AUDIO=true` | Phát lần lượt từng đoạn. Khi nhận `audio` thì không phát lại cả câu |

## 2. Thay đổi có hiệu lực ngay

### 2.1 Ghi âm không có tiếng nói

Ví dụ BE gửi:

```
event: transcript
data: {"id":106,"turnIndex":4,"speaker":"STUDENT","status":"SKIPPED","errorCode":"SPEAKING_AUDIO_NO_SPEECH", ...}

event: error
data: {"sessionId":41,"turnId":106,"errorCode":"SPEAKING_AUDIO_NO_SPEECH"}
```

Sau đó stream đóng.

- **Hiển thị:** "Không nghe rõ, hãy nói lại". Không hiện câu trả lời AI cho lượt này.
- **Hành động:** mở lại nút ghi âm. Lượt `SKIPPED` không chặn lượt tiếp theo, không bị tính vào giới hạn lượt và không được chấm.
- **Không gọi** `POST /{id}/retry` hay `POST /{id}/turns/{turnId}/retry` cho mã này. Gửi một bản ghi mới bằng `Idempotency-Key` mới.
- **Phân biệt với lỗi khác:** các `errorCode` khác của lượt `FAILED` vẫn xử lý như cũ (hiện nút Thử lại).

**Nguyên nhân hay gặp:** app dừng ghi âm quá sớm. Bản ghi bị cắt khi người học vừa bắt đầu nói, nên nhận dạng giọng nói trả về rỗng. Nên ghi tối thiểu khoảng 1 s sau khi người học thả nút.

### 2.2 Stream mở tiếp trong lúc chấm

Sau `POST /speaking-session/{id}/end` (trả 202, `status: EVALUATING`), app có thể mở lại `GET /{id}/stream-response`:

```
event: session
data: {"sessionId":42,"status":"EVALUATING"}
... (heartbeat mỗi 15 s)
event: session
data: {"sessionId":42,"status":"COMPLETED"}
```

Sau đó stream đóng.

- `COMPLETED` → gọi `GET /{id}/report` một lần để lấy điểm.
- `EVALUATION_FAILED` → hiện nút **Chấm lại** (`POST /{id}/retry`).
- Stream tự đóng sau khoảng 115 s. Nếu khi đó vẫn đang chấm thì mở lại stream, hoặc gọi `/report`.
- **Trong lúc chấm**, lượt lỗi không còn gửi sự kiện `error`. Kết quả cuối được báo qua `session`.

### 2.3 Lượt AI có thể là `SKIPPED`

Trong `GET /{id}/report` và trong sự kiện `text`, lượt có `speaker: AI` có thể có `status: SKIPPED`. Đó là câu AI chưa kịp viết khi người học kết thúc. Ẩn lượt này, không hiện như lỗi.

### 2.4 `audio` có thêm `segmentCount`

```
event: audio
data: {"turnId":110,"audioUrl":"https://res.cloudinary.com/.../turn-110.mp3","segmentCount":0}
```

`segmentCount` là số đoạn `audio-segment` đã gửi cho câu này. Khi chưa bật mục 3.2 thì luôn bằng 0. Model cũ không có trường này vẫn đọc bình thường.

## 3. Thay đổi bật bằng cờ (cần bản app mới)

### 3.1 Phát audio AI từ BE (`SPEAKING_AI_AUDIO_UPLOAD=false`)

```
event: audio
data: {"turnId":110,"audioUrl":"/api/v1/speaking-session/42/turns/110/audio","segmentCount":0}
```

- `audioUrl` là đường dẫn tương đối. URL đầy đủ = base URL của server (không có `/api/v1`) + `audioUrl`.
- **Bắt buộc** gửi header `Authorization: Bearer <accessToken>`. Ví dụ với `just_audio`: `AudioSource.uri(Uri.parse(fullUrl), headers: {'Authorization': 'Bearer $token'})`.
- Trả về MP3 thô (`audio/mpeg`, `Cache-Control: no-store`). Mã lỗi:
  - `409/8106`: giọng đang được tạo;
  - `404/8108`: không có dữ liệu âm thanh;
  - `404/8103`: sai phiên hoặc sai lượt.
- **Viết code phát audio xử lý được cả hai dạng:** URL tuyệt đối (`https://…`) thì phát thẳng, URL tương đối thì ghép base URL và thêm Bearer. Như vậy bản app mới chạy được dù BE bật hay tắt cờ.
- `GET /{id}/report` và lịch sử cũng trả `audioUrl` theo đúng dạng này.

### 3.2 Đọc từng câu (`SPEAKING_SEGMENTED_AUDIO=true`)

AI bắt đầu đọc câu đầu tiên trong khi vẫn đang viết các câu sau.

```
event: text-final
data: {...lượt AI 110, transcriptText đầy đủ...}

event: audio-segment
data: {"turnId":110,"segmentIndex":0,"audioUrl":"/api/v1/speaking-session/42/turns/110/audio/segments/0"}

event: audio-segment
data: {"turnId":110,"segmentIndex":1,"audioUrl":"/api/v1/speaking-session/42/turns/110/audio/segments/1"}

event: audio
data: {"turnId":110,"audioUrl":"...","segmentCount":2}

event: done
data: {"sessionId":42,"turnId":110}
```

Thứ tự trên chỉ là ví dụ: `audio-segment` có thể tới trước `text-final`.

**Cách phát:**
1. Mỗi lượt AI có một hàng đợi phát. Nhận `audio-segment` thì thêm vào hàng đợi theo `segmentIndex`. Đoạn đầu tiên tới thì phát ngay. Endpoint đoạn: `GET /speaking-session/{id}/turns/{turnId}/audio/segments/{index}`, MP3, cần Bearer như mục 3.1.
2. **Bỏ trùng theo `(turnId, segmentIndex)`.** Khi kết nối lại, BE gửi lại các đoạn từ index 0.
3. Nhận `audio` (đủ cả câu):
   - `segmentCount > 0` và app **đã phát** các đoạn: không phát lại. Lưu `audioUrl` để người học bấm nghe lại sau.
   - `segmentCount = 0`: câu được đọc một lần, phát `audioUrl` như cũ. Trường hợp này xảy ra khi đọc từng câu bị lỗi và BE đã đọc lại cả câu.
   - Vào màn hình muộn, chưa phát đoạn nào: phát `audioUrl` cho gọn.
4. Một đoạn trả `404/8108`: bỏ qua đoạn đó và chờ `audio` để phát cả câu.

## 4. Thứ tự phát hành

| Bước | Ai | Nội dung |
|---|---|---|
| 1 | BE | ✅ Đã deploy (07/11), cờ ở mặc định. App hiện tại chạy bình thường, chỉ cần thêm xử lý 2.1 và 2.3 càng sớm càng tốt |
| 2 | Mobile | Phát hành bản hỗ trợ 2.1, 2.3, 3.1 (phát cả hai dạng URL), 3.2 |
| 3 | BE | Khi phần lớn người dùng đã lên bản mới: đặt `SPEAKING_AI_AUDIO_UPLOAD=false`, rồi `SPEAKING_SEGMENTED_AUDIO=true` trên App Service. Không cần deploy lại |

## 5. Kiểm thử phía app

- **Không có tiếng nói:** ghi âm im lặng 2 s → nhận `error` `SPEAKING_AUDIO_NO_SPEECH` trong vài giây, nói lại được ngay, không bị kẹt ở trạng thái "đang xử lý".
- **Sau khi bấm kết thúc:** stream báo `COMPLETED` → hiện điểm. Báo `EVALUATION_FAILED` → nút Chấm lại hoạt động.
- **Lượt AI `SKIPPED`** trong báo cáo được ẩn, không hiện lỗi.
- **Phát audio:** URL Cloudinary và URL BE (có Bearer) đều phát được. Token hết hạn → làm mới token rồi phát lại.
- **Đọc từng câu:**
  - đoạn phát đúng thứ tự, không phát trùng khi kết nối lại;
  - không phát lại cả câu sau khi đã phát hết các đoạn;
  - câu AI chỉ có một câu ngắn vẫn chạy (`segmentCount = 1`).
