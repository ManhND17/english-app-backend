# Thay đổi API cho mobile · báo cáo cuối khóa và lộ trình tiếp theo (30/10/2026)

> Phần làm bài kiểm tra cuối khóa (PR A) đã có trong [final_assessment_mobile_guide.md](../../final_assessment/final_assessment_mobile_guide.md)
> mục 1–5. Đợt này thêm **báo cáo cuối khóa** và **tạo lộ trình tiếp theo** (PR B): chi tiết request / response, cách
> hiển thị và mã lỗi ở **mục 6** của tài liệu đó. Quy ước chung như [mobile_api.md](../mobile_api.md).

## 1. Việc cần làm

| Ưu tiên | Việc | Tài liệu |
|---|---|---|
| **Bắt buộc** | Màn **Báo cáo cuối khóa**: CEFR trước → sau, bảng kỹ năng, điểm mạnh, điểm cần cải thiện kèm lời khuyên, nhận xét, gợi ý lộ trình | mục 6.1 |
| **Bắt buộc** | Trạng thái `PENDING` ("Đang viết nhận xét…"), báo cáo bỏ qua bài (`skipped`), bỏ qua bài đầu vào (`placementSkipped`), dòng Nói (`inTest = false`), nhãn "ít dữ liệu" (`lowEvidence`) | mục 6.1 |
| **Bắt buộc** | Nút **"Bắt đầu lộ trình mới"** và **"Điều chỉnh"** (mục tiêu CEFR, số phút / ngày, kỹ năng tập trung) → `POST /final-test/reports/{id}/next-roadmap`, rồi theo dõi trạng thái tạo lộ trình như sau bài đầu vào | mục 6.2 |
| **Bắt buộc** | Thông báo `FINAL_REPORT` (`assessmentId`) mở thẳng màn báo cáo | mục 5, [notifications_mobile_guide.md](../../notifications/notifications_mobile_guide.md) |
| Nên làm | Lịch sử báo cáo các lộ trình trước: `GET /final-test/reports` | mục 6 |

## 2. API mới

| API | Việc |
|---|---|
| `GET /api/v1/final-test/reports` | Báo cáo của học viên, mới nhất trước |
| `GET /api/v1/final-test/reports/{id}` | Một báo cáo |
| `POST /api/v1/final-test/reports/{id}/next-roadmap` | Body tùy chọn `{ targetCefr, dailyStudyMinutes, focusSkills }`; trả trạng thái tạo lộ trình như `GET /onboarding/roadmap/status` |

## 3. Luồng đầy đủ

```
Hoàn thành lộ trình ── thông báo FINAL_TEST ──► GET /final-test/eligibility ──► làm bài (mục 3)
   │                                                                              │
   │                                                     POST /{sessionId}/complete → assessmentId (CEFR ngay)
   │                                                                              │
   │                                    báo cáo PENDING ── vài giây ──► READY + thông báo FINAL_REPORT
   │                                                                              │
   └─ hoặc POST /final-test/skip (báo cáo READY, không so sánh)       GET /final-test/reports/{assessmentId}
                                                                                  │
                                              POST /final-test/reports/{id}/next-roadmap (có thể điều chỉnh)
                                                                                  │
                                              GET /onboarding/roadmap/status ... READY + thông báo ROADMAP
```

## 4. Mã lỗi của phần này

| Mã | HTTP | Khi nào |
|---|---|---|
| 5103 `FINAL_REPORT_ALREADY_USED` | 409 | Báo cáo đã tạo lộ trình, hoặc không còn là báo cáo của lộ trình hiện tại |
| 5101 `FINAL_TEST_NOT_ELIGIBLE` (`data.reason = ROADMAP_GENERATING`) | 409 | Đang tạo lộ trình |
| 5104 `FINAL_REPORT_NOT_FOUND` | 404 | Không tìm thấy / không phải của học viên |
| 4001 `INVALID_REQUEST` | 400 | `targetCefr` thấp hơn trình độ vừa đạt |
| 4000 `VALIDATION_FAILED` | 400 | `dailyStudyMinutes` ngoài 5–120 |

## 5. Refresh token gửi trong body (bắt buộc sửa, có thời gian chuyển tiếp)

`POST /auth/refresh-token` và `POST /auth/logout` nhận refresh token trong **JSON body** thay cho query string (token
trên URL bị ghi vào log của server và proxy):

```http
POST /api/v1/auth/refresh-token
Content-Type: application/json

{ "refreshToken": "<refresh-token>" }
```

`/auth/logout` gửi cùng body (kèm `Authorization: Bearer <access-token>` như trước). Response không đổi.

- **Tạm thời** backend vẫn nhận `?refreshToken=` cho app bản cũ; khi có cả hai thì body được dùng. Query param sẽ bị bỏ ở
  một bản sau, nên app cần chuyển sang body trong bản phát hành tới.
- Thiếu token (body rỗng và không có query) → 400 `MISSING_PARAMETER` (4004).
- Web đã chuyển sang body.
