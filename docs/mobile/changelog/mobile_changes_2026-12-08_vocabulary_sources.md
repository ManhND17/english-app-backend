# Thay đổi API cho Mobile — Từ loại và nguồn dữ liệu từ vựng (08/12/2026)

> Base path: `/api/v1`, header `Authorization: Bearer <access-token>`. Mọi response bọc trong `ApiResponse<T>` (`success`, `message`, `data`, `timestamp`).

Không có thay đổi BREAKING. App bản cũ vẫn chạy bình thường.

## Tóm tắt
| Loại | Endpoint | Ghi chú |
|---|---|---|
| THAY ĐỔI | `GET /vocabulary/{id}`, `GET /vocabulary` | thêm field `partOfSpeech` (nullable) |
| MỚI | `GET /content-sources` | danh sách nguồn dữ liệu và câu ghi nguồn theo giấy phép |

## 1. Từ loại trong từ vựng (`GET /vocabulary/{id}`, `GET /vocabulary`)
Mỗi `VocabularyResponse` có thêm:

| Field | Kiểu | Ghi chú |
|---|---|---|
| `partOfSpeech` | string, nullable | Từ loại tiếng Anh, có thể gồm nhiều loại cách nhau bằng dấu phẩy, ví dụ `"noun, verb"`. `null` với từ cũ chưa có thông tin |

```json
{
  "id": 1203,
  "word": "abandon",
  "partOfSpeech": "verb",
  "ipaTranscription": "/əˈbændən/",
  "cefrLevel": "B1",
  "definitionVi": "từ bỏ, bỏ rơi",
  "status": "PUBLISHED"
}
```

Các field `source`, `qualityFlags`, `attribution`, `importBatchId`, `updatedBy`, `reviewedBy`, `reviewedAt`, `reviewNote` cũng xuất hiện trong response nhưng **luôn `null` với học viên** (chỉ dành cho web quản trị). Mobile bỏ qua.

Học viên vẫn chỉ nhận từ `PUBLISHED`. Trạng thái mới `REJECTED` chỉ có ở web quản trị, mobile không bao giờ nhận được.

## 2. Nguồn dữ liệu (`GET /content-sources`)
Mục đích: hiển thị màn "Nguồn dữ liệu / Giấy phép" trong phần Cài đặt hoặc Giới thiệu. Một số nguồn (CEFR-J, Wiktionary theo CC BY-SA) **yêu cầu ghi nguồn** khi hiển thị nội dung cho người dùng, nên app cần có màn này.

**Request**: không có tham số. Cần đăng nhập (mọi role).

**Response** — `data` là mảng, đã sắp theo thứ tự hiển thị:
```json
[
  {
    "code": "CEFR_J",
    "name": "CEFR-J Wordlist",
    "url": "https://github.com/openlanguageprofiles/olp-en-cefrj",
    "license": "Miễn phí cho nghiên cứu và thương mại, bắt buộc trích dẫn",
    "attributionText": "The CEFR-J Wordlist Version 1.5. Compiled by Yukio Tono, Tokyo University of Foreign Studies. Copyright Tono Laboratory, TUFS."
  },
  {
    "code": "WIKTIONARY",
    "name": "Wiktionary (trích xuất bởi Kaikki.org)",
    "url": "https://kaikki.org/dictionary/",
    "license": "CC BY-SA 4.0 và GFDL",
    "attributionText": "Nghĩa và câu ví dụ lấy từ Wiktionary, trích xuất bởi Kaikki.org (wiktextract, Tatu Ylonen), theo giấy phép CC BY-SA 4.0."
  }
]
```
`url` có thể `null`.

**Lỗi**
| HTTP | code | Khi nào | Mobile nên làm gì |
|---|---|---|---|
| 401 | — | Chưa đăng nhập hoặc token hết hạn | Làm mới token như các API khác |

## Hành động cần làm phía mobile
- [ ] (Tuỳ chọn) Hiển thị `partOfSpeech` cạnh từ ở màn chi tiết từ vựng khi khác `null`.
- [ ] Thêm màn "Nguồn dữ liệu" gọi `GET /content-sources`, hiển thị `name`, `license`, `attributionText` và mở `url` khi bấm.
