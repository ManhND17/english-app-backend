# Thay đổi API cho Mobile · Sửa chấm điểm chi tiết IPA & Bổ sung Lịch sử chấm chi tiết (07/11/2026)

> Quy ước chung (base path `/api/v1`, format response `ApiResponse<T>`, format lỗi `ErrorResponse`) như [mobile_api.md](../mobile_api.md). Tài liệu này nối tiếp bản nâng cấp [mobile_changes_2026-11-03.md](mobile_changes_2026-11-03.md).

Tài liệu này mô tả các chỉnh sửa ở Backend cho chức năng **Chấm phát âm IPA** và **Lịch sử luyện tập của 1 âm IPA**, giúp thành viên Flutter cập nhật Model, màn hình Kết quả chấm và xây dựng mới luồng **Danh sách lịch sử → Xem chi tiết lần chấm**.

---

## 1. Tóm tắt các thay đổi

| Mức độ | API / Khu vực | Thay đổi ở Backend | Việc Flutter cần làm |
|---|---|---|---|
| **FIX LỖI** | `POST /api/v1/ipa/phonemes/practice` | Sửa lỗi `phonemes` và `syllables` bị `accuracyScore = null`, `color = GRAY/NONE`; trả đúng `recognizedPhoneme` thực tế người dùng đọc và `correctionHint` tiếng Việt theo từng âm; chuẩn hóa lại `overallScore` theo âm mục tiêu | Không đổi cấu trúc JSON trả về; kiểm tra lại UI hiển thị `recognizedPhoneme` (khi khác `expectedPhoneme`) và `correctionHint` |
| **CẢI THIỆN LỖI** | `POST /api/v1/ipa/phonemes/practice` | Khi ghi âm im lặng / không bắt được tiếng nói, trả lỗi `8112` (HTTP 400) thay vì `5013` (HTTP 503) | Bắt mã lỗi `8112` để nhắc *"Không phát hiện tiếng nói, vui lòng thu âm rõ hơn"* |
| **BREAKING (Cập nhật)** | `GET /api/v1/ipa/phonemes/{id}/history` | Chuyển từ `List` cố định 10 phần tử sang **`PageResponse<IpaPracticeHistoryResponse>`** (`page`, `size`, `exampleWordId`); bổ sung `exampleWordId`, `phonemeId`, `meaningVi`, `scoreLevel` | Đổi parser sang `PageResponse`; hỗ trợ cuộn tải thêm (Infinite Scroll) và lọc theo từ nếu cần |
| **MỚI** | `GET /api/v1/ipa/phonemes/history/{practiceId}` | API lấy **chi tiết kết quả chấm của 1 lần luyện tập** (gồm đầy đủ `phonemes`, `syllables`, điểm thành phần, thông tin từ và audio mẫu chuẩn) | Gọi khi người dùng bấm vào 1 dòng trong danh sách lịch sử; tái sử dụng chung Widget hiển thị kết quả chấm |

---

## 2. Chi tiết Hợp đồng API (API Contract)

### 2.1. Chấm phát âm từ ví dụ IPA (`POST /api/v1/ipa/phonemes/practice`)

- **Endpoint:** `POST /api/v1/ipa/phonemes/practice`
- **Content-Type:** `multipart/form-data`
- **Headers:** `Authorization: Bearer <accessToken>`
- **Form fields:**
  - `exampleWordId` (`int`, bắt buộc): ID từ ví dụ đang luyện.
  - `audio` (`File`, bắt buộc): File ghi âm `WAV`, `WEBM` hoặc `OGG` ($\le$ 5MB).
    - *Ghi chú cấu hình Recorder trên Flutter:* Khuyến nghị cấu hình `RecordConfig(encoder: AudioEncoder.wav, sampleRate: 16000, numChannels: 1)` để dung lượng upload nhẹ nhất (~32KB/giây). Trường hợp thiết bị xuất WAV ở `44100 Hz` / `48000 Hz`, stereo hoặc có `JUNK` chunk của Android/iOS, Backend đã tự động chuẩn hóa về PCM `16 kHz, 16-bit, mono` trước khi gửi sang Azure.

#### Những điểm đã thay đổi trong dữ liệu trả về:
1. **Mảng `phonemes` và `syllables` luôn có điểm thực tế (`0 - 100`)**, màu `GREEN` ($\ge 80$), `YELLOW` ($60 - 79$), `RED` ($< 60$); chỉ trả `GRAY` nếu trường hợp đặc biệt không tách được âm. (Ở `syllables`, mã màu khi `accuracyScore == null` cũng được đồng bộ thành `"GRAY"` thay vì `"NONE"`).
2. **`recognizedPhoneme` phản ánh âm thực tế người học phát ra**:
   - Ví dụ từ `"ball"` có âm chuẩn `expectedPhoneme = "ɔ"`, nếu học viên mở miệng thành âm `"ɑ"` thì `recognizedPhoneme = "ɑ"`, `errorType = "SUBSTITUTION"`.
3. **`correctionHint` tiếng Việt cụ thể theo từng âm**:
   - Sinh hướng dẫn khẩu hình cho các âm $< 75$ điểm (ví dụ: *"Nghe giống âm /ɑ/ — Hàm hạ thấp, môi tròn và nhô ra phía trước, phát âm o sâu trong cổ họng."*).
4. **Điểm tổng `overallScore` bám sát âm IPA mục tiêu**:
   - Kết hợp điểm toàn từ và điểm của riêng âm IPA đang học. Nếu đọc đúng các âm phụ nhưng đọc sai chính âm IPA đang luyện ($< 60$ điểm), `overallScore` sẽ bị giới hạn $\le 65$ (`GOOD` / `NEEDS_PRACTICE`) chứ không báo ảo `EXCELLENT`.

#### Response mẫu (`200 OK`):
```json
{
  "success": true,
  "message": "Thành công",
  "data": {
    "practiceId": 52,
    "exampleWordId": 20,
    "phonemeId": 10,
    "overallScore": 64,
    "scoreLevel": "GOOD",
    "fluencyScore": 75,
    "completenessScore": 100,
    "stressCorrect": null,
    "phonemes": [
      {
        "phoneme": "b",
        "expectedPhoneme": "b",
        "recognizedPhoneme": "b",
        "accuracyScore": 90,
        "errorType": "NONE",
        "correctionHint": null,
        "scoreLevel": "EXCELLENT",
        "color": "GREEN"
      },
      {
        "phoneme": "ɔ",
        "expectedPhoneme": "ɔ",
        "recognizedPhoneme": "ɑ",
        "accuracyScore": 55,
        "errorType": "SUBSTITUTION",
        "correctionHint": "Nghe giống âm /ɑ/ — Hàm hạ thấp, môi tròn và nhô ra phía trước, phát âm o sâu trong cổ họng.",
        "scoreLevel": "NEEDS_PRACTICE",
        "color": "RED"
      },
      {
        "phoneme": "l",
        "expectedPhoneme": "l",
        "recognizedPhoneme": "l",
        "accuracyScore": 80,
        "errorType": "NONE",
        "correctionHint": null,
        "scoreLevel": "EXCELLENT",
        "color": "GREEN"
      }
    ],
    "syllables": [
      {
        "syllable": "bɔl",
        "accuracyScore": 75,
        "scoreLevel": "GOOD",
        "color": "YELLOW"
      }
    ]
  },
  "timestamp": "2026-11-07T11:45:00"
}
```

---

### 2.2. Danh sách lịch sử luyện tập của 1 âm IPA (`GET /api/v1/ipa/phonemes/{id}/history`)

- **Endpoint:** `GET /api/v1/ipa/phonemes/{id}/history`
- **Headers:** `Authorization: Bearer <accessToken>`
- **Path params:**
  - `id` (`int`, bắt buộc): ID của âm IPA (`phonemeId`).
- **Query params:**
  - `page` (`int`, mặc định `0`): Trang hiện tại (đếm từ `0`).
  - `size` (`int`, mặc định `20`, tối đa `50`): Số bản ghi mỗi trang.
  - `exampleWordId` (`int`, tùy chọn): Truyền vào nếu muốn lọc lịch sử của riêng 1 từ ví dụ trong âm đó; bỏ trống để lấy tất cả các từ thuộc âm `id`.
- **Sắp xếp:** Mới nhất lên đầu (`practicedAt DESC, id DESC`).

#### Response mẫu (`200 OK`):
```json
{
  "success": true,
  "message": "Thành công",
  "data": {
    "currentPage": 0,
    "pageSize": 20,
    "totalPages": 3,
    "totalElements": 42,
    "content": [
      {
        "id": 52,
        "exampleWordId": 20,
        "phonemeId": 10,
        "word": "ball",
        "ipaTranscription": "/bɔːl/",
        "meaningVi": "quả bóng",
        "overallScore": 64,
        "scoreLevel": "GOOD",
        "scoreColor": "YELLOW",
        "fluencyScore": 75,
        "completenessScore": 100,
        "stressCorrect": null,
        "practicedAt": "2026-11-07T11:45:00"
      }
    ]
  },
  "timestamp": "2026-11-07T11:46:00"
}
```

#### Ý nghĩa các trường trong mỗi phần tử lịch sử (`IpaPracticeHistoryResponse`):

| Trường | Kiểu | Ý nghĩa |
|---|---|---|
| `id` | `int` | ID của lượt chấm (`practiceId`) — dùng để gọi API lấy chi tiết `GET /api/v1/ipa/phonemes/history/{id}` |
| `exampleWordId` | `int` | ID từ ví dụ — dùng nếu muốn gắn nút **"Luyện lại từ này"** |
| `phonemeId` | `int` | ID âm IPA |
| `word` | `String` | Từ tiếng Anh đã luyện |
| `ipaTranscription` | `String` | Phiên âm IPA chuẩn của từ |
| `meaningVi` | `String?` | Nghĩa tiếng Việt của từ |
| `overallScore` | `int` | Điểm tổng kết của lượt luyện (`0 - 100`) |
| `scoreLevel` | `String` | `"EXCELLENT"` ($\ge 80$), `"GOOD"` ($60 - 79$), `"NEEDS_PRACTICE"` ($< 60$) |
| `scoreColor` | `String` | `"GREEN"`, `"YELLOW"`, `"RED"` |
| `fluencyScore` | `int?` | Điểm trôi chảy (`0 - 100`) |
| `completenessScore` | `int?` | Điểm đầy đủ (`0 - 100`) |
| `stressCorrect` | `bool?` | `true`/`false` với từ $\ge 2$ âm tiết; `null` với từ đơn âm tiết |
| `practicedAt` | `String` | Thời điểm luyện tập (ISO-8601 `LocalDateTime`) |

---

### 2.3. Chi tiết kết quả chấm của 1 lần luyện tập (`GET /api/v1/ipa/phonemes/history/{practiceId}`)

- **Endpoint:** `GET /api/v1/ipa/phonemes/history/{practiceId}`
- **Headers:** `Authorization: Bearer <accessToken>`
- **Path params:**
  - `practiceId` (`int`, bắt buộc): Lấy từ `id` của phần tử danh sách lịch sử (hoặc `practiceId` vừa nhận từ `POST /practice`).
- **Bảo mật:** Chỉ trả dữ liệu thuộc chính học viên đang đăng nhập; nếu truyền `practiceId` không tồn tại hoặc của người dùng khác sẽ trả lỗi `404` (`9105 PRACTICE_LOG_NOT_FOUND`).

#### Response mẫu (`200 OK`):
```json
{
  "success": true,
  "message": "Thành công",
  "data": {
    "practiceId": 52,
    "exampleWordId": 20,
    "phonemeId": 10,
    "phonemeSymbol": "ɔː",
    "word": "ball",
    "ipaTranscription": "/bɔːl/",
    "meaningVi": "quả bóng",
    "wordAudioUrl": null,
    "ttsUrl": "/api/v1/ipa/phonemes/tts/stream?text=ball&type=WORD&voice=MALE",
    "overallScore": 64,
    "scoreLevel": "GOOD",
    "scoreColor": "YELLOW",
    "fluencyScore": 75,
    "completenessScore": 100,
    "stressCorrect": null,
    "practicedAt": "2026-11-07T11:45:00",
    "phonemes": [
      {
        "phoneme": "b",
        "expectedPhoneme": "b",
        "recognizedPhoneme": "b",
        "accuracyScore": 90,
        "errorType": "NONE",
        "correctionHint": null,
        "scoreLevel": "EXCELLENT",
        "color": "GREEN"
      },
      {
        "phoneme": "ɔ",
        "expectedPhoneme": "ɔ",
        "recognizedPhoneme": "ɑ",
        "accuracyScore": 55,
        "errorType": "SUBSTITUTION",
        "correctionHint": "Nghe giống âm /ɑ/ — Hàm hạ thấp, môi tròn và nhô ra phía trước, phát âm o sâu trong cổ họng.",
        "scoreLevel": "NEEDS_PRACTICE",
        "color": "RED"
      },
      {
        "phoneme": "l",
        "expectedPhoneme": "l",
        "recognizedPhoneme": "l",
        "accuracyScore": 80,
        "errorType": "NONE",
        "correctionHint": null,
        "scoreLevel": "EXCELLENT",
        "color": "GREEN"
      }
    ],
    "syllables": [
      {
        "syllable": "bɔl",
        "accuracyScore": 75,
        "scoreLevel": "GOOD",
        "color": "YELLOW"
      }
    ]
  },
  "timestamp": "2026-11-07T11:47:00"
}
```

> **Lưu ý tương thích dữ liệu lịch sử cũ:** Với các lượt chấm được lưu từ trước bản cập nhật này, `phonemes` vẫn có dữ liệu bình thường nhưng mảng `syllables` có thể rỗng `[]`. Bên Flutter chỉ cần ẩn khối "Âm tiết" nếu `syllables.isEmpty`.

---

## 3. Code mẫu Model Dart cho Flutter

### 3.1. Model phân trang dùng chung (`PagedData<T>`)

*(Nếu project Flutter đã có sẵn class `PageResponse<T>` từ module Classroom/Speaking thì dùng lại luôn class đó).*

```dart
class PagedData<T> {
  final int currentPage;
  final int pageSize;
  final int totalPages;
  final int totalElements;
  final List<T> content;

  const PagedData({
    required this.currentPage,
    required this.pageSize,
    required this.totalPages,
    required this.totalElements,
    required this.content,
  });

  bool get hasMore => currentPage + 1 < totalPages;

  factory PagedData.fromJson(
    Map<String, dynamic> json,
    T Function(Map<String, dynamic>) fromJsonT,
  ) {
    return PagedData<T>(
      currentPage: (json['currentPage'] as num?)?.toInt() ?? 0,
      pageSize: (json['pageSize'] as num?)?.toInt() ?? 20,
      totalPages: (json['totalPages'] as num?)?.toInt() ?? 0,
      totalElements: (json['totalElements'] as num?)?.toInt() ?? 0,
      content: (json['content'] as List<dynamic>?)
              ?.map((e) => fromJsonT(e as Map<String, dynamic>))
              .toList() ??
          const [],
    );
  }
}
```

### 3.2. Model phần tử Danh sách lịch sử (`IpaPracticeHistoryItem`)

```dart
class IpaPracticeHistoryItem {
  final int id;
  final int exampleWordId;
  final int phonemeId;
  final String word;
  final String ipaTranscription;
  final String? meaningVi;
  final int overallScore;
  final String scoreLevel;
  final String scoreColor;
  final int? fluencyScore;
  final int? completenessScore;
  final bool? stressCorrect;
  final DateTime? practicedAt;

  const IpaPracticeHistoryItem({
    required this.id,
    required this.exampleWordId,
    required this.phonemeId,
    required this.word,
    required this.ipaTranscription,
    this.meaningVi,
    required this.overallScore,
    required this.scoreLevel,
    required this.scoreColor,
    this.fluencyScore,
    this.completenessScore,
    this.stressCorrect,
    this.practicedAt,
  });

  factory IpaPracticeHistoryItem.fromJson(Map<String, dynamic> json) {
    return IpaPracticeHistoryItem(
      id: (json['id'] as num).toInt(),
      exampleWordId: (json['exampleWordId'] as num?)?.toInt() ?? 0,
      phonemeId: (json['phonemeId'] as num?)?.toInt() ?? 0,
      word: json['word'] as String? ?? '',
      ipaTranscription: json['ipaTranscription'] as String? ?? '',
      meaningVi: json['meaningVi'] as String?,
      overallScore: (json['overallScore'] as num?)?.toInt() ?? 0,
      scoreLevel: json['scoreLevel'] as String? ?? 'NONE',
      scoreColor: json['scoreColor'] as String? ?? 'GRAY',
      fluencyScore: (json['fluencyScore'] as num?)?.toInt(),
      completenessScore: (json['completenessScore'] as num?)?.toInt(),
      stressCorrect: json['stressCorrect'] as bool?,
      practicedAt: json['practicedAt'] != null
          ? DateTime.tryParse(json['practicedAt'] as String)
          : null,
    );
  }
}
```

### 3.3. Model Chi tiết lịch sử chấm (`IpaPracticeHistoryDetail`)

```dart
class IpaPracticeHistoryDetail {
  final int practiceId;
  final int exampleWordId;
  final int phonemeId;
  final String phonemeSymbol;
  final String word;
  final String ipaTranscription;
  final String? meaningVi;
  final String? wordAudioUrl;
  final String ttsUrl;
  final int overallScore;
  final String scoreLevel;
  final String scoreColor;
  final int? fluencyScore;
  final int? completenessScore;
  final bool? stressCorrect;
  final DateTime? practicedAt;
  final List<PhonemeScore> phonemes;
  final List<SyllableScore> syllables;

  const IpaPracticeHistoryDetail({
    required this.practiceId,
    required this.exampleWordId,
    required this.phonemeId,
    required this.phonemeSymbol,
    required this.word,
    required this.ipaTranscription,
    this.meaningVi,
    this.wordAudioUrl,
    required this.ttsUrl,
    required this.overallScore,
    required this.scoreLevel,
    required this.scoreColor,
    this.fluencyScore,
    this.completenessScore,
    this.stressCorrect,
    this.practicedAt,
    this.phonemes = const [],
    this.syllables = const [],
  });

  factory IpaPracticeHistoryDetail.fromJson(Map<String, dynamic> json) {
    return IpaPracticeHistoryDetail(
      practiceId: (json['practiceId'] as num).toInt(),
      exampleWordId: (json['exampleWordId'] as num?)?.toInt() ?? 0,
      phonemeId: (json['phonemeId'] as num?)?.toInt() ?? 0,
      phonemeSymbol: json['phonemeSymbol'] as String? ?? '',
      word: json['word'] as String? ?? '',
      ipaTranscription: json['ipaTranscription'] as String? ?? '',
      meaningVi: json['meaningVi'] as String?,
      wordAudioUrl: json['wordAudioUrl'] as String?,
      ttsUrl: json['ttsUrl'] as String? ?? '',
      overallScore: (json['overallScore'] as num?)?.toInt() ?? 0,
      scoreLevel: json['scoreLevel'] as String? ?? 'NONE',
      scoreColor: json['scoreColor'] as String? ?? 'GRAY',
      fluencyScore: (json['fluencyScore'] as num?)?.toInt(),
      completenessScore: (json['completenessScore'] as num?)?.toInt(),
      stressCorrect: json['stressCorrect'] as bool?,
      practicedAt: json['practicedAt'] != null
          ? DateTime.tryParse(json['practicedAt'] as String)
          : null,
      phonemes: (json['phonemes'] as List<dynamic>?)
              ?.map((e) => PhonemeScore.fromJson(e as Map<String, dynamic>))
              .toList() ??
          const [],
      syllables: (json['syllables'] as List<dynamic>?)
              ?.map((e) => SyllableScore.fromJson(e as Map<String, dynamic>))
              .toList() ??
          const [],
    );
  }

  /// Trả về URL phát âm mẫu chuẩn của từ (ưu tiên CDN, fallback sang TTS stream của backend)
  String resolveSampleAudioUrl(String apiBaseOrigin) {
    if (wordAudioUrl != null && wordAudioUrl!.isNotEmpty) {
      return wordAudioUrl!;
    }
    return '$apiBaseOrigin$ttsUrl';
  }
}
```

---

## 4. Hướng dẫn triển khai UI & Luồng UX trên Flutter

### 4.1. Dùng chung Widget Kết quả chấm phát âm
Cả `PronunciationResultResponse` (trả về ngay sau `POST /practice`) và `IpaPracticeHistoryDetail` (trả về từ `GET /history/{practiceId}`) đều dùng chung các trường:
`overallScore`, `scoreLevel`, `fluencyScore`, `completenessScore`, `stressCorrect`, `phonemes`, `syllables`.
- Khuyến nghị tách 1 widget dùng chung `PronunciationBreakdownView(...)` nhận các trường trên để dùng cho cả:
  1. **BottomSheet / Card kết quả ngay sau khi thu âm**.
  2. **Màn hình / BottomSheet Xem chi tiết lịch sử chấm** khi bấm vào 1 item ở tab Lịch sử.

### 4.2. Xử lý nút Nghe Audio (Giọng học viên vs Audio mẫu chuẩn)
Hệ thống **không upload lưu file ghi âm của học viên lên Cloud** để đảm bảo tốc độ chấm phản hồi nhanh nhất:
1. **Ngay tại màn hình vừa thu âm xong**:
   - File ghi âm vừa thu vẫn nằm ở `localRecordedFilePath` (trong `getTemporaryDirectory()`).
   - Hiện đủ 2 nút: **[Nghe lại giọng bạn]** (phát từ `localRecordedFilePath`) và **[Nghe mẫu chuẩn]** (phát từ `exampleWord.audioUrl ?? ttsUrl`).
2. **Khi mở từ Danh sách lịch sử (`IpaPracticeHistoryDetail`)**:
   - Ẩn nút "Nghe lại giọng bạn".
   - Hiện nút **[Nghe mẫu chuẩn]** phát từ `detail.resolveSampleAudioUrl(baseOrigin)` *(nhớ truyền header `Authorization: Bearer <token>` nếu URL rơi vào nhánh `ttsUrl` `/api/v1/ipa/phonemes/tts/stream...`)* và nút **[Luyện lại từ này]** (điều hướng sang màn thu âm với `detail.exampleWordId`).

### 4.3. Hiển thị Chi tiết từng Âm vị (`PhonemeScore`)
- Tô màu chữ/chip theo `color`:
  - `"GREEN"` $\rightarrow$ Xanh lá (Đạt chuẩn $\ge 80$)
  - `"YELLOW"` $\rightarrow$ Vàng/Cam (Tạm ổn $60 - 79$)
  - `"RED"` $\rightarrow$ Đỏ (Cần sửa $< 60$)
  - `"GRAY"` $\rightarrow$ Xám (Không xác định)
- Nếu `recognizedPhoneme != expectedPhoneme` và `color == "RED"`, hiển thị rõ sự đối chiếu:
  - Ví dụ: **`/ɔ/`** *(Bạn đọc giống `/ɑ/` • 55đ)* kèm dòng `correctionHint` bên dưới để người học biết cách đặt lại môi/lưỡi.
- Thu thập danh sách gợi ý cần sửa: lọc các phần tử có `correctionHint != null && correctionHint!.isNotEmpty` để hiển thị trong khung **"Gợi ý cải thiện khẩu hình"**.

---

## 5. Bảng Mã lỗi cần xử lý trên App

| Mã lỗi (`code`) | HTTP | Tên lỗi | Khi nào xảy ra | Gợi ý xử lý trên Flutter |
|---|---|---|---|---|
| `8112` | `400` | `SPEAKING_AUDIO_NO_SPEECH` | Học viên bấm thu âm nhưng im lặng hoặc mic không thu được tiếng nói | Hiện thông báo nhẹ: *"Không phát hiện tiếng nói, bạn hãy nói to và rõ hơn nhé"* (cho thu lại ngay) |
| `5010` | `415` | `UNSUPPORTED_AUDIO_FORMAT` | Gửi sai định dạng file ghi âm (ví dụ AAC/M4A thay vì WAV/WEBM/OGG) | Kiểm tra cấu hình recorder trên Flutter xuất chuẩn `AudioEncoder.wav` (16kHz, mono) |
| `5012` | `400` | `AUDIO_EMPTY_OR_CORRUPT` | File ghi âm rỗng (bấm thu rồi nhả tay quá nhanh $< 0.2\text{s}$) | Chặn thời lượng thu tối thiểu ~0.5 giây trên UI trước khi gửi |
| `4029` | `429` | `RATE_LIMIT_EXCEEDED` | Gửi quá 20 lần chấm trong 1 phút | Báo *"Bạn thao tác quá nhanh, vui lòng đợi vài giây"* |
| `6001` | `403` | `QUOTA_EXCEEDED` | Hết lượt chấm AI trong ngày của gói hiện tại | Mở popup gợi ý nâng cấp gói Premium |
| `5013` | `503` | `PRONUNCIATION_UNAVAILABLE` | Azure Speech timeout hoặc gián đoạn mạng | Báo dịch vụ bận tạm thời, cho phép thử lại |
| `9101` | `404` | `PHONEME_NOT_FOUND` | `phonemeId` không tồn tại | Quay lại màn bảng 44 âm IPA |
| `9105` | `404` | `PRACTICE_LOG_NOT_FOUND` | `practiceId` không tồn tại hoặc không thuộc tài khoản đang đăng nhập | Làm mới lại danh sách lịch sử |

