# NetPulse

Ứng dụng Android công cụ mạng / Android network toolkit.

## Tính năng / Features
- **Quét IP** trong mạng Wi-Fi, đặt tên riêng cho thiết bị / LAN scanner with custom device names
- **Đo mạng**: tải xuống, tải lên, ping, jitter, mất gói, đánh giá chất lượng, lịch sử + biểu đồ
- **Công cụ**: Ping, Traceroute, Quét cổng, DNS
- **Wi-Fi**: thông tin kết nối, IP public / nhà mạng, phân tích kênh Wi-Fi (2.4 / 5 GHz)
- **Widget** màn hình chính (tốc độ, ping, số thiết bị, nút làm mới)
- Ngôn ngữ: Tiếng Việt / English / theo hệ thống; giao diện sáng-tối theo hệ thống

## Phát hành (một lệnh)
Trong Terminal của Android Studio:

```
.\gradlew phatHanh
```

Lệnh tự: kiểm tra khóa và GitHub CLI → tăng `versionCode`/`versionName` → build APK release đã ký →
`git push` → tạo GitHub Release (`vX.Y`) kèm APK. Khóa ký luôn nằm trên máy bạn.

Cần một lần: cài [GitHub CLI](https://cli.github.com) và chạy `gh auth login`; tạo khóa và file `keystore.properties`.

## Quyền / Permissions
- `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, `CHANGE_WIFI_STATE`
- `ACCESS_FINE_LOCATION`: chỉ để đọc tên Wi-Fi và quét kênh Wi-Fi xung quanh (Android yêu cầu).

## Tạo khóa ký (một lần)
```
keytool -genkeypair -v -keystore D:/keys/netpulse.jks -alias netpulse -keyalg RSA -keysize 2048 -validity 10000
```
Rồi copy `keystore.properties.example` thành `keystore.properties` và điền. **Không** commit `.jks` / `keystore.properties`.
Sao lưu khóa ở ít nhất 2 nơi: mất khóa thì không cập nhật được app đã cài.
Lần `phatHanh` đầu tiên sẽ in SHA-256 của khóa, dán vào biến `khoaDung` trong `app/publish.gradle` để chặn ký nhầm khóa.
