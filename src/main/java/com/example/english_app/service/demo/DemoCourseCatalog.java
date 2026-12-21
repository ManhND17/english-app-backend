package com.example.english_app.service.demo;

import com.example.english_app.entity.enums.CefrLevel;
import com.example.english_app.entity.enums.PlanName;

import java.util.List;

/** The courses the demo teachers run; weeks are counted from the Monday of the current week. */
final class DemoCourseCatalog {

    record CourseSpec(String name, String shortDescription, String description, CefrLevel cefr, PlanName plan,
                      int startWeekOffset, int weeks, int maxStudents, boolean featured, boolean draft) {
    }

    record WeekTheme(String title, String goal) {
    }

    static final List<CourseSpec> COURSES = List.of(
            new CourseSpec("Tiếng Anh giao tiếp cơ bản A1",
                    "Làm quen tiếng Anh qua các tình huống hằng ngày.",
                    "Khóa học dành cho người mới bắt đầu: chào hỏi, giới thiệu bản thân, gia đình, mua sắm và hỏi đường. "
                            + "Mỗi tuần có từ vựng theo chủ đề, ngữ pháp nền tảng và bài đọc ngắn.",
                    CefrLevel.A1, PlanName.BASIC, -22, 8, 40, false, false),
            new CourseSpec("Ngữ pháp nền tảng A2",
                    "Hệ thống lại các thì và cấu trúc câu thường gặp.",
                    "Ôn tập có hệ thống các thì hiện tại, quá khứ, tương lai, so sánh và câu hỏi. "
                            + "Bài tập ngữ pháp được chấm tự động, giáo viên nhận xét hằng tuần.",
                    CefrLevel.A2, PlanName.BASIC, -18, 10, 45, false, false),
            new CourseSpec("Luyện đọc hiểu B1",
                    "Đọc nhanh, nắm ý chính và đoán nghĩa từ ngữ cảnh.",
                    "Luyện các dạng bài đọc hiểu trình độ B1: tìm ý chính, chi tiết, đúng/sai/không có thông tin. "
                            + "Kết hợp từ vựng học thuật cơ bản.",
                    CefrLevel.B1, PlanName.PREMIUM, -16, 8, 30, false, false),
            new CourseSpec("IELTS Foundation B1",
                    "Nền tảng bốn kỹ năng cho người chuẩn bị học IELTS.",
                    "Lộ trình 12 tuần xây nền đọc, nghe, ngữ pháp và phát âm, có buổi học trực tuyến hằng tuần "
                            + "với giáo viên để chữa bài và luyện nói.",
                    CefrLevel.B1, PlanName.PRO_MAX, -8, 12, 25, true, false),
            new CourseSpec("Tiếng Anh giao tiếp A2",
                    "Tự tin nói về bản thân, công việc và sở thích.",
                    "Mở rộng vốn từ và mẫu câu giao tiếp trình độ A2, luyện phát âm và đọc hiểu đoạn văn ngắn.",
                    CefrLevel.A2, PlanName.BASIC, -6, 10, 50, true, false),
            new CourseSpec("Từ vựng theo chủ đề A1",
                    "Học 300 từ thông dụng nhất theo chủ đề.",
                    "Mỗi tuần một nhóm chủ đề gần gũi, học từ qua trò chơi, ôn theo lịch lặp lại ngắt quãng "
                            + "và áp dụng vào bài đọc ngắn.",
                    CefrLevel.A1, PlanName.BASIC, -4, 8, 60, false, false),
            new CourseSpec("Ngữ pháp trung cấp B1",
                    "Câu điều kiện, bị động, mệnh đề quan hệ và câu tường thuật.",
                    "Khóa học tập trung vào các cấu trúc ngữ pháp trình độ B1, có bài tập ứng dụng và đọc hiểu.",
                    CefrLevel.B1, PlanName.PREMIUM, -5, 10, 35, false, false),
            new CourseSpec("Đọc hiểu nâng cao B2",
                    "Đọc báo, bài luận và văn bản học thuật.",
                    "Luyện đọc văn bản dài trình độ B2, phân tích lập luận và từ vựng học thuật, "
                            + "có buổi học trực tuyến chữa bài mỗi tuần.",
                    CefrLevel.B2, PlanName.PRO_MAX, -3, 8, 20, true, false),
            new CourseSpec("Tiếng Anh cho người mới bắt đầu",
                    "Bắt đầu lại từ bảng chữ cái và phát âm.",
                    "Dành cho người mất gốc: phát âm chuẩn, từ vựng cơ bản và mẫu câu đơn giản, học nhẹ nhàng mỗi ngày.",
                    CefrLevel.A1, PlanName.BASIC, 2, 8, 50, true, false),
            new CourseSpec("Luyện thi B2: đọc hiểu và ngữ pháp",
                    "Chuẩn bị cho kỳ thi chứng chỉ B2.",
                    "Ôn luyện ngữ pháp và đọc hiểu theo định dạng đề thi B2, làm đề mỗi tuần và nhận xét chi tiết.",
                    CefrLevel.B2, PlanName.PREMIUM, 3, 10, 30, false, false),
            new CourseSpec("Tiếng Anh thương mại B2",
                    "Email, họp và thuyết trình bằng tiếng Anh.",
                    "Khóa học dành cho người đi làm: viết email, tham gia cuộc họp, đàm phán và thuyết trình.",
                    CefrLevel.B2, PlanName.PRO_MAX, 9, 10, 20, false, true));

    static final List<WeekTheme> THEMES = List.of(
            new WeekTheme("Làm quen và giới thiệu", "Giới thiệu bản thân, hỏi thông tin cơ bản."),
            new WeekTheme("Gia đình và bạn bè", "Mô tả người thân, dùng tính từ chỉ tính cách."),
            new WeekTheme("Sinh hoạt hằng ngày", "Kể về thói quen bằng thì hiện tại đơn."),
            new WeekTheme("Ăn uống và nhà hàng", "Gọi món, hỏi giá, diễn đạt sở thích."),
            new WeekTheme("Mua sắm", "Hỏi giá, so sánh sản phẩm, dùng so sánh hơn."),
            new WeekTheme("Du lịch và phương tiện", "Hỏi đường, đặt vé, kể về chuyến đi."),
            new WeekTheme("Ôn tập giữa khóa", "Củng cố từ vựng và ngữ pháp các tuần trước."),
            new WeekTheme("Công việc và nghề nghiệp", "Nói về công việc, kế hoạch tương lai."),
            new WeekTheme("Sức khỏe và thể thao", "Mô tả triệu chứng, đưa ra lời khuyên với should."),
            new WeekTheme("Môi trường", "Đọc hiểu bài viết về môi trường, câu bị động."),
            new WeekTheme("Công nghệ", "Từ vựng công nghệ, câu điều kiện loại 1 và 2."),
            new WeekTheme("Tổng kết khóa học", "Ôn tập toàn bộ và làm bài kiểm tra cuối khóa."));

    static final List<String> GOOD_COMMENTS = List.of(
            "Em làm bài rất tốt, tiếp tục phát huy nhé!",
            "Bài làm chính xác, em nắm chắc kiến thức tuần này.",
            "Rất tốt. Lần sau em thử làm nhanh hơn một chút.",
            "Em tiến bộ rõ so với tuần trước, cô rất vui.",
            "Bài làm cẩn thận, đúng gần hết. Giỏi lắm!");
    static final List<String> AVERAGE_COMMENTS = List.of(
            "Em làm khá ổn, chú ý thêm các câu chọn thì động từ.",
            "Bài làm ổn, em nên đọc kỹ câu hỏi trước khi chọn đáp án.",
            "Em xem lại phần giải thích của các câu sai rồi làm lại vào cuối tuần nhé.",
            "Khá tốt. Em cần luyện thêm từ vựng của chủ đề này.");
    static final List<String> WEAK_COMMENTS = List.of(
            "Em còn nhầm nhiều ở phần ngữ pháp, xem lại bài giảng tuần này nhé.",
            "Bài làm chưa tốt, em nên dành thêm thời gian ôn từ vựng trước khi làm bài.",
            "Em đọc lại đoạn văn và gạch chân từ khóa, rồi làm lại bài này.",
            "Cô thấy em làm hơi vội. Buổi tới em hỏi cô những câu chưa hiểu nhé.");
    static final List<String> REQUEST_MESSAGES = List.of(
            "Em muốn đăng ký khóa học để cải thiện kỹ năng ạ.",
            "Em đang ôn thi, mong thầy cô duyệt giúp em.",
            "Em đã học xong trình độ trước, muốn học tiếp khóa này.",
            "Cho em tham gia khóa học với ạ.",
            "");
    static final List<String> REJECT_NOTES = List.of(
            "Khóa học đã đủ học viên, em đăng ký khóa sau nhé.",
            "Trình độ hiện tại của em chưa phù hợp, em nên học khóa thấp hơn trước.");

    static final List<String> EXTENSION_REASONS = List.of(
            "Tuần này em đi công tác, xin cô cho em nộp muộn vài ngày ạ.",
            "Em bị ốm mấy hôm nay, mong cô gia hạn giúp em.",
            "Em đang thi giữa kỳ ở trường, xin thêm thời gian làm bài ạ.",
            "Nhà em mất mạng mấy hôm, em xin nộp bù ạ.",
            "Em chưa hiểu phần này, xin thêm thời gian ôn lại trước khi làm.");
    static final List<String> STRONG_REVIEWS = List.of(
            "Em học rất đều, nộp bài đầy đủ và điểm cao. Tuần tới em thử luyện nói nhiều hơn để cân bằng kỹ năng.",
            "Tiến bộ rõ rệt, đặc biệt ở phần đọc hiểu. Cô mong em giữ nhịp học như hiện tại.",
            "Em nắm chắc kiến thức, tham gia buổi học trực tuyến tích cực. Rất tốt!");
    static final List<String> STEADY_REVIEWS = List.of(
            "Em học khá đều, điểm ổn định. Cần chú ý thêm ngữ pháp và đọc kỹ đề trước khi làm.",
            "Kết quả tương đối tốt. Em nên ôn lại từ vựng của chủ đề trước khi làm bài tuần sau.",
            "Em có cố gắng, một vài bài nộp muộn. Cô mong em sắp xếp thời gian hợp lý hơn.");
    static final List<String> WEAK_REVIEWS = List.of(
            "Em còn thiếu nhiều bài và điểm chưa cao. Buổi tới em ở lại sau giờ để cô chữa bài nhé.",
            "Em cần dành thêm thời gian cho khóa học, ưu tiên hoàn thành bài tập đúng hạn.",
            "Phần nghe và ngữ pháp còn yếu, em xem lại bài giảng và làm lại các bài sai.");
    static final List<String> REVIEW_SKILLS = List.of("VOCABULARY", "SPEAKING", "PRONUNCIATION", "READING",
            "LISTENING", "GRAMMAR");

    private DemoCourseCatalog() {
    }
}
