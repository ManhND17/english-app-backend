-- Plan descriptions shown on the plan picker: who each plan is for and what buying it gives.
-- Every benefit named here exists in the code (AiPlanLimits, custom scenario limits, course plan access).
-- updated_at is stored as Vietnam wall-clock time like the rest of the app.

UPDATE subscription_plans
SET description = 'Dành cho người mới muốn làm quen với ứng dụng, hoàn toàn miễn phí và không giới hạn thời gian. Bạn được học toàn bộ nội dung cơ bản: từ vựng theo chủ đề, flashcard ôn tập theo lịch nhắc thông minh, mini-game 4 dạng câu hỏi, luyện phát âm, bài kiểm tra đầu vào và lộ trình học cá nhân. Bạn có thể trải nghiệm luyện nói với AI 5 lượt mỗi ngày (mỗi lần bắt đầu phiên, gửi một câu nói hoặc tin nhắn, hay nhờ AI gợi ý kịch bản tính 1 lượt), tự tạo tối đa 3 kịch bản luyện nói với tối đa 10 lượt nói mỗi phiên, và tham gia các lớp loại Basic. Phù hợp để thử trước khi quyết định nâng cấp.',
    updated_at = timezone('Asia/Ho_Chi_Minh', now())
WHERE name = 'BASIC';

UPDATE subscription_plans
SET description = 'Dành cho người muốn luyện nói tiếng Anh mỗi ngày mà không lo hết lượt. Gói có hiệu lực 30 ngày và gồm toàn bộ quyền lợi của gói Basic. Bạn được luyện nói với AI không giới hạn: nói bao nhiêu tùy thích, AI phản hồi và chấm điểm phát âm, độ trôi chảy, ngữ điệu sau mỗi phiên. Bạn có thể tự tạo tới 20 kịch bản sát với nhu cầu của mình như phỏng vấn xin việc, họp với đối tác, du lịch hay giao tiếp hằng ngày, gấp gần 7 lần gói Basic, và mỗi phiên kéo dài tới 20 lượt nói (gấp đôi gói Basic) để hội thoại sâu và tự nhiên hơn. Bạn cũng được tham gia các lớp loại Basic và Premium. Phù hợp với người tự học, cần luyện nói nhiều để tự tin giao tiếp.',
    updated_at = timezone('Asia/Ho_Chi_Minh', now())
WHERE name = 'PREMIUM';

UPDATE subscription_plans
SET description = 'Dành cho người muốn có giáo viên đồng hành để học đúng hướng và tiến bộ nhanh hơn. Gói có hiệu lực 30 ngày, gồm toàn bộ quyền lợi của gói Premium: luyện nói với AI không giới hạn, 20 kịch bản tự tạo, 20 lượt nói mỗi phiên. Bạn được tham gia mọi lớp học, kể cả các lớp loại Pro Max chỉ dành riêng cho gói này. Trong lớp, giáo viên theo dõi tiến độ, chuỗi ngày học, trình độ từng kỹ năng và lộ trình của bạn, giao bài tập từ vựng, phát âm, luyện nói phù hợp với trình độ, chấm điểm và nhận xét chi tiết bằng chữ hoặc bằng giọng nói. Bạn biết rõ mình đang yếu ở đâu và cần luyện gì tiếp theo. Phù hợp với người cần kỷ luật học tập, ôn thi hoặc muốn được sửa lỗi trực tiếp.',
    updated_at = timezone('Asia/Ho_Chi_Minh', now())
WHERE name = 'PRO_MAX';
