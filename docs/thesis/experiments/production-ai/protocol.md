# Điều kiện tái lập và dự toán

## Dữ liệu và quy trình

Bộ đo chỉ dùng Backend. [Chương trình điều phối](run.py) xuất bản mã nguồn tại HEAD vào thư mục tạm, khởi tạo PostgreSQL trên địa chỉ vòng lặp với cổng động và mật khẩu dùng một lần, đối chiếu thư mục dữ liệu rồi mới áp dụng V137 và V138. Chương trình không khởi động ứng dụng, tác vụ nền hay kết nối tới cơ sở dữ liệu của hệ thống. Bản sao tạm và cụm thử được dọn sau mỗi lượt. Mỗi thư mục trong `runs/` dùng thời gian UTC. Nhật ký chỉ giữ các dòng đã lọc để tránh ghi khóa và nội dung lỗi nhạy cảm.

1. [Bộ đo Java](ProviderPilotTest.java) dùng [EvalEnvironment](../../../../src/test/java/com/example/english_app/service/tutor/eval/EvalEnvironment.java), đọc giá trị thay thế từ [application.yaml](../../../../src/main/resources/application.yaml) và khởi tạo trực tiếp các dịch vụ. Cờ bật tính năng Tutor được ghi lại. Phép đo gọi lớp dịch vụ, không xác minh khả năng truy cập từ ứng dụng đã triển khai.
2. [Bộ câu hỏi](../../../ai_tutor/eval/dataset-v1.json) và [bộ an toàn](../../../ai_tutor/eval/security-v1.json) có 19 câu hiệu chỉnh và 57 câu kiểm thử. Pilot dùng G03 thuộc tập hiệu chỉnh, có hai nguồn chuẩn, cùng 40 đoạn đầu theo thứ tự xuất từ V90 và V96. Lượt chính dùng toàn bộ 1.148 đoạn đã đối chiếu nội dung với [kho lưu](../raw/corpus.jsonl). Chỉ lấy hàm đọc dữ liệu từ [chương trình cũ](../reproduce/local_rag.py). Vector phải do [EmbeddingClient](../../../../src/main/java/com/example/english_app/service/tutor/EmbeddingClient.java) tạo mới. Không sử dụng vector hoặc văn bản sinh bởi mô hình cục bộ.
3. [TutorEvalRunner](../../../../src/test/java/com/example/english_app/service/tutor/eval/TutorEvalRunner.java) dùng tài khoản giả định không tham gia lớp. [Sáu biến thể](../../../../src/test/java/com/example/english_app/service/tutor/eval/EvalVariant.java) lần lượt dùng mô hình sinh độc lập, thêm truy xuất vector, thêm từ khóa, thêm trình độ và hồ sơ, thêm quan hệ ngữ pháp, rồi ghép ngữ cảnh câu hỏi nối tiếp. M1–M3 loại sáu câu cá nhân hóa trong tập kiểm thử. Mỗi biến thể chạy một lần trên mỗi câu phù hợp. Không dùng tập kiểm thử để điều chỉnh tham số.
4. [Mẫu âm thanh](../raw/audio/references.csv) gồm hai giọng tổng hợp David và Zira. Tái tạo theo [quy trình gốc](../reproduce/asr.py) tại 16 kHz với nhiễu Gauss, SNR mục tiêu 5 dB, hạt giống 71 cộng chỉ số dòng từ 0. Xuất WAV PCM 16 bit đơn kênh. Pilot dùng David-1 sạch và có nhiễu. [SpeakingTranscriber](../../../../src/main/java/com/example/english_app/service/speaking/SpeakingTranscriber.java) có thể chuyển sang dịch vụ dự phòng. Ghi nhà cung cấp đầu tiên và cờ dự phòng riêng. [AzureAudioAnalysisService](../../../../src/main/java/com/example/english_app/service/audio/AzureAudioAnalysisService.java) được kiểm tra bằng câu đọc có văn bản tham chiếu. Điểm máy trên câu tổng hợp không xác nhận độ chính xác ở cấp âm vị của người học.
5. Từ [12 tình huống có sẵn](../raw/speaking-feedback.json), chỉ lấy đầu vào và nhãn chuẩn. Pilot dùng trường hợp 2 và 8, gồm một câu lệch mục tiêu và một câu đúng mục tiêu nhưng sai ngữ pháp. [SpeakingAiClient](../../../../src/main/java/com/example/english_app/service/speaking/SpeakingAiClient.java) nhận một lượt học viên A2 đã hoàn tất. Ba phép gọi độc lập gồm trả lời hội thoại, đánh giá mục tiêu và sửa lỗi. Chưa đo hội thoại dài, tổng hợp giọng nói hay tác động học tập. Khi chạy đủ, các ca lời nói pilot được đo lại trong bộ cố định, không dùng để tinh chỉnh.
6. Các tệp đầu vào và WAV đã chuyển đổi có mã SHA-256. Tệp JSONL lưu kết quả trả về ở lớp dịch vụ sau xử lý, kèm trạng thái và nhóm ngoại lệ. Không lưu khóa, tiêu đề HTTP hay toàn bộ nội dung lỗi của dịch vụ.

## Chỉ số

- Theo [EvalMetrics](../../../../src/test/java/com/example/english_app/service/tutor/eval/EvalMetrics.java), Recall@5 của từng câu bằng số nguồn chuẩn xuất hiện trong năm vị trí đầu chia tổng số nguồn chuẩn. Lấy trung bình trên câu có nhãn và chỉ mục hợp lệ của M2–M6. Ghi riêng số lần phải dùng từ khóa khi lỗi tạo vector. Độ đúng trích dẫn là tỷ lệ trích dẫn khớp loại và khóa nguồn chuẩn trong tổng trích dẫn đã qua kiểm tra trên câu có nhãn. Không có trích dẫn thì tỷ lệ không xác định. Khớp mã nguồn chưa xác nhận nguồn chứng minh được phát biểu.
- Tỷ lệ hợp lệ tính trên các lượt đã thực thi có cấu hình, sau khi loại lượt bị chặn và lượt bỏ qua theo thiết kế. Tutor và hội thoại cần nội dung khác rỗng, nhận dạng cần bản chép lời, phát âm cần trạng thái SCORED kèm điểm. Mục tiêu và phản hồi phải qua kiểm tra của Backend. Tỷ lệ lỗi ở cấp tác vụ gồm ngoại lệ và đầu ra không hợp lệ. P50 và P95 lấy hạng làm tròn lên trên thời gian toàn tác vụ, gồm lỗi và các lần thử lại nội bộ. Đây không phải thống kê từng gói HTTP.
- WER bằng tổng khoảng cách chỉnh sửa từ chia tổng số từ tham chiếu trên các bản chép lời hợp lệ, tách theo điều kiện âm thanh. Chuẩn hóa chữ thường và giữ dấu nháy giữa các chữ cái tiếng Anh. Báo cáo số lượt thất bại riêng. Độ chính xác mục tiêu so sánh trường achieved với nhãn nhị phân trên câu trả lời hợp lệ. Chất lượng giải thích và tính phù hợp hội thoại cần người chấm độc lập.

## Dự toán theo cấu hình mặc định

| Hạng mục | Giả định tính phí bằng USD | Pilot | Lượt chính |
|---|---|---:|---:|
| GPT-4.1 mini | 3.000 token vào và 600 token ra mỗi lượt, giá 0,40 và 1,60 trên một triệu token theo [OpenAI](https://developers.openai.com/api/docs/models/gpt-4.1-mini) | 6 lượt | 324 lượt |
| text-embedding-3-small | 0,02 trên một triệu token theo [OpenAI](https://developers.openai.com/api/docs/models/text-embedding-3-small), gồm kho và truy vấn | 5.000 token | 150.000 token |
| Gemini 3.5 Flash | 1.000 token vào và 600 token ra gồm suy luận mỗi lượt, tham chiếu mức 1,50 và 9,00 trên một triệu token của [Google Cloud](https://cloud.google.com/model-garden/pricing) | 6 lượt | 36 lượt |
| Azure Speech | Hai phép xử lý mỗi tệp, mức S1 Speech To Text tại Japan East 1 USD/giờ theo [bảng giá công khai](https://prices.azure.com/api/retail/prices?$filter=armRegionName%20eq%20%27japaneast%27%20and%20meterName%20eq%20%27S1%20Speech%20To%20Text%27). [Microsoft](https://learn.microsoft.com/en-us/azure/ai-services/speech-service/pronunciation-assessment-tool) tính mức cơ bản cho phát âm theo nhận dạng lời nói | 2 × 5,098 giây | 2 × 125,437 giây |
| **Tổng dự kiến** | **Hai phạm vi tính độc lập** | **0,057 USD** | **1,021 USD** |

Số token là giả định lập ngân sách. Thời lượng âm thanh được đo từ tệp. Giá Google Cloud chỉ làm mốc tham chiếu cho [Gemini Developer API](https://ai.google.dev/gemini-api/docs/pricing). Cần đối chiếu lại giá của tài khoản thực tế, nhất là khi dùng tên triển khai Azure OpenAI. Chưa tính hạn mức miễn phí, thử lại, nhận dạng dự phòng, phụ phí, thuế hay thay đổi mô hình. Dự toán không phải giới hạn chi phí được nhà cung cấp thực thi.

## Cách chạy từ thư mục gốc Backend

Dùng Python 3.12 với numpy, scipy, soundfile, psycopg và matplotlib, JDK 21, Maven có bộ nhớ đệm phụ thuộc ngoại tuyến và PostgreSQL 16 có pgvector. Có thể đặt BENCH_JDK, BENCH_MVN và BENCH_PG để trỏ tới JDK, tệp mvn.cmd và thư mục bin của PostgreSQL. Truyền riêng cấu hình AI qua môi trường hoặc tệp .env tại gốc Backend, mỗi dòng một cặp tên và giá trị. Không đưa khóa vào tài liệu.

```powershell
python -B docs/thesis/experiments/production-ai/run.py
python -B docs/thesis/experiments/production-ai/summarize.py <mã-thư-mục-lượt-chạy>
```

Chỉ sau khi kiểm tra pilot có phản hồi đúng nhà cung cấp, cập nhật dự toán và nhận phê duyệt mới chạy lại lệnh đầu với cờ `--full-approved`, sau đó tổng hợp theo mã lượt mới. Giữ nguyên mọi lần chạy trước.
