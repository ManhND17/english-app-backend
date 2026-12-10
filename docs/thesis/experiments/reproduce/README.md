# Tái lập thí nghiệm trên Windows

Để đọc lại kết quả đã đo, bắt đầu ở [báo cáo tổng hợp](../00-summary.md). Tệp CSV dùng dấu chấm thập phân; báo cáo dùng dấu phẩy. Các hạt giống, tham số và đầu ra chi tiết nằm trong mã và thư mục dữ liệu.

## Kiểm tra bộ kết quả lưu sẵn

Từ thư mục `experiments`, chạy `python -B reproduce/verify.py .`. Lệnh kiểm tra số hàng, cặp ghép, các nhãn trống dành cho người chấm, tệp PNG, liên kết nội bộ và SHA-256. [Bảng dấu vân tay](../raw/sha256-manifest.csv) bao gồm báo cáo, hình, dữ liệu và chương trình tái lập. Bản sao chuyển sang máy khác vẫn kiểm tra được mà không cần tải mô hình. Liên kết mã nguồn ở ba kho được kiểm tra khi các kho có mặt cùng cấp.

## Môi trường

Đợt đo dùng Windows x64, Intel Core i7-8850H, Java 21, Maven 3.9.11, Python 3.12, PostgreSQL 16.14 có pgvector 0.8.3. Dùng Windows PowerShell với System.Speech và hai giọng tiếng Anh Microsoft David Desktop, Microsoft Zira Desktop. Để tái lập nguyên phép ASR, cũng có thể dùng 24 WAV đã lưu. Thông tin phiên bản Python và các thư viện cụ thể nằm trong [môi trường thực thi](../raw/environment.json). Cần Git, bản mã nguồn Backend ở commit đã ghi, quyền tạo cụm PostgreSQL mới, cùng các cổng loopback 58943–58946 đang trống.

Trong môi trường Python riêng, có thể cài các bản tham chiếu bằng lệnh dưới đây. Bản CPU của PyTorch là đủ. Máy phải có dung lượng cho mô hình công khai, thư viện, bản sao mã nguồn và bộ nhớ đệm Maven.

```powershell
python -m pip install numpy==1.26.4 pandas==2.2.3 scipy==1.15.3 matplotlib==3.10.6 torch==2.8.0 transformers==4.51.3 sentence-transformers==4.1.0 huggingface-hub==0.31.1 soundfile==0.14.0 requests==2.32.3 "psycopg[binary]==3.3.4" pillow
```

| Thành phần | Bản cố định | Cách sử dụng |
|---|---|---|
| Qwen/Qwen2.5-0.5B-Instruct-GGUF | 9217f5db79a29953eb74d5343926648285ec7e67, Q4_K_M | llama.cpp b5046 AVX2, seed 71. Kiểm SHA-256 trước khi giải nén. |
| sentence-transformers/paraphrase-multilingual-MiniLM-L12-v2 | 86741b4e3f5cb7765a600d3a3d55a0f6a6cb443d | Biểu diễn văn bản đa ngôn ngữ trên CPU, chuẩn hóa rồi đệm số 0. |
| openai/whisper-tiny.en | 87c7102498dcde7456f24cfd30239ca606ed9063 | Nhận dạng tiếng Anh sạch và có nhiễu bằng trọng số cục bộ. |

## Chạy từ đầu

Dưới đây là ví dụ dùng các đường dẫn trên máy thử. Thay đường dẫn công cụ nếu cần. Chọn một thư mục đầu ra **mới**, nằm ngoài kho Backend. Thời gian chạy phần sinh ngôn ngữ phụ thuộc CPU và tải đồng thời.

```powershell
python -B reproduce/replay.py `
  --backend D:/Flutter_Projects/english-app-backend `
  --output D:/NexLingo-runs/ptit-01 `
  --jdk "C:/Program Files/Java/jdk-21" `
  --maven "C:/Program Files/Apache/Maven/apache-maven-3.9.11/bin/mvn.cmd" `
  --pgbin D:/AI_Service_runtime/mfa/Library/bin
```

1. Chương trình xuất commit Backend bằng `git archive` vào thư mục tạm, chỉ thêm các lớp thí nghiệm vào bản sao. Maven chạy các kiểm thử được chọn, sau đó chạy bộ thử thích ứng. Phần kiểm tra chất lượng mã của Maven được bỏ qua trong bản sao có mã thí nghiệm. Quy trình này không đại diện cho kết quả toàn bộ CI.
2. Cụm PostgreSQL chỉ nghe tại 127.0.0.1:58943, xác minh đúng thư mục dữ liệu. Áp dụng V137, V138 trên nền ba bảng định danh tối thiểu. Hai nguồn V90 và V96 cung cấp văn bản mẫu. Mã chuẩn của bộ đánh giá không được đưa vào quy trình xây kho. Mô hình chỉ nhận dữ liệu học viên giả lập của bộ câu hỏi.
3. Có thể tải từ Internet các trọng số công khai và phụ thuộc phần mềm. Suy luận RAG, nhận dạng và phản hồi nói chạy trên máy thử. Các mô hình trả lời dùng hai tiến trình riêng, cổng 58944 và 58946. Cổng 58945 chuyển đổi giao diện của mô hình cục bộ. Không cần khóa API thương mại.
4. Bộ chạy riêng ghi từng kết quả gia sư vào nhật ký và giữ cơ chế xác minh của Backend. Nếu dừng sau khi đã ghi các ca hoàn chỉnh, dùng lại đúng cụm thử và đúng các máy chủ cục bộ, đặt `BENCH_JDK` rồi chạy `python -B reproduce/run_rag.py <thu-muc-tree> <thu-muc-raw/rag> <mvn.cmd>`. Chương trình đọc khóa (mã câu, biến thể) và chỉ thực hiện các tổ hợp còn thiếu. Một dòng JSON hỏng cần đối chiếu bản sao trước khi phục hồi.
5. Bộ chạy sinh báo cáo, hình, mẫu chấm và dấu vân tay rồi dừng các tiến trình nó đã khởi động. Thư mục tạm được giữ để có thể kiểm tra nhật ký. Bản đo gốc có một lần chạy gia sư bị gián đoạn trước khi xuất tệp tổng hợp. Số liệu đưa vào báo cáo lấy từ đợt có nhật ký theo từng tổ hợp. Thời gian đợt gốc có lúc trùng với tác vụ khác. Trình tái lập xếp tuần tự các khối công việc để giảm cạnh tranh tài nguyên.

## Dựng lại bảng và hình từ bản sao dữ liệu

Trong lần chạy lưu trữ, Maven báo hoàn tất bộ đánh giá gia sư lúc 08:54:44 ngày 03/12/2026 (UTC+7), sau 38 phút 36 giây. Trường `startedAt` do bộ xuất kết quả gốc gán khi ghi tệp cuối. Khi cần thời lượng đợt chạy, dùng [nhật ký Maven](../raw/logs/rag2.log). Nhật ký so sánh chạy lặp ban đầu báo lỗi vì đếm nhầm số tệp dự kiến. Đã đối chiếu lại đúng danh sách 11 bảng trên chính dữ liệu lần chạy lặp, lưu kết quả trong [bản kiểm tra](../raw/numeric-repeat.json).

Trong **bản sao** của gói, chạy tuần tự `python -B reproduce/render.py` và `python -B reproduce/handoff.py`. Hai lệnh ghi lại báo cáo và phiếu chấm trống; giữ riêng các phiếu người chấm đã điền. Với dữ liệu đủ, mỗi báo cáo được tính lại từ CSV/JSON. Thời gian xử lý trên phần cứng khác, kết quả suy luận số thực và phân vị độ trễ có thể khác giữa các lần chạy.

[Liên hệ mã nguồn ba kho](source-map.md) · [Các giới hạn và việc cần người thực hiện](../09-limitations-and-manual-tasks.md)
