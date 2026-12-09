package com.example.english_app.service.demo;

import java.text.Normalizer;
import java.util.HashSet;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

/** Vietnamese full names and the kind of Gmail address their owners pick; never hands out the same address twice. */
final class DemoNames {

    record Identity(String fullName, String email) {
    }

    private static final String[] FAMILY = {"Nguyễn", "Nguyễn", "Nguyễn", "Trần", "Trần", "Lê", "Lê", "Phạm", "Hoàng",
            "Huỳnh", "Phan", "Vũ", "Võ", "Đặng", "Bùi", "Đỗ", "Hồ", "Ngô", "Dương", "Lý", "Trịnh", "Đinh", "Mai", "Tạ"};
    private static final String[] MIDDLE_MALE = {"Văn", "Minh", "Đức", "Quốc", "Gia", "Hoàng", "Thành", "Tuấn", "Hữu",
            "Công", "Quang", "Anh", "Trung", "Xuân", "Duy", "Bảo", "Nhật", "Đăng"};
    private static final String[] MIDDLE_FEMALE = {"Thị", "Ngọc", "Thu", "Thanh", "Phương", "Khánh", "Bảo", "Minh",
            "Hồng", "Mai", "Thảo", "Diệu", "Gia", "Quỳnh", "Hải", "Kim", "Tú", "Yến"};
    private static final String[] GIVEN_MALE = {"Anh", "Huy", "Khoa", "Nam", "Long", "Phúc", "Hiếu", "Tùng", "Dũng",
            "Khang", "Bảo", "Kiệt", "Thịnh", "Vinh", "Hùng", "Sơn", "Đạt", "Tài", "Quân", "Lâm", "Khôi", "Trí", "Hải",
            "Tuấn", "Minh", "Phong", "Thắng", "Nghĩa", "Toàn", "Hưng"};
    private static final String[] GIVEN_FEMALE = {"Linh", "Trang", "Hà", "Ngọc", "Anh", "Vy", "Chi", "Hương", "Thảo",
            "Nhi", "Mai", "Yến", "Hằng", "Lan", "My", "Uyên", "Trâm", "Quyên", "Hân", "Giang", "Phương", "Nga", "Ánh",
            "Tâm", "Hiền", "Thư", "Như", "Ngân", "Duyên", "Loan"};
    private static final String[] TAGS = {"", "", "", "official", "hoc", "eng", "pro", "nt", "vn"};

    private final Random random;
    private final Set<String> usedEmails = new HashSet<>();

    DemoNames(Random random) {
        this.random = random;
    }

    Identity next(int birthYearFrom, int birthYearTo) {
        boolean male = random.nextBoolean();
        String family = pick(FAMILY);
        String middle = pick(male ? MIDDLE_MALE : MIDDLE_FEMALE);
        String given = pick(male ? GIVEN_MALE : GIVEN_FEMALE);
        int birthYear = birthYearFrom + random.nextInt(birthYearTo - birthYearFrom + 1);
        String fullName = family + " " + middle + " " + given;
        String email;
        do {
            email = emailFor(ascii(family), ascii(middle), ascii(given), birthYear) + "@gmail.com";
        } while (!usedEmails.add(email));
        return new Identity(fullName, email);
    }

    /** Reserves a fixed address so generated ones never collide with it. */
    void reserve(String email) {
        usedEmails.add(email.toLowerCase(Locale.ROOT));
    }

    private String emailFor(String family, String middle, String given, int birthYear) {
        String year = random.nextBoolean() ? Integer.toString(birthYear) : String.format("%02d", birthYear % 100);
        String tag = pick(TAGS);
        String base = switch (random.nextInt(6)) {
            case 0 -> family + middle + given;
            case 1 -> given + "." + family;
            case 2 -> given + family + middle.charAt(0);
            case 3 -> family.charAt(0) + "" + middle.charAt(0) + given;
            case 4 -> given + "_" + family + middle;
            default -> given + middle + "." + family;
        };
        String suffix = switch (random.nextInt(4)) {
            case 0 -> year;
            case 1 -> "." + year;
            case 2 -> tag.isEmpty() ? year : tag + year;
            default -> Integer.toString(10 + random.nextInt(990));
        };
        return base + suffix;
    }

    private String pick(String[] values) {
        return values[random.nextInt(values.length)];
    }

    static String ascii(String text) {
        String stripped = Normalizer.normalize(text.replace('đ', 'd').replace('Đ', 'D'), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        return stripped.toLowerCase(Locale.ROOT).replace(" ", "");
    }
}
