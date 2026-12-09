# Thay đổi API cho Mobile: Nguồn tham chiếu ngữ pháp và phạm vi nguồn dữ liệu (09/12/2026)

> Base path: `/api/v1`, header `Authorization: Bearer <access-token>`. Mọi response bọc trong `ApiResponse<T>` (`success`, `message`, `data`, `timestamp`).

Không có thay đổi BREAKING. App bản cũ vẫn chạy bình thường vì chỉ thêm field.

## Tóm tắt
| Loại | Endpoint | Ghi chú |
|---|---|---|
| THAY ĐỔI | `GET /grammar-points` | thêm object `reference` (nullable): nguồn đối chiếu cấp độ CEFR của chủ điểm |
| THAY ĐỔI | `GET /content-sources` | thêm field `appliesTo` (nullable) và 4 nguồn mới |

## 1. Nguồn tham chiếu của chủ điểm ngữ pháp (`GET /grammar-points`)
Mỗi phần tử có thêm `reference`:

| Field | Kiểu | Ghi chú |
|---|---|---|
| `reference` | object, nullable | `null` với chủ điểm do giáo viên tạo trong khóa học |
| `reference.sourceCode` | string | Mã nguồn trong `GET /content-sources`: `CEFRJ_GRAMMAR` (đối chiếu với CEFR-J Grammar Profile) hoặc `PROJECT_AUTHORED` (hồ sơ không có mục tương ứng, cấp độ do nhóm biên soạn xác định) |
| `reference.items` | array | Các mục tương ứng trong CEFR-J Grammar Profile; rỗng khi `sourceCode = PROJECT_AUTHORED` |
| `reference.items[].id` | string | Số thứ tự mục trong bộ dữ liệu, ví dụ `"62"` |
| `reference.items[].code` | string | Mã viết tắt của mục, ví dụ `"TA.PRPF.AFF"` |
| `reference.items[].item` | string | Tên mục (tiếng Anh) |
| `reference.items[].sentenceType` | string, nullable | Loại câu, ví dụ `"AFF. DEC."` |
| `reference.items[].cefrj` | string, nullable | Cấp độ CEFR-J, ví dụ `"A2.1"` |
| `reference.items[].coreInventory` | string, nullable | Cấp độ theo British Council – EAQUALS Core Inventory, ví dụ `"A2-B1"` |
| `reference.items[].egp` | string, nullable | Cấp độ theo English Grammar Profile, ví dụ `"B1-B2, C2"`; có thể là `"N/A"` |
| `reference.note` | string, nullable | Giải thích khi đối chiếu chỉ một phần hoặc không có mục tương ứng |

```json
{
  "id": 16,
  "code": "PRESENT_PERFECT",
  "nameVi": "Thì hiện tại hoàn thành",
  "nameEn": "Present perfect",
  "cefrLevel": "B1",
  "summaryVi": "...",
  "sortOrder": 10,
  "reference": {
    "sourceCode": "CEFRJ_GRAMMAR",
    "items": [
      {
        "id": "62",
        "code": "TA.PRPF.AFF",
        "item": "TENSE/ASPECT: PRESENT PERFECT",
        "sentenceType": "AFF. DEC.",
        "cefrj": "A2.1",
        "coreInventory": "A2-B1",
        "egp": "B1-B2, C2"
      }
    ],
    "note": null
  }
}
```

## 2. Phạm vi của nguồn dữ liệu (`GET /content-sources`)
Mỗi nguồn có thêm `appliesTo` (string, nullable): nội dung nào trong app lấy từ nguồn đó, ví dụ `"Từ vựng: phiên âm IPA"`.

Bốn nguồn mới: `CEFRJ_GRAMMAR`, `CORE_INVENTORY`, `EGP` (khung tham chiếu cấp độ ngữ pháp) và `PROJECT_AUTHORED` (bài luyện, câu hỏi xếp lớp, kịch bản luyện nói do đội ngũ ứng dụng biên soạn).

```json
{
  "code": "CEFRJ_GRAMMAR",
  "name": "CEFR-J Grammar Profile (ver. 20180315)",
  "url": "https://github.com/openlanguageprofiles/olp-en-cefrj",
  "license": "Miễn phí cho nghiên cứu và thương mại, bắt buộc trích dẫn",
  "attributionText": "The CEFR-J Grammar Profile Version 20180315. Copyright Tono Laboratory, Tokyo University of Foreign Studies. Retrieved via Open Language Profiles (github.com/openlanguageprofiles/olp-en-cefrj).",
  "appliesTo": "Ngữ pháp: đối chiếu cấp độ CEFR của từng chủ điểm"
}
```

## Hành động cần làm phía mobile
- [ ] (Tuỳ chọn) Ở màn chủ điểm ngữ pháp, hiển thị dòng "Cấp độ đối chiếu: CEFR-J A2.1 · Core Inventory A2-B1 · EGP B1-B2" từ `reference.items`, và `reference.note` nếu có.
- [ ] Ở màn "Nguồn dữ liệu", hiển thị thêm `appliesTo` dưới tên nguồn khi khác `null`.
