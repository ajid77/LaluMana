# Nota Keluaran LaluMana?

## 6.1.1 (Keluaran Semasa — `versionCode 611`)

- **Kemas Kini Kunci `MAPS_API_KEY` Projek Google Cloud Baharu (`$0.00` Maps SDK for Android):** Menyuntik kunci `MAPS_API_KEY` aktif baharu ke dalam `AndroidManifest.xml` bagi memulihkan paparan jubin peta 3D Google Maps sepenuhnya tanpa sebarang API berbayar.
- **Tandatangan Sijil Produksi Tetap (*Persistent Release Keystore*):** Mengkonfigurasi sijil tandatangan tetap (`SHA-1: A2:92:DB:E5:BD:D5:67:5A:AB:03:E6:E1:72:95:20:2B:A4:92:9D:D2`) untuk `LaluMana-release.apk` supaya semua kemas kini versi akan datang boleh dipasang terus (*in-place upgrade*) tanpa perlu *uninstall* aplikasi terdahulu serta membolehkan kunci API dihadkan terus kepada pakej `my.muslimmaps`.

---

## 6.1.0 (`versionCode 610`)

- **100% Bebas Caj API Berbayar Google Cloud (`$0.00`):** Membuang sepenuhnya modul berbayar `GoogleRoutesV2Client` (Google Routes API v2 `TRAFFIC_AWARE_OPTIMAL`) dan panggilan `queryGooglePlacesApi` (Google Places Text Search) berserta kotak input BYOK API key di dalam menu, serta membersihkan baki kunci lama daripada `SharedPreferences` peranti secara automatik. Aplikasi kini bergantung sepenuhnya pada **Maps SDK for Android** (`$0.00` peta asas) + penghalaan percuma **OSRM & Valhalla** + lapisan trafik laluan aktif & **Android Geocoder** percuma.
- **Unjuran 3D Sebenar & Kunci Tayar Di Atas Jalan Raya (Telefon & Android Auto / HUR):**
  - Menukar marker [`YellowCar3DPuck`](app/src/main/java/my/muslimmaps/navigation/YellowCar3DPuck.kt) kepada mod unjuran skrin 3D sebenar (`.flat(false)`, `.rotation(0f)`, `.anchor(0.5f, 0.56f)` tepat pada pusat sentuhan 4 tayar) menggunakan sudut kamera relatif (`relativeHeadingDeg`) dan kecondongan `tiltDeg` supaya kereta tidak dipenyek dua kali atau terpusing melintang di atas jalan.
  - Menambah algoritma [`GeoMath.lockToRoutePolyline`](app/src/main/java/my/muslimmaps/navigation/NavigationRuntime.kt) berpandukan arah pemanduan (*heading-aware*) dan kesinambungan segmen bagi mengelakkan kereta melompat ke jejambat melintang (*flyover*), bulatan, atau lorong bertentangan.
  - Meluaskan toleransi penguncian jalan sehingga `95 m – 100 m` dalam `NavigationTrackingService`, `CarInProcessNavigator`, `OpenMapPanel`, dan `CarMapRenderer` supaya kereta kekal stabil di atas jalan walaupun berlaku herotan isyarat GPS bandar, sambil mengekalkan pengesanan *off-route reroute* pantas pada koordinat GPS asal.

---

## 6.0.0 (`versionCode 600`)

Keluaran asas (**v6.0.0**) berasaskan **Google Maps SDK** sepenuhnya untuk **Android Phone** dan **Android Auto / HeadUnit Reloaded (HUR)**; semua sejarah keluaran pra-`v6.0.0` telah diarkibkan/dipadam.

### Peta 3D, Navigasi & Panduan Lorong
- **Google Maps SDK Penuh (Telefon & Android Auto):** Menyokong bangunan 3D (`isBuildingsEnabled`), pelan dalaman (`isIndoorEnabled`), mod Satelit Hibrid, serta peralihan mod malam automatik mengikut waktu **Maghrib–Syuruk** tempatan Malaysia.
- **Gaya Peta Fokus Pemanduan (`map_style_day.json` & `map_style_night.json`):** Melembutkan teks POI bangunan/kediaman dan hanya memaparkan warna kesesakan trafik (`#F59E0B` perlahan / `#EF4444` sesak) di atas laluan aktif supaya peta tidak serabut.
- **Animasi Kereta Kuning 3D 30fps & Perspektif `64°` *Look-Ahead*:** `SmoothCarMotionEngine` menggerakkan kenderaan pada `30fps` yang di-*snap* terus ke garisan laluan (`route.geometry`) dengan sudut `64°` dan sasaran pandangan 55 m ke hadapan.
- **Panduan 3-Lorong Visual (*Lane Guidance*) & Suara Awal:** Bar lorong visual (`<= 650 m`) beserta arahan suara awal sebelum simpang, bulatan, dan pusingan-U.

### Keselamatan Jalan Raya Malaysia, Cuaca & Suara Wanita BM
- **Kamera AWAS/AES Ikonik Di Atas Laluan Sebenar:** 55+ titik keselamatan Malaysia (AWAS/AES, Kamera Lampu Merah `RLC`, Kamera Trafik `CAM`, Zon Banjir `BJR`, Titik Kemalangan `!`) dengan ikon siluet kamera had laju ikonik (`110`, `90`, `80`) dan bulatan amaran 500 m.
- **Suara Pembantu Wanita Bahasa Malaysia 2-Peringkat:** Semua amaran menggunakan suara wanita Bahasa Malaysia (`ms-MY`) dengan *audio ducking* — notis awal pada `<= 800 m` dan amaran tegas kedua pada `<= 300 m` hanya apabila memandu melebihi had laju.
- **Cuaca Lokasi Semasa & Destinasi + Amaran Suara Proaktif:** Pil cuaca masa nyata di bahagian atas skrin (`CorridorWeatherChecker` melalui Open-Meteo & MET Malaysia) memaparkan suhu dan keadaan cuaca semasa serta destinasi, lengkap dengan makluman suara awal jika destinasi mengalami hujan lebat atau ribut petir.

### Ibadah Musafir, R&R Lebuhraya & Masjid Seluruh Malaysia
- **Kad R&R Lebuhraya Sehala + 1-Ketik `Singgah`:** `MalaysiaExpresswayRnrRepository` mengesan R&R sehala di hadapan (`350 m – 25 km`) beserta kemudahan (`Surau · Minyak · Makan`) dan membolehkan penambahan singgahan 1-ketik pada telefon mahupun Android Auto tanpa membatalkan destinasi akhir.
- **Perancang Waktu Solat JAKIM & Peringatan Suara `<= 30 Minit`:** Pengiraan langsung sama ada sempat tiba sebelum tamat waktu solat (menyokong Mukim Tamam, Jamak Takdim, Jamak Takhir & Qasar) berserta peringatan suara mesra sekali sahaja apabila waktu solat hampir tamat.
- **Segerak Masjid & Surau Seluruh Malaysia Automatik:** Penyegerakan latar belakang wajib merentas 5 zon seluruh Malaysia untuk kegunaan luar talian tanpa perlu muat turun manual.

### Android Auto / HUR, Privasi Cloud Backup & Diagnostik
- **Pariti Penuh Android Auto & HeadUnit Reloaded (HUR):** Penyelarasan penuh HUD (`CarHudOverlayView`) dengan kad waktu solat langsung, pin masjid terdekat automatik, pil cuaca & R&R, banner `AWAS`, pemulihan GPS bawah jejambat (`<= 120 m`), serta perlindungan margin selamat *overscan* HUR.
- **Mod Anonymous Lalai + Google Cloud Auto-Backup Pilihan (*Opt-in*):** Laporan komuniti disegerakkan secara tanpa nama melalui **Supabase**, dengan pilihan log masuk Google Account (`SupabaseCloudBackupRepository`) untuk auto-backup & auto-restore semua tetapan, Rumah/Pejabat, lokasi kegemaran, dan jurnal perjalanan.
- **Log Diagnostik Tanpa ADB, Penyemak SHA-1 & Sokongan Release Keystore:** Perakam log tempatan (`DiagnosticLogRecorder`), paparan cap jari sijil APK **SHA-1** (`AppSignatureInspector`), sokongan Release Keystore produksi, serta pemecahan modular `MainActivity` untuk prestasi jangka panjang.
