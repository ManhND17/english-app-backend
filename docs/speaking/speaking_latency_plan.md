# Kế hoạch tối ưu tốc độ phản hồi luyện nói AI

> **Cập nhật 2026-12-02:** bước 3.2 (đọc từng câu, SSE `audio-segment`) đã bị gỡ ở V156 vì chưa app nào phát các đoạn này; câu trả lời của AI được đọc một lần như trước.

| | |
|---|---|
| Ngày lập | 06/11/2026 |
| Phạm vi | Luồng luyện nói hiện tại (`/api/v1/speaking-session/*`): người học nói xong → AI trả lời bằng chữ và giọng; bấm Kết thúc → báo cáo |
| Mục tiêu | Giọng AI phát ra **2–3 s** (P50, P95 < 4,5 s) sau khi người học ngừng nói; báo cáo có sau **4–8 s** kể từ lúc bấm Kết thúc |
| Ràng buộc | Giữ luồng hiện tại (gửi file → ra chữ → AI trả lời → đọc thành giọng → SSE). Không làm WebSocket/Voice Live. Azure dùng credit 100 $ |
| Liên quan | [custom_scenario_plan.md](custom_scenario_plan.md), [speaking_mobile_guide.md](speaking_mobile_guide.md), tài liệu đề xuất `NexLingo_Azure_Voice_Live_Backend_Architecture.md` (hướng realtime, ngoài phạm vi kế hoạch này) |

> Mọi con số thời gian dưới đây là **ước lượng** từ việc đọc code. Giai đoạn 0 đo số thật; các mốc sau được chốt lại theo số đo đó.

> **Cập nhật 29/11/2026:** hệ thống đã bỏ ElevenLabs. Giọng AI trong luyện nói và audio phát âm khi sinh từ vựng đều dùng Azure TTS. Các số đo ElevenLabs bên dưới giữ nguyên làm tư liệu.

---

## 1. Hiện trạng

### 1.1 Một lượt nói đi qua những bước nào

| # | Bước | Code | Cách đang chạy | Ước lượng |
|---|---|---|---|---|
| 1 | Gửi audio | `POST /{id}/audio-input` | App gửi cả file sau khi người học nói xong | 0,3–1 s |
| 2 | Giọng nói → chữ | Job `INPUT`, `SpeakingTranscriber` | Azure Speech REST đọc cả file. Định dạng Azure không đọc được (m4a, mp3…) thì chuyển sang Gemini | 0,7–1,5 s (Gemini: 2–4 s) |
| 3 | Chuyển job | `SpeakingStore.inputDone` → job `RESPONSE` | Tạo job mới, worker nhận lại. Nhận job theo `available_at, id` (`SpeakingJobRepository`), **không ưu tiên**, dùng chung 4 luồng (`speaking.worker.pool-size`) với job chấm điểm | ≈ 0,1 s; chờ thêm vài giây khi các luồng bận chấm |
| 4 | AI soạn câu trả lời | `SpeakingAiClient.reply` (Gemini Flash, thinking `minimal`) | Stream, mỗi đoạn chữ ghi vào DB qua `store.progress` | Chữ đầu 0,5–1 s; cả câu 1–2 s |
| 5 | Đọc thành giọng | `TtsGenerationService` (ElevenLabs `eleven_multilingual_v2`, `mp3_44100_128`) | Gọi khi **đã có đủ cả câu**, chờ nhận **toàn bộ file** | 1,5–3 s |
| 6 | Tải audio lên Cloudinary | `SpeakingWorker` case `RESPONSE` | Phải tải xong mới gọi `responseDone` | 0,5–2 s |
| 7 | Báo cho app | `AiStreamingService` (SSE) | Cứ 300 ms đọc lại toàn bộ lịch sử phiên | trung bình ≈ 0,15 s |
| 8 | App phát giọng | — | Tải file từ Cloudinary | 0,2–0,5 s |

**Tổng (ước lượng):** chữ AI hiện sau ~2,5–4 s; giọng AI phát sau **~5–10 s**.

### 1.2 Bấm Kết thúc → báo cáo

`POST /{id}/end` chuyển phiên sang `EVALUATING` và tạo job `SESSION_EVALUATION`. Job này (`SpeakingWorker`):

| Đang chờ | Ghi chú | Ước lượng |
|---|---|---|
| Câu trả lời cuối của AI xong hẳn, kể cả đọc giọng và tải Cloudinary | Job yêu cầu **mọi lượt** `COMPLETED`, trong khi người học đã rời hội thoại và không nghe câu đó | 2–6 s (không cần thiết) |
| Lượt nói cuối được chấm (`TURN_EVALUATION`) | | 2–4 s |
| Hoãn khi chưa đủ điều kiện | `defer` đặt `available_at` sau **2 s**; worker chỉ nhận lại khi có job mới hoặc tới lượt quét định kỳ **5 s** (`speaking.worker.poll-ms`). Chấm xong một lượt **không đánh thức** job này | 2–7 s mỗi vòng |
| Tổng hợp mục tiêu, điểm cả phiên | `SpeakingAiClient.evaluateGoals` (Gemini JSON) | 2–4 s |
| App biết đã xong | App tự gọi lại `/report` | tuỳ app |

**Tổng (ước lượng): 8–20 s.**

### 1.3 Nguyên nhân chính

Thời gian chờ đến chủ yếu từ **cách sắp xếp các bước**, không phải từ model:

1. Đọc giọng phải đợi đủ cả câu, và ElevenLabs `multilingual_v2` là model chậm nhất của hãng.
2. Tải lên Cloudinary nằm trên đường chờ của người học.
3. Hàng đợi không ưu tiên: job chấm điểm có thể chen trước câu trả lời.
4. File ghi âm định dạng Azure không đọc được phải chuyển sang Gemini.
5. Báo cáo chờ cả câu AI không ai nghe, và chờ hoãn/quét định kỳ.

---

## 2. Giải pháp

### 2.1 Nguyên tắc

- **Giữ chạy nền bằng job.** Không tạo báo cáo đồng bộ trong `/end`: vẫn phải gọi AI 4–8 s, request treo dễ hết thời gian chờ, lỗi giữa chừng dễ cộng XP hai lần, và mất cơ chế thử lại / `EVALUATION_FAILED` sẵn có.
- **Bỏ chờ những gì người học không cần**, chạy song song những gì làm song song được.
- **Tương thích ngược:** sự kiện SSE và API cũ giữ nguyên; chỉ thêm sự kiện/trường mới.
- **Luôn có dự phòng:** Azure lỗi hoặc vượt giới hạn thì tự chuyển nhà cung cấp cũ, lượt nói không bị hỏng.

### 2.2 Giai đoạn 0 — Đo thời gian (BE)

**Không tạo bảng mới.** Phần lớn mốc đã có trong DB; phần chi tiết bên trong một job chỉ cần log.

**a. Lấy từ bảng có sẵn (V33, V35):**

> Từ V157 bảng `speaking_job_attempts` và các cột `speaking_jobs.started_at`, `finished_at`, `error_code`, `error_message` đã bị bỏ; các mốc dưới đây lấy từ log của worker (`Speaking job started` / `Speaking job handled`, kèm `jobId`, `kind`, `attempt`) thay cho truy vấn DB.

| Mốc | Nguồn |
|---|---|
| Thời gian chờ hàng đợi theo loại job | `speaking_jobs.started_at − created_at`, nhóm theo `kind` |
| Thời gian chạy theo loại job (`INPUT`, `RESPONSE`, `TURN_EVALUATION`, `SESSION_EVALUATION`) | `speaking_jobs.finished_at − started_at` |
| Số lần / thời gian báo cáo bị hoãn | `speaking_job_attempts` với `status = 'DEFERRED'` |
| Từ Kết thúc đến báo cáo | `finished_at` của job `SESSION_EVALUATION` − `speaking_sessions.ended_at` |

Ví dụ P50/P95 theo loại job (7 ngày gần nhất):

```sql
SELECT kind,
       percentile_cont(0.5)  WITHIN GROUP (ORDER BY extract(epoch FROM started_at - created_at)) AS wait_p50_s,
       percentile_cont(0.95) WITHIN GROUP (ORDER BY extract(epoch FROM started_at - created_at)) AS wait_p95_s,
       percentile_cont(0.5)  WITHIN GROUP (ORDER BY extract(epoch FROM finished_at - started_at)) AS run_p50_s,
       percentile_cont(0.95) WITHIN GROUP (ORDER BY extract(epoch FROM finished_at - started_at)) AS run_p95_s
FROM speaking_jobs
WHERE status = 'COMPLETED' AND finished_at > now() - interval '7 days'
GROUP BY kind;
```

**Kết quả 07/11/2026:** DB (Neon, cùng `DB_URL` trong `.env.azure.json`) chỉ có 4 phiên / 13 job từ 13–21/09/2026 — không đủ để thống kê.

**b. Đo trực tiếp từng bước (không sửa code):** script tạm gọi đúng các dịch vụ và cấu hình BE đang dùng, 8 lượt; câu nói "người học" tạo sẵn bằng Azure TTS (WAV 16 kHz); tệp thử trên Cloudinary xoá ngay sau khi đo.

| Bước | P50 | P95 (≈ chậm nhất) |
|---|---:|---:|
| Azure STT `japaneast`, đọc cả file | 1.390 ms | 1.521 ms |
| Gemini (thinking `minimal`): chữ đầu tiên | 1.453 ms | 5.155 ms |
| Gemini: xong cả câu (56–155 ký tự) | 1.676 ms | 5.296 ms |
| ElevenLabs `eleven_multilingual_v2` (đang dùng) | 640 ms | 1.192 ms |
| ElevenLabs `eleven_flash_v2_5` (so sánh) | 465 ms | 710 ms |
| Azure TTS, cả file (so sánh) | 1.069 ms | 3.077 ms |
| **Tải lên Cloudinary** | **1.955 ms** | **4.048 ms** |

Tổng các bước (P50) ≈ **5,7 s**, chưa tính gửi file từ app, chuyển job, SSE và tải audio về.

Giới hạn: chạy từ máy ở Việt Nam (server ở Japan East gần Azure Speech hơn); 8 lượt là ít, cột P95 chỉ để tham khảo.

**Kết luận đo:** điểm nghẽn là **tải Cloudinary** (~2 s, nằm trên đường chờ), rồi Gemini và Azure STT (~1,4–1,7 s mỗi bước). **Đọc giọng không phải điểm nghẽn**: ElevenLabs đang dùng còn nhanh hơn Azure TTS — bỏ việc chuyển sang Azure TTS khỏi giai đoạn 1.

### 2.3 Giai đoạn 1 — Tối ưu nhanh, chỉ BE

Không đổi API. Mobile cần phát audio được qua đường dẫn BE (đã có trong hướng dẫn, xem mục 3).

| # | Việc | Trạng thái (07/11/2026) | Lợi ích |
|---|---|---|---|
| 1.1 | **Không tải Cloudinary trên đường chờ.** Job `RESPONSE` gọi `responseDone` ngay khi TTS xong; audio đã lưu trong DB, phát qua `/speaking-session/{id}/turns/{turnId}/audio` (endpoint có sẵn, `turnResponse` tự trả đường dẫn này khi `audioUrl` trống). Bỏ hẳn bản sao Cloudinary (vốn trùng với bản trong DB) thay vì job nền | **Đã làm** — `SpeakingWorker` (bỏ `CloudinaryService`) | ≈ −2 s (đo) |
| 1.2 | ~~Đọc giọng bằng Azure TTS~~ | **Bỏ** — đo cho thấy ElevenLabs nhanh hơn. Nếu cần thêm ~0,2 s: đặt `ELEVENLABS_SPEAKING_MODEL_ID=eleven_flash_v2_5` (cấu hình có sẵn, không sửa code) | — |
| 1.3 | **Ưu tiên job:** `RESPONSE` > `INPUT` > `TURN_EVALUATION` > `SESSION_EVALUATION` | **Đã làm** — `SpeakingJobRepository.findEligibleForUpdate` | Hết chờ khi đông người |
| 1.4 | **Kết thúc thì bỏ câu AI chưa bắt đầu:** job `RESPONSE` còn `PENDING`, chưa thử lần nào → `CANCELLED`, lượt AI → `SKIPPED`. Câu đang chạy thì để chạy xong. Lượt nói được nhận xong sau khi kết thúc vẫn được chấm nhưng không tạo câu AI mới | **Đã làm** — `SpeakingStore.end`, `skipUnstartedReplies`, `inputDone`, `SpeakingJobRepository.cancelPending` | Báo cáo không chờ câu không ai nghe; bớt chi phí AI/TTS |
| 1.5 | **Báo cáo chỉ cần chữ của AI:** lượt AI đã có chữ cuối (`response_text_ready`) coi như xong, kể cả khi đang đọc giọng hoặc đọc giọng lỗi | **Đã làm** — `SpeakingWorker` case `SESSION_EVALUATION` và điều kiện trong `findEligibleForUpdate` (giữ khớp nhau) | Không chờ TTS (~0,6–1,2 s) |
| 1.6 | Đánh thức báo cáo ngay khi lượt cuối chấm xong | **Không cần** — `findEligibleForUpdate` chỉ cho nhận `SESSION_EVALUATION` khi đủ điều kiện, và worker tự `pollNext()` ngay sau mỗi job xong | — |
| 1.7 | `/end` chờ ngắn có giới hạn | **Hoãn** — lượt cuối thường cần chấm + tổng hợp ~3–5 s, hiếm khi kịp trong 2,5 s; lợi ích thấp | — |

**Kỳ vọng sau giai đoạn 1 (ước lượng từ số đo):** giọng AI ≈ 5,7 − 2 ≈ **3,7 s** cộng phần mạng/SSE; báo cáo ≈ chấm lượt cuối + tổng hợp ≈ **4–6 s**.

### 2.4 Giai đoạn 2 — Định dạng ghi âm (mobile, BE)

| # | Việc | Ai | Lợi ích |
|---|---|---|---|
| 2.1 | App ghi âm **OGG/Opus mono 16 kHz** (hoặc WAV PCM 16 kHz nếu thư viện không hỗ trợ). `SpeakingTranscriber` đã đọc trực tiếp WebM/OGG Opus và WAV 16 kHz bằng Azure | Mobile | −1 đến −2,5 s ở lượt đang chuyển sang Gemini; file nhỏ, gửi nhanh |
| 2.2 | Log cảnh báo mỗi khi phải chuyển sang Gemini (kèm định dạng, phiên bản app) để theo dõi thiết bị còn gửi định dạng cũ | BE | Theo dõi |

**Kỳ vọng:** giọng AI ~2,5–4 s.

### 2.5 Giai đoạn 3 — Đọc giọng theo câu, SSE theo sự kiện (BE, mobile)

| # | Việc | Ai | Lợi ích |
|---|---|---|---|
| 3.1 | **Đọc giọng từng câu:** trong lúc `reply` stream, gặp câu hoàn chỉnh (`.?!`) thì đọc câu đó ngay, song song với lúc AI viết tiếp. Lưu từng đoạn audio theo `segmentIndex` | BE | Giọng bắt đầu sớm hơn ~1 s |
| 3.2 | SSE thêm sự kiện **`audio-segment`** `{turnId, segmentIndex, audioUrl, final}`; giữ sự kiện `audio` (cả câu) cho app cũ. Cập nhật `mobile_changes_*.md` | BE | — |
| 3.3 | App phát lần lượt các đoạn, nối liền không ngắt quãng | Mobile | — |
| 3.4 | **SSE báo theo sự kiện:** worker phát sự kiện trong bộ nhớ sau commit, `AiStreamingService` đẩy ngay; giữ vòng đọc DB thưa (2 s) làm dự phòng | BE | −0,15 s mỗi sự kiện; DB nhẹ hơn |
| 3.5 | Giữ luồng SSE mở sau khi bấm Kết thúc để nhận `session` = `COMPLETED` (đã có sự kiện `session`); app không phải tự hỏi `/report` | BE, mobile | Báo cáo hiện ngay khi xong |

**Kỳ vọng:** giọng AI **~2–3 s**.

---

## 3. Thay đổi hợp đồng API

| Giai đoạn | Thay đổi | Tương thích |
|---|---|---|
| 1 | Lượt AI mới **luôn** có `audioUrl` là đường dẫn BE (`/api/v1/speaking-session/{id}/turns/{turnId}/audio`, cần token), không còn link Cloudinary. Lượt cũ giữ link Cloudinary đã lưu | Đã có trong hợp đồng: BE vốn trả đường dẫn tương đối này khi tải Cloudinary lỗi, và [speaking_mobile_guide.md](speaking_mobile_guide.md) (mục phát audio, "Ưu tiên 2") đã hướng dẫn app phát qua API nhị phân. **Kiểm tra app thật đã làm phần dự phòng này** trước khi deploy |
| 1 | Lượt AI có thể ở trạng thái `SKIPPED` khi phiên kết thúc sớm | App bỏ qua lượt `SKIPPED` khi hiển thị |
| 3 | Thêm sự kiện SSE `audio-segment` | App cũ bỏ qua sự kiện lạ; vẫn nhận `audio` |

---

## 4. Cấu hình mới

Giai đoạn 1 **không thêm cấu hình**. Giai đoạn 3 (dự kiến):

```yaml
speaking:
  segmented-audio: ${SPEAKING_SEGMENTED_AUDIO:false} # bật theo cờ
```

**Azure Speech:** gói F0 chỉ cho giọng nói → chữ 1 request đồng thời (không nâng được); khi nhiều người nói cùng lúc, lượt thứ hai tự chuyển sang Gemini. Muốn ổn định thì chuyển resource sang S0 (trừ vào credit).

---

## 5. Kiểm thử

| Nhóm | Trường hợp |
|---|---|
| Tốc độ | Đo lại bảng giai đoạn 0 sau mỗi giai đoạn; so P50/P95 |
| Dự phòng | Azure STT không đọc được / 429 → Gemini; đọc giọng lỗi sau khi đã có chữ → báo cáo vẫn chạy |
| Hàng đợi | Nhiều phiên cùng lúc, nhiều job chấm điểm tồn đọng → câu trả lời vẫn được xử lý trước |
| Kết thúc | Bấm Kết thúc khi AI đang soạn / đang đọc giọng / chưa bắt đầu; gọi `end` hai lần; XP chỉ cộng một lần |
| Báo cáo | Lượt cuối chấm lỗi → `EVALUATION_FAILED` → `retry`; báo cáo không chờ audio của AI; câu AI chưa bắt đầu bị bỏ (`SKIPPED`) khi kết thúc |
| Âm thanh | Các đoạn `audio-segment` phát nối liền, đúng thứ tự, không lặp khi kết nối lại |
| Tương thích | App cũ (không biết `audio-segment`, `SKIPPED`) vẫn chạy đúng |

---

## 6. Thứ tự và ước lượng công sức

| Giai đoạn | Việc | Ai | Công sức | Phụ thuộc |
|---|---|---|---|---|
| 0 | Đo thời gian (truy vấn bảng có sẵn + 2 dòng log) | BE | 0,5 ngày | — |
| 1 | 1.1–1.7 | BE | 2–3 ngày | 0 |
| 2 | Định dạng ghi âm | Mobile 0,5 ngày, BE 0,5 ngày | 1 ngày | — (làm song song với 1) |
| 3 | Đọc theo câu, SSE theo sự kiện | BE 2–3 ngày, mobile 1–2 ngày | 4–5 ngày | 1; resource Azure S0 |

---

## 7. Rủi ro

| Rủi ro | Cách xử lý |
|---|---|
| Số đo thật khác ước lượng | Giai đoạn 0 trước; chỉnh thứ tự ưu tiên theo số đo |
| Gói Azure Speech F0 chạm giới hạn | Tự chuyển sang Gemini (đã có); chuyển S0 nếu đông người dùng |
| App chưa làm phần phát audio qua đường dẫn BE | Kiểm tra trước khi deploy 1.1; nếu chưa có thì app phải bổ sung (tải `audioUrl` tương đối kèm `Authorization`) |
| Phát nhiều đoạn audio bị ngắt quãng | Mobile đệm trước đoạn kế tiếp; giữ cờ `segmented-audio` để tắt nhanh |

---

## 8. Ngoài phạm vi

- **Azure Voice Live / hội thoại realtime qua WebSocket** (~1–1,5 s): cần Gateway, API v2, viết lại phần nói ở mobile, không có gói miễn phí. Xem tài liệu đề xuất riêng.
- **Thay Gemini bằng Azure OpenAI** cho phần soạn câu trả lời và chấm điểm: tốc độ tương đương, không giúp đạt mục tiêu 2–3 s; cân nhắc riêng theo chi phí và hạn mức tài khoản.
