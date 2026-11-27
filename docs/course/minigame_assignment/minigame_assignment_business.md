# Nghiệp vụ: Mini-game từ vựng và bài tập từ vựng

Tài liệu mô tả nghiệp vụ cho:
1. **Mini-game từ vựng** (người học tự chơi);
2. **Bài tập từ vựng** do giáo viên giao.

Ký hiệu trạng thái:
- **[Đã có]**: backend đang chạy đúng như mô tả.
- **[Mới]**: thiết kế đã chốt, **chưa làm**.

Bài tập phát âm và luyện nói không thay đổi nên không nằm trong tài liệu này.

---

## 1. Khái niệm

| Khái niệm | Ý nghĩa |
|---|---|
| **Topic (chủ đề)** | Nhóm từ vựng theo chủ đề, ví dụ "Food", gồm nhiều từ |
| **Loại game** | 4 cách hỏi một từ: **Ghép thẻ** (`MATCHING_FLASH`), **Nghe và chọn** (`LISTEN_CHOOSE`), **Xếp chữ** (`WORD_SCRAMBLE`), **Điền vào câu** (`FILL_CONTEXT`) |
| **Lượt chơi (round)** | **[Mới]** Một lần học **một từ** qua đủ 4 loại game. Mỗi từ có thể chơi nhiều lượt |
| **Câu** | Một phần trong lượt chơi: một loại game của từ đó |
| **XP** | Điểm thưởng cộng vào tài khoản khi trả lời đúng |
| **Streak** | Số ngày học liên tiếp |
| **Tiến độ từ** | Mức độ thuộc từ: Mới → Đang học → Đang ôn → Đã thuộc; kèm lịch ôn lại (thuật toán lặp lại ngắt quãng SM-2) |
| **Thời điểm giao bài** | **[Mới]** Mốc để tính lượt chơi cho bài tập từ vựng: lúc giáo viên tạo bài, hoặc lúc giáo viên đổi topic của bài |
| **Danh sách từ của bài** | **[Mới]** Các từ đang xuất bản của topic, chốt tại thời điểm giao bài; khi làm bài thì bỏ qua các từ đang bị ẩn |

---

## 2. Mini-game từ vựng (người học tự chơi)

### 2.1 Luồng chơi [Mới]

1. **Chọn topic:** người học chọn một topic.
2. **Xem danh sách từ của topic:**
   - mỗi từ hiện trạng thái: **Chưa chơi**, **Đang dở**, **Đã hoàn thành**, kèm điểm lượt gần nhất;
   - đầu màn hình có tiến độ topic: đã hoàn thành bao nhiêu từ, đã thuộc bao nhiêu từ;
   - nếu topic đang nằm trong bài tập chưa nộp, hiện thêm dòng nhắc cho từng bài, ví dụ "Topic này có trong bài *Unit 3* · đã tính 2/10 từ → Mở bài tập". Trạng thái từ ở màn này **không** xét theo thời điểm giao bài (xem mục 3.2).
3. **Chọn một từ** → bắt đầu một lượt chơi cho từ đó. Nếu từ đang có lượt **dở dang** thì **chơi tiếp** lượt đó, không tạo lượt mới.
4. **Chơi 4 câu** theo thứ tự từ dễ đến khó: Ghép thẻ → Nghe và chọn → Xếp chữ → Điền vào câu.
   - **Hệ thống tạo sẵn 4 câu** khi bắt đầu lượt (cách tạo ở mục 2.3). Chơi tiếp lượt dở dang thì thấy lại đúng các câu cũ.
   - App chỉ hiển thị câu và gửi **câu trả lời** của người học; **hệ thống chấm** đúng/sai (mục 2.3).
   - **Mỗi câu trả lời xong thì gửi ngay.** Người học thấy đúng/sai, đáp án đúng và "+XP" liền.
   - Trả lời sai thì **không làm lại câu đó trong lượt**; muốn cải thiện thì chơi lượt mới.
5. **Hết 4 câu** → nộp kết thúc lượt. Hệ thống trả về:
   - **kết quả lượt:** 4 câu đúng/sai, điểm lượt, tổng XP của lượt;
   - **trạng thái mới của từ** và ngày ôn lại tiếp theo;
   - **thống kê topic** sau lượt này: số từ đã hoàn thành / tổng số từ, số từ đã thuộc.
6. Người học quay lại danh sách từ để chơi từ khác.

### 2.2 Quy tắc

| Quy tắc | Nội dung |
|---|---|
| Đúng/sai | **Hệ thống chấm** dựa trên câu trả lời người học gửi; app không tự báo đúng/sai |
| Đáp án | Lưu ở hệ thống, **chỉ trả về sau khi người học đã trả lời** câu đó |
| Nộp trùng | Mỗi câu có mã riêng. Mất mạng gửi lại cùng mã thì **không bị tính hai lần** [Đã có] |
| Điểm lượt | Số câu đúng / 4 × 100, ví dụ 3/4 đúng = 75 điểm |
| Lượt hoàn thành | Đủ 4 câu và đã nộp kết thúc. Đúng hay sai đều tính là hoàn thành |
| Lượt dở dang | Chưa đủ 4 câu hoặc chưa nộp kết thúc. XP của các câu đã chơi **vẫn được giữ** |
| Câu không hợp lệ | Chỉ được trả lời **câu hiện tại** của lượt; trả lời câu khác hoặc câu đã có kết quả thì bị từ chối |

### 2.3 Tạo câu hỏi và chấm từng loại game [Mới]

| Loại game | Hệ thống tạo câu | Người học trả lời | Chấm đúng khi |
|---|---|---|---|
| **Ghép thẻ** | Hiện từ (kèm ảnh nếu có) và **4 nghĩa tiếng Việt**: nghĩa đúng + 3 nghĩa của từ khác, xáo thứ tự | Chọn một nghĩa | Chọn đúng nghĩa của từ |
| **Nghe và chọn** | Phát audio của từ, hiện **4 từ** để chọn: từ đúng + 3 từ khác (ưu tiên từ có độ dài hoặc chữ đầu giống nhau) | Chọn một từ | Chọn đúng từ được phát |
| **Xếp chữ** | Hiện nghĩa tiếng Việt và **các chữ cái của từ đã xáo** (cụm từ thì xáo trong từng từ, giữ khoảng trắng; không để trùng thứ tự gốc) | Xếp lại thành từ | Khớp với từ |
| **Điền vào câu** | Lấy một **câu ví dụ có chứa từ**, khoét chữ đó (kể cả dạng biến đổi, ví dụ *travelled*) thành chỗ trống, kèm câu dịch | Gõ chữ còn thiếu | Khớp với **đúng chữ trong câu** (ví dụ *travelled*, không phải *travel*) |

- **So khớp chữ** (Xếp chữ, Điền vào câu): không phân biệt hoa thường, bỏ khoảng trắng thừa, coi dấu nháy `’` và `'` là một.
- **Lựa chọn gây nhiễu** lấy từ các từ khác đang xuất bản **trong cùng topic**; không đủ thì lấy thêm từ **cùng trình độ CEFR** ở topic khác. Không dùng nghĩa trùng với nghĩa đúng.
- **Điều kiện để một từ chơi được:** có nghĩa tiếng Việt, có audio, có ít nhất một câu ví dụ chứa từ; topic có ít nhất 4 từ đang xuất bản. Admin được cảnh báo khi xuất bản từ thiếu dữ liệu; bài tập chỉ chốt các từ chơi được của topic; topic có dưới 4 từ chơi được thì giáo viên không giao được.
- **Giới hạn:** không giấu được đáp án hoàn toàn (Xếp chữ phải hiện các chữ cái của từ). Mục tiêu là app **không tự báo "đúng"** được và thời gian trả lời **không khai khống** được.

### 2.4 XP và streak

| Nội dung | Quy tắc |
|---|---|
| XP mỗi câu đúng | Ghép thẻ 10, Nghe và chọn 10, Xếp chữ 15, Điền vào câu 20 [Đã có] |
| Thưởng tốc độ | Trả lời trong 3 giây được thêm 5 XP. **[Mới]** Thời gian tính **theo giờ hệ thống**, từ lúc hiện câu tới lúc nhận câu trả lời (cộng thêm khoảng 1 giây cho độ trễ mạng), không dùng thời gian app báo |
| Câu sai | 0 XP [Đã có] |
| Thời điểm cộng | **Ngay sau mỗi câu**, để người học thấy "+XP" tức thì [Đã có] |
| Tổng XP của lượt | Tổng XP của 4 câu, hiện ở màn kết quả lượt |
| Streak | Cập nhật khi có câu đầu tiên trong ngày: hôm qua có học thì +1, bỏ ngày thì quay về 1 [Đã có] |

### 2.5 Tiến độ từ và lịch ôn (SM-2)

Lịch ôn dùng thuật toán lặp lại ngắt quãng **SM-2**: từ nào nhớ tốt thì lâu mới phải ôn lại, từ nào hay quên thì ôn lại sớm.

**Khi nào cập nhật [Mới]**
- Cập nhật **một lần khi lượt hoàn thành**, dựa trên kết quả cả 4 câu. Hiện tại hệ thống cập nhật sau **từng câu**.
- Lượt dở dang **không** làm thay đổi lịch ôn.
- **Hoàn thành lượt không có nghĩa là đã thuộc từ**: hoàn thành chỉ là chơi đủ 4 câu; thuộc hay chưa do SM-2 quyết định.

**Đổi kết quả lượt thành mức nhớ [Mới]**

| Kết quả lượt | Mức nhớ (thang SM-2 0–5) | Ý nghĩa |
|---|---|---|
| Đúng 4/4 | **5** | Nhớ chắc |
| Đúng 3/4 | **4** | Nhớ, còn vấp một câu |
| Đúng 2/4 | **3** | Nhớ lơ mơ, vẫn tính là nhớ |
| Đúng 1/4 | **1** | Gần như quên |
| Đúng 0/4 | **0** | Quên hẳn |

**Tính lịch ôn [Đã có, giữ nguyên công thức]**

Mỗi từ của mỗi học viên lưu: **hệ số dễ** (bắt đầu 2,5), **số lần nhớ liên tiếp**, **khoảng cách ôn** (ngày) và **ngày ôn tiếp theo**.

| Mức nhớ | Khoảng cách tới lần ôn tiếp theo | Số lần nhớ liên tiếp |
|---|---|---|
| Từ 3 trở lên | Lần nhớ thứ 1: **1 ngày**; thứ 2: **6 ngày**; từ lần 3: **khoảng cách cũ × hệ số dễ** | +1 |
| Dưới 3 | Về lại **1 ngày** (học lại từ đầu) | Về 0 |

- Hệ số dễ được điều chỉnh sau mỗi lượt: mức nhớ 5 làm tăng, mức thấp làm giảm; **không bao giờ dưới 1,3**. Công thức SM-2 chuẩn: `hệ số mới = hệ số cũ + 0,1 − (5 − mức) × (0,08 + (5 − mức) × 0,02)`.
- Ngày ôn tiếp theo = ngày hoàn thành lượt + khoảng cách. Từ **đến hạn ôn** (ngày ôn ≤ hôm nay) hiện trong danh sách **"Ôn tập hôm nay"**.

**Trạng thái từ**

| Trạng thái | Khi nào |
|---|---|
| **Mới** | Chưa có lượt hoàn thành nào |
| **Đang học** | Lượt gần nhất đạt mức **dưới 3** (quên hoặc gần quên), phải học lại từ đầu |
| **Đang ôn** | Lượt gần nhất đạt mức 3 trở lên, nhưng chưa đủ điều kiện "Đã thuộc" |
| **Đã thuộc** | Nhớ **3 lần liên tiếp trở lên** và lượt gần nhất đạt mức **4 hoặc 5** |

Từ "Đã thuộc" vẫn có lịch ôn; nếu sau đó chơi đạt mức dưới 3 thì quay về "Đang học".

> **[Mới] Sửa quy tắc trạng thái:** hiện tại chỉ mức 0 mới đưa từ về "Đang học"; mức 1 giữ nguyên trạng thái cũ (từ "Đã thuộc" chơi đúng 1/4 vẫn là "Đã thuộc", từ "Mới" vẫn là "Mới"). Sau khi sửa, **mọi mức dưới 3** đều về "Đang học".

**Ví dụ:** từ "luggage", hệ số dễ ban đầu 2,5.

| Lượt | Kết quả | Mức nhớ | Khoảng cách | Hệ số dễ | Trạng thái |
|---|---|---|---|---|---|
| 1 (ngày 1) | 3/4 | 4 | 1 ngày | 2,50 | Đang ôn |
| 2 (ngày 2) | 4/4 | 5 | 6 ngày | 2,60 | Đang ôn |
| 3 (ngày 8) | 4/4 | 5 | 16 ngày (6 × 2,6) | 2,70 | **Đã thuộc** |
| 4 (ngày 24) | 1/4 | 1 | 1 ngày | 2,16 | **Đang học** |

**Ôn bằng Flashcard [Đã có]:** học viên tự đánh giá (Quên / Khó / Tạm / Tốt / Dễ = mức 0 / 1 / 3 / 4 / 5) và dùng **cùng công thức** trên. Mini-game và Flashcard cùng cập nhật một lịch ôn của từ.

### 2.6 Lịch sử [Mới]

| Màn hình | Hiển thị |
|---|---|
| **Lịch sử của một từ** | Các lượt đã chơi của từ đó, mới nhất trước: ngày chơi, kết quả 4 câu, điểm, XP |
| **Lịch sử của topic** | Tổng hợp cả topic: số từ đã hoàn thành / tổng, số từ đã thuộc, điểm trung bình, tổng XP, các từ hay sai; và danh sách lượt chơi gần đây trong topic |
| **Chi tiết một lượt** | Từng câu: loại game, đúng/sai, XP, thời gian trả lời |

Mỗi lượt chơi là **một mục lịch sử**, không tách thành từng câu như hiện tại.

---

## 3. Bài tập từ vựng do giáo viên giao

### 3.1 Quy tắc chung của bài tập [Đã có]

| Nội dung | Quy tắc |
|---|---|
| Ai giao | Giáo viên phụ trách khóa học |
| Thông tin bài | Tiêu đề, mô tả, **loại bài** (từ vựng / phát âm / luyện nói), **nội dung** của bài, hạn nộp (không bắt buộc) |
| Thông báo | Khi giao bài, mọi học viên đang học khóa học nhận thông báo "Giáo viên vừa giao bài tập" (học viên có gói không còn phù hợp với khóa học thì không nhận) |
| Sửa / xoá bài | Được, nhưng **khi đã có bài nộp** thì không đổi được nội dung bài và không xoá được |
| Trạng thái bài nộp | Nộp trước hạn: **Đã nộp**; quá hạn: **Nộp muộn**; giáo viên chấm xong: **Đã chấm** |
| Nộp lại | Được nộp lại (thay kết quả cũ) cho tới khi giáo viên chấm; đã chấm thì không nộp lại được |
| Thông báo khi nộp | Giáo viên nhận thông báo có bài nộp (ghi rõ nếu nộp muộn) |
| Chấm bài | Giáo viên xem kết quả gốc của bài làm, **tự nhập điểm và nhận xét**. Học viên nhận thông báo "đã có điểm". Hệ thống **không tự cho điểm** |
| Quyền | Học viên chỉ nộp được kết quả **của chính mình**, khi đang học khóa học đó |

### 3.2 Bài tập từ vựng [Mới]

**Giao bài**
- Giáo viên chọn **một topic**.
- Hệ thống **chốt danh sách từ lúc giao bài**: các từ đang xuất bản của topic tại thời điểm đó.
- Khi học viên làm bài, danh sách từ của bài = **các từ đã chốt lúc giao, trừ những từ hiện đang bị ẩn**:
  - Admin **thêm từ** vào topic sau khi giao → **không** thêm vào bài, để khối lượng bài không tăng bất ngờ.
  - Admin **ẩn từ** → từ đó tạm rời khỏi bài, vì học viên không còn thấy để làm. Admin hiện lại thì từ quay lại bài.

**Học viên làm bài**
1. Mở bài tập → thấy danh sách từ của bài, trạng thái từng từ, và tiến độ "**X/Y từ · còn Z từ cần làm**", với Y là số từ của bài lúc đó (từ đã chốt lúc giao, trừ từ đang bị ẩn). Có nút **"Chơi từ tiếp theo"** mở thẳng từ cần làm kế tiếp.
2. Chơi từng từ theo luồng mini-game ở mục 2. Không cần màn chơi riêng: chơi từ ở bài tập hay tự chơi đều là cùng một lượt chơi.
3. Một từ được tính **đã hoàn thành cho bài** khi có **ít nhất một lượt hoàn thành sau thời điểm giao bài**. Xét theo **lúc hoàn thành** lượt: lượt bắt đầu trước nhưng xong sau khi giao vẫn được tính. Lượt hoàn thành trước khi giao bài không được tính.

   Trạng thái từng từ trong màn bài tập:

   | Trạng thái | Khi nào |
   |---|---|
   | **Đã hoàn thành** | Có lượt hoàn thành sau thời điểm giao bài |
   | **Đang dở** | Có lượt chưa xong (xong sau thời điểm giao thì được tính) |
   | **Cần chơi lại** | Chỉ có lượt hoàn thành **trước** thời điểm giao bài; hiện kèm điểm lần trước để tham khảo |
   | **Chưa chơi** | Chưa có lượt nào |

   Danh sách xếp từ cần làm lên trước: Đang dở → Cần chơi lại → Chưa chơi → Đã hoàn thành. Nếu có từ "Cần chơi lại", đầu màn hình ghi rõ: "N từ bạn đã chơi trước ngày giao bài (dd/mm) cần chơi lại để tính cho bài này."

   **Thời điểm giao bài** là lúc giáo viên tạo bài; nếu giáo viên đổi topic của bài (khi chưa có bài nộp) thì tính lại từ lúc đổi, và danh sách từ được **chốt lại** theo topic mới.
4. **Chỉ được nộp khi đã hoàn thành tất cả các từ của bài.** Hệ thống kiểm tra lại danh sách này ngay lúc nộp. Chưa đủ thì nút nộp bị khoá; nếu vẫn gửi (ví dụ admin vừa hiện lại một từ chưa chơi), hệ thống từ chối và trả danh sách từ còn thiếu.
5. Khi nộp, hệ thống tự tổng hợp và lưu **bản chụp kết quả** tại thời điểm nộp:
   - toàn bài: số từ, điểm trung bình, tổng thời gian chơi;
   - từng từ: điểm **lượt gần nhất**, số lần đã chơi, loại game nào sai.

   Học viên chơi thêm sau khi nộp **không làm thay đổi** bài đã nộp, trừ khi nộp lại.

**Ai tính trạng thái**
- **Hệ thống tính toàn bộ** mỗi lần học viên mở màn: trạng thái từng từ, tiến độ X/Y, thứ tự danh sách, từ tiếp theo, được nộp hay chưa. App chỉ hiển thị.
- Trạng thái **không lưu sẵn** mà tính từ các lượt chơi đã ghi nhận, nên mọi thay đổi (chơi xong một từ, giáo viên giao hoặc đổi topic, admin ẩn hoặc hiện lại từ) tự có hiệu lực ở lần mở màn kế tiếp. Chỉ hai thứ được lưu cố định: **danh sách từ chốt lúc giao** và **bản chụp kết quả lúc nộp**.

**Giáo viên**
- Xem bản chụp khi chấm; điểm trung bình chỉ để tham khảo, giáo viên tự cho điểm cuối.
- Xem được **tiến độ của học viên chưa nộp** (đang làm X/Y từ) để nhắc nhở.

**Trường hợp đặc biệt**
- **Hai bài cùng một topic:** học viên chơi một lần, lượt đó được tính cho **mọi bài có thời điểm giao trước lúc hoàn thành lượt**. Mỗi bài xét theo thời điểm giao và danh sách từ của riêng bài đó, nên cùng một từ có thể "Đã hoàn thành" ở bài này nhưng "Cần chơi lại" ở bài kia.
- **Topic thay đổi sau khi đã nộp:** không ảnh hưởng bài đã nộp hay đã chấm, vì bản chụp kết quả đã lưu đúng các từ lúc nộp. Nếu học viên **nộp lại** (khi chưa chấm), danh sách từ được tính lại lúc nộp lại (từ đã chốt, trừ từ đang bị ẩn).
- **Admin thêm từ vào topic sau khi giao:** bài không đổi. Học viên vẫn tự chơi được từ mới ở màn topic, nhưng từ đó không tính vào X/Y của bài.
- **Từ đã hoàn thành bị admin ẩn:** không còn tính vào X/Y; nếu admin hiện lại thì lượt chơi cũ (sau thời điểm giao bài) vẫn được tính, không phải chơi lại.
- **Topic bị tắt, hoặc mọi từ đã chốt đều đang bị ẩn:** bài hiện "Nội dung bài tập tạm thời không khả dụng" và không nộp được cho tới khi có lại từ.
- **Bài nộp từ vựng cũ** (nộp theo cách cũ: một lượt chơi theo topic) vẫn xem và chấm được bình thường. Nếu chưa được chấm mà học viên nộp lại thì nộp theo cách mới.

---

## 4. Thay đổi so với hiện tại (mini-game và bài từ vựng)

| Hiện tại | Sau khi làm |
|---|---|
| Lượt chơi theo **topic**, chỉ **một loại game**, số câu tuỳ ý; có thể chơi lẻ từng câu không cần lượt | Lượt chơi theo **một từ**, đủ **4 loại game**; **bỏ** cách chơi cũ (lượt theo topic, chơi lẻ từng câu) |
| Tiến độ từ cập nhật **sau mỗi câu** (đúng = mức 4, sai = mức 0) | Cập nhật **một lần khi xong lượt**, mức nhớ theo số câu đúng trong 4 câu (mục 2.5) |
| Câu trả lời **không lưu** đó là từ nào | Lưu từ, loại game, đúng/sai cho mỗi câu |
| Lịch sử: mỗi câu một mục | Lịch sử theo lượt, theo từ và theo topic |
| Bài từ vựng nộp bằng **một lượt chơi** theo topic | Nộp khi **xong tất cả từ** của bài; hệ thống tự chụp kết quả |
| Bài từ vựng không có danh sách từ | Danh sách từ **chốt lúc giao**, bỏ qua từ đang bị ẩn |
| Không phân biệt lượt chơi trước hay sau khi giao bài | Chỉ tính lượt **hoàn thành sau thời điểm giao**; từ chỉ chơi trước đó hiện **"Cần chơi lại"** |
| Học viên phải tự tạo lượt đúng topic và tự nộp mã lượt | Học viên chỉ cần chơi các từ trong bài và bấm nộp |
| **App tự chấm** và gửi đúng/sai; app tự tạo câu hỏi | **Hệ thống tạo câu hỏi và chấm**; app gửi câu trả lời |
| Thời gian trả lời **do app báo** (dùng cho thưởng tốc độ) | Tính theo **giờ hệ thống** |

---

## 5. Câu hỏi còn mở

| # | Câu hỏi | Đề xuất mặc định |
|---|---|---|
| 1 | Topic rất nhiều từ (trên 50) có cho giáo viên chọn một phần topic không? | Chưa làm; xem lại khi có topic lớn. Bài đã có danh sách từ chốt lúc giao nên mở rộng dễ: chỉ cần cho giáo viên bỏ chọn bớt từ |
| 2 | Có thưởng XP khi hoàn thành lượt hoặc đúng cả 4 câu không? | Chưa; giữ XP theo từng câu như hiện tại |

> **Đã chốt:** bỏ hẳn cách chơi cũ (lượt theo topic, app tự chấm, chơi lẻ từng câu). App mobile mới phát hành cùng lúc với backend; app bản cũ không còn chơi mini-game được. Lượt chơi và bài nộp cũ vẫn được giữ để xem lại.
