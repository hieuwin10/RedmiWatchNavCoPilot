# Các bước đẩy RedmiWatchNavCoPilot lên Google Play (CH Play)

1. Copy `app/proguard-rules.pro`, `.github/workflows/play-release.yml`, `docs/privacy-policy.html` và `scripts/generate-upload-keystore.sh` vào đúng thư mục tương ứng trong repo.
2. Cập nhật `targetSdk = "35"` trong `gradle/libs.versions.toml` theo file `gradle/libs.versions.target35.toml`.
3. Áp dụng `signingConfigs.release` và `isMinifyEnabled = true` trong `app/build.gradle.kts` theo `app/build-release-patch.gradle.kts`.
4. Chạy `bash scripts/generate-upload-keystore.sh` trên máy local để tạo `upload-keystore.jks` (TUYỆT ĐỐI không commit file .jks).
5. Thêm 5 GitHub Repository Secrets: `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`, `PLAY_SERVICE_ACCOUNT_JSON`.
6. Bật GitHub Pages trỏ tới `docs/privacy-policy.html` và dán URL vào Play Console -> App Content -> Privacy Policy.
7. Tải ảnh từ `play-store/graphics/` (`icon-512x512.png`, `feature-1024x500.png`, 4 ảnh `screenshots/*.png`) và dán nội dung từ `listing-vi-VN.md`, `listing-en-US.md`, `console-declarations.md`.
8. Tạo tag git `git tag v1.0.0-play1 && git push origin v1.0.0-play1` để GitHub Actions tự test (106/106), build `.aab` và đẩy lên Internal Testing!
