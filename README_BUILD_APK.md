# Rosemary Enchant Real-Time DSP + Auto-EQ (Android APK)

Ứng dụng Android xử lý âm thanh **thời gian thực (Real-Time)** dành riêng cho **Redmi Note 10S (HyperOS 3.3)** — khắc phục triệt để tình trạng module tĩnh "lúc hoạt động lúc không" khi chuyển giữa YouTube, Spotify, TikTok, Bluetooth hay loa ngoài.

## Tính năng cốt lõi trong APK
1. **Xử lý Real-Time toàn hệ thống (Global Mix Session 0)**: Gắn trực tiếp bộ `DynamicsProcessing` (10-Band EQ + 3-Band Multi-Band Compressor + Limiter chống bể) kèm `AudioPlaybackCallback` tự giữ hiệu ứng luôn sống khi chuyển app nhạc.
2. **Auto-EQ Thông Minh (20 Hz Live FFT)**:
   - Đoạn nhạc chỉ có **Treble / Acoustic / Hi-Hat** → tự động đẩy dải `4k – 16k Hz` sáng và tơi hơn.
   - Đoạn nhạc nhiều **Bass / 808 Drop** → tự động đẩy dải `31 – 125 Hz` đập sâu và rung mạnh hơn.
   - Đoạn **Vocal / Bridge** → tự làm nổi lời hát rõ ràng.
   - Đoạn **Full Mix** → cân bằng động + Auto Pre-Amp chống bể loa khi đi cùng 200% MiSound Boost.
3. **1-Chạm SKSU Root Keep-Alive**: Tự cấp quyền `RECORD_AUDIO` cho Visualizer FFT và đưa app vào whitelist chống HyperOS giết tiến trình chạy nền.

## Cách xuất file .apk cài thẳng lên điện thoại (2 cách)

### Cách 1: Tự động biên dịch file .apk trên Cloud bằng GitHub (không cần cài Android Studio)
1. Giải nén file `Rosemary_Enchant_Realtime_APK_Project.zip`.
2. Tạo 1 repository mới trên GitHub và tải toàn bộ thư mục này lên (giữ nguyên thư mục `.github/workflows/build-apk.yml`).
3. Vào tab **Actions** trên GitHub → chọn **Build Rosemary Enchant Real-Time DSP APK** → bấm **Run workflow**.
4. Chờ ~2 phút, bấm vào mục **Artifacts** để tải về file `RosemaryEnchantDSP-Realtime-APK` (bên trong có file `.apk` cài trực tiếp lên Redmi Note 10S!).

### Cách 2: Mở bằng Android Studio trên máy tính
1. Giải nén file ZIP → Mở thư mục bằng **Android Studio**.
2. Chờ Gradle đồng bộ → Chọn menu **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
3. Chép file `app/build/outputs/apk/debug/app-debug.apk` vào điện thoại và cài đặt.
