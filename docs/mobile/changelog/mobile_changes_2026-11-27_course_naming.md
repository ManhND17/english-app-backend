# Thay đổi API cho Mobile — Đổi tên "class" thành "course" (27/11/2026)

> Base path: `/api/v1`, header `Authorization: Bearer <access-token>`. Mọi response bọc trong `ApiResponse<T>` (`success`, `message`, `data`, `timestamp`).

Backend đổi tên toàn bộ "class/lớp" thành "course/khóa học". Chỉ **hai điểm** trên API mà app học viên đọc bị đổi tên. Không có endpoint, request hay quy tắc nghiệp vụ nào thay đổi.

## Tóm tắt
| Loại | Vị trí | Cũ | Mới |
|---|---|---|---|
| BREAKING | Field `classId` của `CourseWeekResponse` (tuần học của khóa) | `classId` | `courseId` |
| BREAKING | `reasonCode` của mục gợi ý học hằng ngày | `CLASS_SYLLABUS` | `COURSE_SYLLABUS` |

## Làm gì để không bị lỗi
Backend **đã chuyển sang tên mới** (đã merge vào `main`, tự deploy lên Azure). Phát hành sớm một bản app đọc được tên mới; nên đọc cả hai tên để vẫn chạy đúng nếu gặp backend cũ (môi trường thử, bản local).

1. Tìm trong repo Flutter các chuỗi `classId`, `class_id`, `CLASS_SYLLABUS`, `classSyllabus`.
2. Đọc tuần học: `json['courseId'] ?? json['classId']`.
3. `reasonCode`: xử lý cả `COURSE_SYLLABUS` và `CLASS_SYLLABUS`; nhãn hiển thị là "Theo lịch học của khóa học". Nếu `reasonCode` được parse thành `enum`, giá trị lạ không được làm app lỗi hay mất mục gợi ý, mà phải rơi về hiển thị mặc định.
4. Sau khi mọi người đã cập nhật app, có thể bỏ nhánh `classId` / `CLASS_SYLLABUS` cũ.

## 1. Tuần học của khóa
Xuất hiện trong `week` của các response tuần học, ví dụ `GET /student/courses/{courseId}/weeks`.

```json
// cũ
"week": { "id": 45, "classId": 15, "weekNumber": 2, "title": "Environmental Challenges", "status": "PUBLISHED", "startDate": "2026-11-10", "activityCount": 2 }
// mới
"week": { "id": 45, "courseId": 15, "weekNumber": 2, "title": "Environmental Challenges", "status": "PUBLISHED", "startDate": "2026-11-10", "activityCount": 2 }
```
Giá trị không đổi (là id của khóa học), chỉ đổi tên field.

## 2. Gợi ý học hằng ngày
`reasonCode` của mục "từ mới theo lịch học của khóa" đổi tên, `reasonParams` vẫn là `{courseId}`.

| Cũ | Mới | Nhãn hiển thị |
|---|---|---|
| `CLASS_SYLLABUS` | `COURSE_SYLLABUS` | "Theo lịch học của khóa học" |

Các mã khác (`SRS_DUE`, `ROADMAP_NEXT`, `WEAK_PHONEME`, `WEAK_SKILL`, `GOAL_FOCUS`, `ASSIGNMENT_OVERDUE`, `ASSIGNMENT_DUE`, `KEEP_STREAK`) giữ nguyên. Kế hoạch hôm nay đã được tạo trước khi deploy sẽ được cập nhật sang mã mới cùng lúc.

## Lưu ý thứ tự
Với backend mới, app phiên bản cũ (chưa có các bước trên) sẽ thiếu field tuần học (`classId` không còn) và không nhận ra nhãn gợi ý `COURSE_SYLLABUS` cho tới khi cập nhật.
