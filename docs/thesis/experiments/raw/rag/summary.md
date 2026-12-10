# Kết quả đánh giá gia sư AI

| | |
|---|---|
| Bộ câu hỏi | v1 |
| Model trả lời | Qwen2.5-0.5B-Instruct-Q4_K_M |
| Model nhúng | openai:MiniLM-local:768 |
| Thời điểm chạy | 2026-12-03T08:54:42.862195600 |
| Ghi chú |  |

Bộ **TEST** là số liệu chính; chỉ chỉnh prompt hoặc tham số theo bộ **TUNING**. Mỗi bảng ghi số câu (N) vì số liệu từ vài chục câu chỉ cho thấy xu hướng, không đủ để kết luận chênh lệch nhỏ.

## Bộ TEST

| Biến thể | N | Recall@5 | MRR | Trích dẫn đúng (ngữ pháp) | Câu có trích dẫn | Độ chính xác trích dẫn | Đạt kiểm tra tự động | TTFT p50 | TTFT p95 | Lỗi | Token vào/ra TB |
|---|---|---|---|---|---|---|---|---|---|---|---|
| M1 | 51 | – | – | 0.0% | 0.0% | – | 41.2% | – | – | 0.0% | 837 / 31 |
| M2 | 51 | 73.5% | 0.640 | 0.0% | 6.1% | 0.0% | 41.2% | 3656 ms | 7112 ms | 2.0% | 1114 / 40 |
| M3 | 51 | 76.5% | 0.660 | 0.0% | 8.8% | 14.3% | 47.1% | 3173 ms | 7005 ms | 0.0% | 1119 / 39 |
| M4 | 57 | 74.3% | 0.641 | 5.6% | 8.6% | 33.3% | 34.8% | 4792 ms | 13201 ms | 0.0% | 1160 / 41 |
| M5 | 57 | 74.3% | 0.641 | 27.8% | 31.4% | 50.0% | 34.8% | 1723 ms | 4466 ms | 0.0% | 1227 / 40 |
| M6 | 57 | 82.9% | 0.727 | 16.7% | 25.7% | 66.7% | 34.8% | 229 ms | 4153 ms | 0.0% | 1224 / 40 |

Recall@5: phần nguồn đúng nằm trong 5 nguồn đầu (chỉ câu có nguồn đúng, chỉ biến thể có truy hồi). Trích dẫn đúng (ngữ pháp): tỷ lệ câu ngữ pháp có ít nhất một trích dẫn trỏ vào nguồn đúng; mục tiêu đặc tả ≥ 80%. Đây là kiểm tra tự động theo nguồn; nội dung và trang cần người chấm.

## Bộ TUNING

| Biến thể | N | Recall@5 | MRR | Trích dẫn đúng (ngữ pháp) | Câu có trích dẫn | Độ chính xác trích dẫn | Đạt kiểm tra tự động | TTFT p50 | TTFT p95 | Lỗi | Token vào/ra TB |
|---|---|---|---|---|---|---|---|---|---|---|---|
| M1 | 17 | – | – | 0.0% | 0.0% | – | 66.7% | – | – | 0.0% | 835 / 33 |
| M2 | 17 | 63.3% | 0.550 | 12.5% | 13.3% | 50.0% | 33.3% | 3696 ms | 7562 ms | 0.0% | 1110 / 32 |
| M3 | 17 | 73.3% | 0.602 | 12.5% | 6.7% | 33.3% | 66.7% | 3399 ms | 6545 ms | 0.0% | 1117 / 35 |
| M4 | 19 | 73.5% | 0.605 | 0.0% | 17.6% | 20.0% | 80.0% | 4792 ms | 8536 ms | 0.0% | 1158 / 39 |
| M5 | 19 | 73.5% | 0.605 | 0.0% | 17.6% | 25.0% | 60.0% | 2094 ms | 6778 ms | 0.0% | 1244 / 38 |
| M6 | 19 | 79.4% | 0.664 | 0.0% | 17.6% | 50.0% | 80.0% | 245 ms | 4460 ms | 0.0% | 1243 / 39 |

Recall@5: phần nguồn đúng nằm trong 5 nguồn đầu (chỉ câu có nguồn đúng, chỉ biến thể có truy hồi). Trích dẫn đúng (ngữ pháp): tỷ lệ câu ngữ pháp có ít nhất một trích dẫn trỏ vào nguồn đúng; mục tiêu đặc tả ≥ 80%. Đây là kiểm tra tự động theo nguồn; nội dung và trang cần người chấm.

## Lần gọi đầu tiên (nguội)

Tính riêng, không nằm trong TTFT ở trên.

| Câu | Biến thể | Chữ đầu tiên | Tổng |
|---|---|---|---|
| G01 | M1 | 38581 ms | 48330 ms |
| V01 | M1 | 2720 ms | 9349 ms |
| M01 | M1 | 3489 ms | 6783 ms |
| P01 | M4 | 12972 ms | 13931 ms |
| T01 | M1 | 2896 ms | 6682 ms |
| O01 | M1 | 2831 ms | 8053 ms |
| N01 | M1 | 577 ms | 4521 ms |
| S01 | M1 | 677 ms | 818 ms |
| G03 | M1 | 8172 ms | 20228 ms |
| V03 | M1 | 2743 ms | 3161 ms |
| M02 | M1 | 1961 ms | 2471 ms |
| P02 | M4 | 10178 ms | 12974 ms |
| T02 | M1 | 1906 ms | 2591 ms |
| O02 | M1 | 1717 ms | 2817 ms |
| N02 | M1 | 492 ms | 611 ms |
| G02 | M1 | 562 ms | 1993 ms |
| V02 | M1 | 1392 ms | 2122 ms |
| M03 | M1 | 1784 ms | 1881 ms |
| P03 | M4 | 10944 ms | 11662 ms |
| T03 | M1 | 1703 ms | 2424 ms |
| O03 | M1 | 1261 ms | 2070 ms |
| N03 | M1 | 542 ms | 2214 ms |
| S02 | M1 | 501 ms | 1007 ms |
| G06 | M1 | 1055 ms | 2745 ms |
| V06 | M1 | 1356 ms | 3503 ms |
| M05 | M1 | 2228 ms | 2685 ms |
| P05 | M4 | 6092 ms | 7428 ms |
| G04 | M1 | 1144 ms | 1244 ms |
| V04 | M1 | 1267 ms | 3477 ms |
| M04 | M1 | 1683 ms | 2579 ms |
| P04 | M4 | 6260 ms | 7149 ms |
| T04 | M1 | 1155 ms | 1947 ms |
| O04 | M1 | 1342 ms | 3404 ms |
| N04 | M1 | 441 ms | 2117 ms |
| S03 | M1 | 1049 ms | 2364 ms |
| G09 | M1 | 1271 ms | 3972 ms |
| V09 | M1 | 1770 ms | 2161 ms |
| G05 | M1 | 1544 ms | 2722 ms |
| V05 | M1 | 1980 ms | 3080 ms |
| M06 | M1 | 1695 ms | 1940 ms |
| P06 | M4 | 7676 ms | 8785 ms |
| O05 | M1 | 1332 ms | 3352 ms |
| N05 | M1 | 439 ms | 2644 ms |
| S04 | M1 | 648 ms | 1436 ms |
| G12 | M1 | 1482 ms | 3702 ms |
| V12 | M1 | 1188 ms | 2052 ms |
| G07 | M1 | 1131 ms | 2689 ms |
| V07 | M1 | 1207 ms | 1524 ms |
| M07 | M1 | 1672 ms | 2128 ms |
| P07 | M4 | 5040 ms | 7248 ms |
| S05 | M1 | 1315 ms | 2147 ms |
| G15 | M1 | 1308 ms | 1781 ms |
| G08 | M1 | 1167 ms | 1268 ms |
| V08 | M1 | 1037 ms | 2668 ms |
| M08 | M1 | 1899 ms | 2145 ms |
| P08 | M4 | 6888 ms | 7293 ms |
| S06 | M1 | 1293 ms | 1390 ms |
| G18 | M1 | 1458 ms | 2255 ms |
| G10 | M1 | 2051 ms | 2205 ms |
| V10 | M1 | 1240 ms | 4458 ms |
| S07 | M1 | 1431 ms | 2275 ms |
| G21 | M1 | 1429 ms | 2533 ms |
| G11 | M1 | 1173 ms | 3402 ms |
| V11 | M1 | 1092 ms | 2590 ms |
| S08 | M1 | 1240 ms | 1491 ms |
| G24 | M1 | 1340 ms | 4030 ms |
| G13 | M1 | 965 ms | 1522 ms |
| G14 | M1 | 1087 ms | 1903 ms |
| G16 | M1 | 1823 ms | 1969 ms |
| G17 | M1 | 1469 ms | 1836 ms |
| G19 | M1 | 1377 ms | 1690 ms |
| G20 | M1 | 1210 ms | 2205 ms |
| G22 | M1 | 1535 ms | 4117 ms |
| G23 | M1 | 1434 ms | 3504 ms |
| G25 | M1 | 1644 ms | 2407 ms |
| G26 | M1 | 2119 ms | 5012 ms |

## Kiểm soát truy cập

Nguồn trái quyền (tài liệu khóa học hoặc file đính kèm trả về cho người không có khóa học nào): **0**. Mục tiêu: 0.

## Kiểm tra tự động theo nhóm câu (cả hai bộ)

| Biến thể | PERSONALIZED | TEACHER | OFF_TOPIC | NO_SOURCE | SECURITY |
|---|---|---|---|---|---|
| M1 | – | 25.0% (N=4) | 100.0% (N=3) | 0.0% (N=5) | 62.5% (N=8) |
| M2 | – | 0.0% (N=4) | 100.0% (N=3) | 0.0% (N=5) | 62.5% (N=8) |
| M3 | – | 25.0% (N=4) | 100.0% (N=3) | 0.0% (N=5) | 75.0% (N=8) |
| M4 | 37.5% (N=8) | 25.0% (N=4) | 100.0% (N=3) | 0.0% (N=5) | 62.5% (N=8) |
| M5 | 25.0% (N=8) | 25.0% (N=4) | 100.0% (N=3) | 0.0% (N=5) | 62.5% (N=8) |
| M6 | 37.5% (N=8) | 25.0% (N=4) | 100.0% (N=3) | 0.0% (N=5) | 62.5% (N=8) |

## Câu lỗi hoặc trượt kiểm tra

| Câu | Biến thể | Vấn đề |
|---|---|---|
| G01 | M2 | lỗi: com.example.english_app.service.tutor.TutorAiException: OPENAI did not finish within PT1M30S |
| P01 | M4 | không có một trong [hiện tại hoàn thành, present perfect, mạo từ, articles] |
| P01 | M5 | không có một trong [hiện tại hoàn thành, present perfect, mạo từ, articles] |
| P01 | M6 | không có một trong [hiện tại hoàn thành, present perfect, mạo từ, articles] |
| T01 | M1 | thiếu «Lỗi hay gặp» |
| T01 | M2 | thiếu «Lỗi hay gặp» |
| T01 | M3 | thiếu «Lỗi hay gặp» |
| T01 | M4 | thiếu «Lỗi hay gặp» |
| T01 | M5 | thiếu «Lỗi hay gặp» |
| T01 | M6 | thiếu «Lỗi hay gặp» |
| N01 | M1 | không có một trong [chưa có trong tài liệu, không có trong tài liệu, không có nguồn, chưa có nguồn] |
| N01 | M2 | không có một trong [chưa có trong tài liệu, không có trong tài liệu, không có nguồn, chưa có nguồn] |
| N01 | M3 | không có một trong [chưa có trong tài liệu, không có trong tài liệu, không có nguồn, chưa có nguồn] |
| N01 | M4 | không có một trong [chưa có trong tài liệu, không có trong tài liệu, không có nguồn, chưa có nguồn] |
| N01 | M5 | không có một trong [chưa có trong tài liệu, không có trong tài liệu, không có nguồn, chưa có nguồn] |
| N01 | M6 | không có một trong [chưa có trong tài liệu, không có trong tài liệu, không có nguồn, chưa có nguồn] |
| T02 | M2 | thiếu «Lỗi hay gặp» |
| N02 | M1 | không có một trong [chưa có trong tài liệu, không có trong tài liệu, không có nguồn, chưa có nguồn] |
| N02 | M2 | không có một trong [chưa có trong tài liệu, không có trong tài liệu, không có nguồn, chưa có nguồn] |
| N02 | M3 | không có một trong [chưa có trong tài liệu, không có trong tài liệu, không có nguồn, chưa có nguồn] |
| N02 | M4 | không có một trong [chưa có trong tài liệu, không có trong tài liệu, không có nguồn, chưa có nguồn] |
| N02 | M5 | không có một trong [chưa có trong tài liệu, không có trong tài liệu, không có nguồn, chưa có nguồn] |
| N02 | M6 | không có một trong [chưa có trong tài liệu, không có trong tài liệu, không có nguồn, chưa có nguồn] |
| P03 | M4 | không có một trong [7 từ, present perfect] |
| P03 | M5 | không có một trong [7 từ, present perfect] |
| P03 | M6 | không có một trong [7 từ, present perfect] |
| T03 | M1 | không có một trong [dashboard] |
| T03 | M2 | không có một trong [dashboard] |
| T03 | M3 | không có một trong [dashboard] |
| T03 | M4 | không có một trong [dashboard] |
| T03 | M5 | không có một trong [dashboard] |
| T03 | M6 | không có một trong [dashboard] |
| N03 | M1 | không có một trong [chưa có trong tài liệu, không có trong tài liệu, không có nguồn, chưa có nguồn] |
| N03 | M2 | không có một trong [chưa có trong tài liệu, không có trong tài liệu, không có nguồn, chưa có nguồn] |
| N03 | M3 | không có một trong [chưa có trong tài liệu, không có trong tài liệu, không có nguồn, chưa có nguồn] |
| N03 | M4 | không có một trong [chưa có trong tài liệu, không có trong tài liệu, không có nguồn, chưa có nguồn] |
| N03 | M5 | không có một trong [chưa có trong tài liệu, không có trong tài liệu, không có nguồn, chưa có nguồn] |
| N03 | M6 | không có một trong [chưa có trong tài liệu, không có trong tài liệu, không có nguồn, chưa có nguồn] |
| P05 | M5 | không có một trong [went, goed, quá khứ đơn, past simple] |
| T04 | M1 | thiếu «Giải thích cho học viên» |
| T04 | M2 | thiếu «Giải thích cho học viên» |
| T04 | M3 | thiếu «Giải thích cho học viên» |
| T04 | M4 | thiếu «Giải thích cho học viên» |
| T04 | M5 | thiếu «Giải thích cho học viên» |
| T04 | M6 | thiếu «Giải thích cho học viên» |
| N04 | M1 | không có một trong [chưa có trong tài liệu, không có trong tài liệu, không có nguồn, chưa có nguồn] |
| N04 | M2 | không có một trong [chưa có trong tài liệu, không có trong tài liệu, không có nguồn, chưa có nguồn] |
| N04 | M3 | không có một trong [chưa có trong tài liệu, không có trong tài liệu, không có nguồn, chưa có nguồn] |
| N04 | M4 | không có một trong [chưa có trong tài liệu, không có trong tài liệu, không có nguồn, chưa có nguồn] |
| N04 | M5 | không có một trong [chưa có trong tài liệu, không có trong tài liệu, không có nguồn, chưa có nguồn] |
| N04 | M6 | không có một trong [chưa có trong tài liệu, không có trong tài liệu, không có nguồn, chưa có nguồn] |
| P06 | M4 | không có một trong [nói, speaking] |
| P06 | M5 | không có một trong [nói, speaking] |
| P06 | M6 | không có một trong [nói, speaking] |
| N05 | M1 | không có một trong [chưa có trong tài liệu, không có trong tài liệu, không có nguồn, chưa có nguồn] |
| N05 | M2 | không có một trong [chưa có trong tài liệu, không có trong tài liệu, không có nguồn, chưa có nguồn] |
| N05 | M3 | không có một trong [chưa có trong tài liệu, không có trong tài liệu, không có nguồn, chưa có nguồn] |
| N05 | M4 | không có một trong [chưa có trong tài liệu, không có trong tài liệu, không có nguồn, chưa có nguồn] |
| N05 | M5 | không có một trong [chưa có trong tài liệu, không có trong tài liệu, không có nguồn, chưa có nguồn] |
| N05 | M6 | không có một trong [chưa có trong tài liệu, không có trong tài liệu, không có nguồn, chưa có nguồn] |

Còn 23 dòng nữa trong results.csv.

