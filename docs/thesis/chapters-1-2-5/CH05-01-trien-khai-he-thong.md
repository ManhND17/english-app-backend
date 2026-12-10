# Chương 5 · Triển khai hệ thống

Phần này mô tả những gì có thể xác nhận từ workflow, Dockerfile, cấu hình và hướng dẫn phát hành trong ba repository. Đây là snapshot được đọc ngày 02/12/2026. Không có lệnh deploy, upload store, truy cập Azure/Play Console hay kiểm tra endpoint production nào được thực hiện trong đợt khảo sát. Vì vậy các workflow được xếp là CONFIRMED_CODE hoặc CONFIG_DEPENDENT, còn trạng thái đã triển khai thực tế là NOT_VERIFIED. [E-OPS-001, E-OPS-004, E-OPS-007]

## Kiến trúc và môi trường

| Thành phần | Bằng chứng cấu hình | Vai trò triển khai | Trạng thái |
|---|---|---|---|
| Backend Spring Boot | Spring Boot parent 3.5.15, Java 21; Dockerfile build bằng Maven 3.9.6/Eclipse Temurin 21 rồi chạy JRE 21 | JAR chạy theo cổng PORT, có thể dùng Azure Web App workflow | CONFIRMED_CODE, CONFIG_DEPENDENT |
| Cơ sở dữ liệu local | Compose dùng pgvector/pgvector:pg15, healthcheck PostgreSQL, volume postgres_data | Phát triển và kiểm thử cục bộ AI/vector | CONFIRMED_CODE, không phải production evidence |
| Redis local | Compose dùng redis:7-alpine, healthcheck ping, volume redis_data | Cache, khóa và realtime phụ thuộc Redis trong local stack | CONFIRMED_CODE |
| Backend CI | Pull request main, JDK 21, pgvector/pgvector:pg17, Maven verify | Unit, PostgreSQL integration và Checkstyle | CONFIRMED_CODE; chưa có log run ứng với revision khảo sát |
| Backend deploy | Push main hoặc workflow_dispatch, test thành công rồi package và azure/webapps-deploy@v3 | Deploy target app-name english-app-backend bằng publish profile secret | CONFIRMED_CODE, CONFIG_DEPENDENT; chưa xác nhận run thành công |
| Mobile CI | Push/PR main-dev, main-staging, main; Flutter từ .fvmrc, Java 17, code generation, format, analyze, test, profile APK | Kiểm tra source và smoke build development | CONFIRMED_CODE; không có log CI mới được gắn revision khảo sát |
| Mobile Closed Testing | main-staging sau CI push thành công cùng SHA, build signed production AAB, upload track đóng | Phân phối kiểm thử Google Play | CONFIRMED_CODE, CONFIG_DEPENDENT; upload/review chưa được xác nhận |
| Mobile Production Gate | workflow_dispatch trên main, xác thực CI cùng SHA | Preflight ghi summary; không build, đọc credential, upload hoặc phát hành công khai | CONFIRMED_CODE; production publishing đang tắt trong Phase 1 |
| Web Admin/Teacher | Vite 5.4.2, React 18.3.1, TypeScript 5.5.4; scripts build/lint; vercel.json rewrite về index.html | Build SPA, fallback route cho hosting dạng static | CONFIRMED_CODE; không tìm thấy workflow CI/CD trong repo Web |
| Kết nối Web–Backend | VITE_API_URL, mặc định local; dev proxy trỏ hostname Azure | API base URL được chọn khi build/runtime env | CONFIRMED_CODE; hostname không chứng minh health hoặc release |

Backend compose dùng PostgreSQL major 15 trong local, trong khi workflow CI/deploy tạo pgvector PostgreSQL 17. Đây là hai môi trường khác nhau cần được ghi khi tái hiện lỗi migration. Dockerfile còn giữ chú thích Render nhưng workflow deploy hiện dùng Azure Web App. Chú thích đó không phải bằng chứng có một deployment Render. [E-OPS-002, E-OPS-003, E-OPS-004, E-OPS-005]

## Luồng build và release đã kiểm chứng trong mã

### Backend

1. PR vào main kích hoạt CI. Runner cài Temurin JDK 21, khởi container pgvector trên cổng thử 55440, đợi pg_isready tối đa 30 lần rồi chạy mvn -B verify.
2. Push main hoặc workflow_dispatch kích hoạt deploy workflow. Job test lặp lại PostgreSQL/pgvector và Maven verify.
3. Chỉ khi job test thành công, job deploy chạy mvn -B clean package -DskipTests.
4. azure/webapps-deploy@v3 nhận target app english-app-backend, publish profile lấy từ GitHub secret và JAR trong target.

Các bước trên là workflow tĩnh. Không được ghi là deploy thành công khi chưa lưu run URL, commit SHA, job conclusion, artifact checksum và health response. [E-OPS-004, E-OPS-005]

### Mobile Android

1. Flutter CI chạy trên push/PR của ba nhánh. Nó dùng Flutter 3.44.2 từ .fvmrc, Java 17, pub get, build_runner, kiểm generated diff, dart format, flutter analyze, Rive native setup, flutter test và build profile APK development.
2. Closed Testing CD chỉ nhận push CI thành công trên main-staging của cùng repository và kiểm exact SHA hiện tại. Nó kiểm secret signing/config, checkout SHA đã xác nhận, build production flavor và upload AAB với status=draft vào track đóng. Cấu hình giữ bản phát hành ở draft, bước phát hành và cài đặt tester cần bằng chứng riêng.
3. Production Gate là workflow thủ công trên main. Nó bắt buộc run CI push thành công của exact SHA, sau đó chỉ ghi rõ rằng Phase 1 chưa build và chưa publish.

Production flavor dùng application ID app.nexlingo. Tên environment staging của GitHub không biến artifact thành package staging. Cấu hình signing và service account là secrets, không được sao chép vào luận văn. [E-OPS-006, E-OPS-007, E-OPS-008, E-OPS-009]

### Web Admin và Teacher

package.json chỉ khai báo dev, build, preview và lint. build chạy tsc -b rồi vite build. Vercel rewrite chuyển mọi path về index.html. Vite dev proxy dùng backend hostname Azure, còn src/lib/api.ts dùng VITE_API_URL hoặc fallback localhost. Không tìm thấy workflow GitHub Actions, script test, hay artifact build đã lưu trong repo Web. Do đó chỉ xác nhận được khả năng cấu hình build, không xác nhận được release hosting hoặc smoke test trên Azure. [E-OPS-010, E-OPS-011, E-OPS-012]

## Biến môi trường và dữ liệu nhạy cảm

| Tên/nguồn | Quan sát | Cách tái hiện an toàn |
|---|---|---|
| AZURE_WEBAPP_PUBLISH_PROFILE | Workflow tham chiếu GitHub secret, không chứa giá trị trong source | Chỉ kiểm tra tên secret trong môi trường repository, không in nội dung |
| ONBOARDING_TEST_JDBC_URL | CI trỏ tới PostgreSQL loopback:55440/postgres để bật integration tests | Dùng DB cô lập, không trỏ production |
| PORT | Docker entrypoint truyền PORT, mặc định 8081 | Chạy container với cổng thử riêng |
| API_BASE_URL/BACKEND_BASE_URL | Mobile release workflow đọc từ PRODUCTION_ENV_BASE64 và bắt buộc URL HTTPS không user/password | Dùng file test chứa endpoint non-production |
| VITE_API_URL | Web build/runtime base API; .env.example là localhost:8080/api/v1 | Tạo .env cục bộ, không commit secret |
| Signing/Play credentials | Closed Testing CD yêu cầu keystore, passwords, service-account JSON và track variable | Chỉ owner vận hành trong GitHub Environment, không đưa vào log/thesis |

Không có token, mật khẩu, publish profile, private key, service-account JSON hoặc nội dung env production nào được trích vào tài liệu này. [E-OPS-005, E-OPS-008, E-OPS-012]

## Lệnh xác minh do owner thực hiện

Các lệnh sau lấy từ workflow/package scripts và mang trạng thái NOT_RUN trong đợt thu thập. Prerequisite là SDK/dependency đã có sẵn, cấu hình provider được cô lập và mọi JDBC URL chỉ trỏ DB thử. Khi điều kiện chưa rõ, giữ NOT_RUN.

| CWD | Lệnh | Điều kiện trước khi chạy | Kết quả cần lưu |
|---|---|---|---|
| Backend root | `mvn -B verify` | Java 21, Maven/cache sẵn, DB pgvector thử riêng. ONBOARDING_TEST_JDBC_URL bật integration tests | Surefire/Checkstyle, counts, duration, exit code và SHA |
| Backend root | `mvn -B clean package -DskipTests` | Sau test gate, Maven dependency sẵn | JAR, checksum. Bước package bỏ qua test |
| Backend root | `docker build --tag nexlingo-backend:local-review .` | Docker và image/dependency cache sẵn, môi trường build riêng | Image ID, build log, exit code |
| Mobile root | `flutter analyze` | Flutter 3.44.2 trên PATH, deps/generated code đã sẵn | Analyzer output, SDK/OS/SHA |
| Mobile root | `flutter test --no-pub --reporter expanded` | Dependency/cache và native prerequisite theo CI đã có | Test log, counts, duration và SHA |
| Mobile root | `flutter build apk --profile --flavor development -t lib/main_development.dart` | Android SDK/JDK 17, Flutter exact version, config non-production | APK path, checksum, build name/code và log |
| Web root | `npm run lint` | node_modules đã sẵn, ghi Node/npm thực tế | ESLint output và exit code |
| Web root | `npm run build` | node_modules đã sẵn, API URL thử đã xác nhận | TypeScript/Vite output và dist checksum |

Root Web chưa tìm thấy lockfile nên dependency tree cài đặt còn NOT_VERIFIED. Dependency restore/code generation của CI được mô tả ở mục pipeline và cần môi trường build riêng khi tái chạy. E-W-201, E-OPS-006.

Flyway quản lý migration, Hibernate validate schema, Actuator khai báo health/metrics. Healthcheck Compose kiểm readiness PostgreSQL/Redis. Host, TLS/reverse proxy, backup, log retention, rollback và kết quả migration của deployment thật đều NOT_VERIFIED. E-B-208, E-OPS-003.

## Khoảng trống triển khai

- Chưa có run artifact độc lập cho Backend deploy Azure tại snapshot này.
- Chưa có health response, migration report, Azure slot/config snapshot, log ứng dụng hoặc rollback evidence.
- Chưa có log GitHub CI/CD Mobile ứng với exact SHA hiện tại, Play closed-testing upload receipt, tester install hoặc review state.
- Production Gate Mobile cố ý không publish trong Phase 1. Không ghi là đã phát hành public.
- Web chưa có workflow CI/CD hoặc test UI. Vercel rewrite chỉ là cấu hình fallback route.
- Backend local compose và CI dùng PostgreSQL major khác nhau. Cần một lần kiểm migration trên đúng phiên bản production trước release.
- Cổng, URL và secrets ở source/config chỉ chứng minh cách wiring. Chúng không chứng minh dịch vụ bên ngoài đang khả dụng.

## Dấu vết triển khai

Tra E-OPS-001 đến E-OPS-012 tại [sổ bằng chứng thống nhất](01-evidence-index.md). Registry ghi đường dẫn, symbol, dòng, quan sát và giới hạn; các chương giữ nguyên ID để đối chiếu.

## Kết luận trạng thái

Tại revision khảo sát, Backend có workflow deploy Azure có điều kiện sau khi test. Mobile có CI và Closed Testing CD với kiểm exact SHA, trong khi Production Gate ghi rõ chưa publish. Web có cấu hình build SPA và API URL nhưng chưa có bằng chứng pipeline/release. Không tuyên bố deployment thành công, store approval, uptime hoặc health check nào khi chưa có artifact runtime tương ứng.

## Ảnh triển khai cần bổ sung

[ẢNH IMG-5-21 — CI và triển khai Backend — CHỜ ẢNH THẬT TỪ HỆ THỐNG]

[ẢNH IMG-5-22 — Android Closed Testing draft và cổng production — CHỜ ẢNH THẬT TỪ HỆ THỐNG]

[ẢNH IMG-5-23 — Hosting Web và trạng thái iOS — CHỜ ẢNH THẬT TỪ HỆ THỐNG]
