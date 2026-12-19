# Highvale (Android WebView • Tự động Việt hóa v1.1.0)

Ứng dụng Android WebView tối ưu chơi game màn hình ngang cho `https://highvale.basicdough1.chatgpt.site/`, tích hợp sẵn bộ tự động dịch Tiếng Việt tinh gọn không vỡ giao diện.

## Tính năng nổi bật (v1.1.0)
- **Tự động Việt hóa xuyên CSP/CORS:** Cầu nối `AndroidTranslator` xử lý dịch trực tiếp ở tầng Android (bỏ qua giới hạn trình duyệt), tự lưu bộ nhớ đệm vĩnh viễn trên máy để lần mở sau dịch tức thì 0ms.
- **Từ điển game tinh gọn & tách số thông minh:** Các thuật ngữ UI/game dùng từ ngắn gọn chuẩn game; các bộ đếm động (`Gold: 120`, `HP 80/100`, `Day 14`, `+25 Wood`) chỉ dịch phần nhãn nên nhảy số mượt không giật.
- **Bố trí thông minh tinh gọn (Auto-Fit):** Tự co nhẹ cỡ chữ trên nút/tab/HUD khi Tiếng Việt dài hơn Tiếng Anh để không tràn viền hay rớt dòng xấu.
- **Hỗ trợ chữ đồ họa (Canvas):** Tùy chọn dịch cả chữ vẽ trực tiếp trên `<canvas>` HTML5.
- **Nút nổi bóng kính tinh gọn (`VI` / `EN`):** Kéo thả dọc mép màn hình, tự làm mờ sau 3 giây khi chơi, chạm 1 lần để bật/tắt Tiếng Việt tức thì không cần tải lại game.
- **Tối ưu hiệu năng & cập nhật đè:** Khóa màn hình ngang `sensorLandscape`, 60/90/120Hz+, `LAYER_TYPE_HARDWARE`, `largeHeap`, giữ nguyên chữ ký `app/highvale.keystore` giúp cài đè từ v1.0.0 không mất save.

## Xuất file APK trên GitHub Actions
1. Giải nén và đẩy toàn bộ mã nguồn (gồm thư mục `.github/workflows/build.yml`) lên nhánh `main`.
2. Mở tab **Actions** → chạy hoặc chờ **Build Highvale APK** hoàn tất.
3. Tải file `Highvale-APK` trong mục **Artifacts** và cài trực tiếp lên điện thoại Android.
