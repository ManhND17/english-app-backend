# Thay đổi API cho mobile · Nâng cấp chi tiết âm tiết (Syllables) và âm vị chuẩn IPA (03/11/2026)

> Quy ước chung (base path `/api/v1`, format response `ApiResponse<T>`, format lỗi `ErrorResponse`) như [mobile_api.md](../mobile_api.md).

Tài liệu này tổng hợp nâng cấp hệ thống chấm điểm phát âm AI qua Azure Cognitive Services Pronunciation Assessment, hỗ trợ trả về điểm chi tiết cho **từng âm tiết (syllable)** và **từng âm vị chuẩn IPA (phoneme)** để mobile Flutter xây dựng giao diện hiển thị trực quan và sinh động hơn cho học viên.

---

## 1. Tóm tắt các điểm nâng cấp

| Ưu tiên | API / Khu vực | Thay đổi chính | Flutter cần làm |
|---|---|---|---|
| **CẢI THIỆN (Tương thích ngược)** | `POST /api/v1/ipa/phonemes/practice` | Trả thêm mảng `syllables` chi tiết từng âm tiết kèm điểm, màu, level | Bổ sung field `syllables` vào Model Dart để render UI chips |
| **CẢI THIỆN** | `POST .../placement-test/...` & `POST .../final-test/...` | Trường `pronunciationResult` có thêm `syllables` và `phonemes` chuẩn IPA | Tùy chọn hiển thị chi tiết khi xem lại câu hỏi phát âm |
| **CHUẨN HÓA** | Ký hiệu âm vị (`phoneme`) | Header backend chuyển sang `"PhonemeAlphabet": "IPA"` (chuẩn quốc tế IPA) | Không cần map lại ký hiệu Microsoft SAPI |
| **CHÍNH XÁC HƠN** | `stressCorrect` | Tính toán đúng trên số âm tiết thực tế nhận diện được từ audio | Hiển thị kết quả đánh giá trọng âm từ chính xác |

---

## 2. Chi tiết hợp đồng API (Contract)

### 2.1. Luyện phát âm từ ví dụ IPA (`POST /api/v1/ipa/phonemes/practice`)

- **Method:** `POST`
- **Content-Type:** `multipart/form-data`
- **Headers:** `Authorization: Bearer <accessToken>`
- **Form params:**
  - `exampleWordId` (Long, bắt buộc): ID của từ ví dụ.
  - `audio` (File, bắt buộc): File ghi âm định dạng WAV, WEBM hoặc OGG (tối đa 5MB).

#### Response mẫu (200 OK):

```json
{
  "success": true,
  "message": "Thành công",
  "data": {
    "practiceId": 1205,
    "exampleWordId": 101,
    "phonemeId": 1,
    "overallScore": 84,
    "scoreLevel": "EXCELLENT",
    "fluencyScore": 82,
    "completenessScore": 100,
    "stressCorrect": true,
    "syllables": [
      {
        "syllable": "ʃiː",
        "accuracyScore": 88,
        "scoreLevel": "EXCELLENT",
        "color": "GREEN"
      },
      {
        "syllable": "p",
        "accuracyScore": 55,
        "scoreLevel": "NEEDS_PRACTICE",
        "color": "RED"
      }
    ],
    "phonemes": [
      {
        "phoneme": "ʃ",
        "expectedPhoneme": "ʃ",
        "recognizedPhoneme": "ʃ",
        "accuracyScore": 92,
        "errorType": "NONE",
        "correctionHint": null,
        "scoreLevel": "EXCELLENT",
        "color": "GREEN"
      },
      {
        "phoneme": "iː",
        "expectedPhoneme": "iː",
        "recognizedPhoneme": "iː",
        "accuracyScore": 85,
        "errorType": "NONE",
        "correctionHint": null,
        "scoreLevel": "EXCELLENT",
        "color": "GREEN"
      },
      {
        "phoneme": "p",
        "expectedPhoneme": "p",
        "recognizedPhoneme": "b",
        "accuracyScore": 55,
        "errorType": "SUBSTITUTION",
        "correctionHint": "Chú ý phát âm rõ và đúng khẩu hình của âm này",
        "scoreLevel": "NEEDS_PRACTICE",
        "color": "RED"
      }
    ]
  },
  "timestamp": "2026-11-03T15:00:00"
}
```

---

## 3. Đặc tả các trường mới và ý nghĩa

### 3.1. Đối tượng `SyllableScore` (trong mảng `syllables`)

| Trường | Kiểu dữ liệu | Ý nghĩa | Giá trị mẫu |
|---|---|---|---|
| `syllable` | `String` | Ký hiệu âm tiết phiên âm theo chuẩn IPA | `"ʃiː"`, `"p"`, `"hə"`, `"loʊ"` |
| `accuracyScore` | `int?` | Điểm chính xác của riêng âm tiết này (0 - 100) | `88`, `55` |
| `scoreLevel` | `String` | Xếp loại chất lượng âm tiết | `"EXCELLENT"` (>=80), `"GOOD"` (60-79), `"NEEDS_PRACTICE"` (<60) |
| `color` | `String` | Mã màu định sẵn từ backend cho UI | `"GREEN"` (Xanh), `"YELLOW"` (Vàng), `"RED"` (Đỏ) |

### 3.2. Đối tượng `PhonemeScore` (trong mảng `phonemes`)

Toàn bộ ký hiệu trong `phoneme`, `expectedPhoneme`, `recognizedPhoneme` hiện được trả về dưới dạng **ký tự phiên âm quốc tế IPA** (ví dụ: `ʃ`, `iː`, `θ`, `ð`, `æ`, `dʒ`), giúp đồng bộ 100% với ký hiệu hiển thị trên từ điển và màn hình từ vựng mà không cần qua bảng ánh xạ phụ.

---

## 4. Hướng dẫn cập nhật Model trong Flutter (Dart)

### 4.1. Khởi tạo `SyllableScore`

```dart
class SyllableScore {
  final String syllable;
  final int? accuracyScore;
  final String scoreLevel;
  final String color;

  const SyllableScore({
    required this.syllable,
    this.accuracyScore,
    required this.scoreLevel,
    required this.color,
  });

  factory SyllableScore.fromJson(Map<String, dynamic> json) {
    return SyllableScore(
      syllable: json['syllable'] as String? ?? '',
      accuracyScore: (json['accuracyScore'] as num?)?.toInt(),
      scoreLevel: json['scoreLevel'] as String? ?? 'NONE',
      color: json['color'] as String? ?? 'NONE',
    );
  }

  Map<String, dynamic> toJson() => {
    'syllable': syllable,
    'accuracyScore': accuracyScore,
    'scoreLevel': scoreLevel,
    'color': color,
  };
}
```

### 4.2. Cập nhật `PronunciationResultResponse`

```dart
class PronunciationResultResponse {
  final int? practiceId;
  final int? exampleWordId;
  final int? phonemeId;
  final int? overallScore;
  final String scoreLevel;
  final int? fluencyScore;
  final int? completenessScore;
  final bool? stressCorrect;
  final List<PhonemeScore> phonemes;
  final List<SyllableScore> syllables; // <-- Thêm trường này

  const PronunciationResultResponse({
    this.practiceId,
    this.exampleWordId,
    this.phonemeId,
    this.overallScore,
    required this.scoreLevel,
    this.fluencyScore,
    this.completenessScore,
    this.stressCorrect,
    this.phonemes = const [],
    this.syllables = const [], // <-- Default rỗng để an toàn
  });

  factory PronunciationResultResponse.fromJson(Map<String, dynamic> json) {
    return PronunciationResultResponse(
      practiceId: json['practiceId'] as int?,
      exampleWordId: json['exampleWordId'] as int?,
      phonemeId: json['phonemeId'] as int?,
      overallScore: (json['overallScore'] as num?)?.toInt(),
      scoreLevel: json['scoreLevel'] as String? ?? 'NONE',
      fluencyScore: (json['fluencyScore'] as num?)?.toInt(),
      completenessScore: (json['completenessScore'] as num?)?.toInt(),
      stressCorrect: json['stressCorrect'] as bool?,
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
}
```

---

## 5. Gợi ý thiết kế giao diện UI/UX trên Mobile

```
+-----------------------------------------------------------+
|                      KẾT QUẢ PHÁT ÂM                      |
|                         [ 84 / 100 ]                      |
|                          EXCELLENT                        |
+-----------------------------------------------------------+
| 1. ÂM TIẾT (Syllables):                                   |
|    +--------------------+       +--------------------+    |
|    |      /ʃiː/         |       |        /p/         |    |
|    |   88 - Rất tốt     |       |   55 - Cần chú ý   |    |
|    |    (Màu Xanh)      |       |     (Màu Đỏ)       |    |
|    +--------------------+       +--------------------+    |
|                                                           |
| 2. CHI TIẾT ÂM VỊ (Phonemes):                             |
|    /ʃ/ (92 Xanh)  •  /iː/ (85 Xanh)  •  /p/ (55 Đỏ)       |
|                                                           |
| 3. GỢI Ý ĐIỀU CHỈNH:                                      |
|    "Chú ý phát âm rõ và đúng khẩu hình của âm /p/"        |
+-----------------------------------------------------------+
```

1. **Hiển thị Âm tiết (Syllable Chips)**:
   - Dùng màu `color` (`GREEN` -> `Colors.green`, `YELLOW` -> `Colors.amber`, `RED` -> `Colors.redAccent`).
   - Giúp người học nhìn nhanh thấy âm tiết nào trong từ đang đọc tốt và âm tiết nào bị nuốt âm hoặc sai.
2. **Hiển thị Trọng âm (`stressCorrect`)**:
   - Nếu từ có $\ge 2$ âm tiết: Nếu `stressCorrect == true`, hiển thị badge nhỏ: "Nhấn trọng âm chuẩn"; nếu `false`, nhắc nhở: "Lưu ý vị trí nhấn trọng âm".
   - Nếu từ chỉ có 1 âm tiết, trường này trả về `null` (ẩn badge trọng âm).

---

## 6. Tính tương thích ngược (Backward Compatibility)

- Các client app phiên bản hiện tại chưa cập nhật `syllables` **vẫn hoạt động 100% bình thường**, không bị lỗi parse hay văng app (crash).
- Mọi trường dữ liệu hiện hữu (`overallScore`, `fluencyScore`, `phonemes`, v.v.) được giữ nguyên kiểu dữ liệu và ý nghĩa nghiệp vụ.
