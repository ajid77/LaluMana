# LaluMana?

[![Build LaluMana APK](https://github.com/ajid77/lalumana/actions/workflows/android.yml/badge.svg)](https://github.com/ajid77/lalumana/actions/workflows/android.yml)
[![Release](https://img.shields.io/badge/Version-v3.1.0-059669.svg)](https://github.com/ajid77/lalumana/releases)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-green.svg)](LICENSE)
[![Platform](https://img.shields.io/badge/Platform-Android%20%7C%20Android%20Auto-blue.svg)](#5-sokongan-penuh-android-auto--headunit-reloaded-hur)

> **Pemanduan cara Malaysia. Aplikasi Android dicipta oleh ajid77 dan boleh didownload dari (https://github.com/ajid77/LaluMana) Diinspirasi dari code "Vela Map"**

**LaluMana?** ialah aplikasi navigasi komuniti & teman permusafiran Muslim sumber terbuka untuk Malaysia pada **Android** dan **Android Auto / HeadUnit Reloaded (HUR)**. Dibina 100% di atas ekosistem peta vektor terbuka (**MapLibre Native + OpenStreetMap + OSRM + Valhalla**) tanpa memerlukan kunci API berbayar, lengkap dengan algoritma **Fiqh Musafir (*End-of-Time* Jamak Takdim, Jamak Takhir & Qasar >= 2 Marhalah / 81 km)**, bacaan **Doa Memulakan Perjalanan versi pendek oleh Qari terkenal dunia**, **Overlay Had Laju Kawasan & Speedometer `KM/h`**, lapisan **Live Traffic Jam**, serta **Sinopsis Perjalanan** penuh dalam sistem waktu **12 Jam (`AM/PM`)**.

---








## Sorotan Keluaran Utama `v3.1.0` (`versionCode = 310`)
1. **Semua Menu Carian & Pilihan Laluan Boleh Dilaras Naik-Turun (`ResizableMapBottomSheet` & `ResizableTopSearchDropdownContainer`):**
   - Setiap menu carian dalam mod aplikasi Android (**Senarai Cadangan Carian & Cip Kategori**, **Koleksi Kesukaan**, **Tempat Kebiasaan**, **Editor Alamat Rumah/Pejabat**, serta **Panel Pin & Pilihan Pelbagai Laluan**) kini mempunyai pemegang tarik naik-turun (*drag handle*) serta butang saiz pantas (**`Ringkas`** / **`Separuh`** / **`Penuh`**) tanpa menggelapkan atau menutupi keseluruhan skrin peta.
   - **Auto-Ringkas Semasa Menggeser Peta:** Sebaik sahaja pengguna menggeser atau meneroka peta 3D dengan jari, panel carian akan melipat ke tahap **`Ringkas`** secara automatik supaya pandangan peta kekal luas.
2. **Penyegerakan Waktu Malam `AUTO_NIGHT` Tepat Mengikut Minit Maghrib & Syuruk JAKIM Setempat:** Pertukaran automatik Mod Gelap & Peta Malam kini menggunakan waktu Maghrib dan Syuruk rasmi zon GPS JAKIM semasa (termasuk Sabah, Sarawak, dan Semenanjung).

## Sorotan Keluaran Utama `v3.0.0` (`versionCode = 300`)
1. **Peraturan Tepat Waktu Tamat Solat Wajib & Paparan Waktu Imsak (`JakimPrayerTimesRepository` & `PrayerJourneyPlanner`):**
   - **Subuh:** Disertakan maklumat **Waktu Imsak** pada setiap paparan Subuh (Skrin Utama, Navigasi Langsung, Dialog Jadual Penuh & Android Auto), bermula pada waktu Subuh dan **tamat sejurus masuk waktu Syuruk**.
   - **Zohor, Asar, Maghrib & Isyak:** Waktu tamat bagi setiap solat wajib ditetapkan tepat sejurus masuknya waktu solat wajib seterusnya (*Zohor tamat masuk Asar, Asar tamat masuk Maghrib, Maghrib tamat masuk Isyak, dan Isyak tamat masuk Subuh*).
2. **Pil Status Solat Langsung & Dialog Jadual Penuh JAKIM di Skrin Utama (`MainScreenPrayerStatusPill` & `JakimFullPrayerScheduleDialog`):** Memaparkan waktu solat aktif beserta baki masa sebelum tamat waktu tepat di sebelah Kompas Kiblat (dan boleh diketik bila-bila masa untuk melihat kesemua 5 waktu solat wajib lengkap dengan Imsak & Waktu Tamat).
3. **Liputan Tag Carian Menyeluruh 9 Kategori Malaysia (`SearchPrecisionRanker`):** Merangkumi semua jenama Stesen Minyak tanpa bias & Pengecas EV (*Gentari, ChargEV, JomCharge, DC Handal*), Makanan/Waktu Makan (*Hawker, Stall, Gerai, Sarapan/Breakfast, Makanan Tengah Hari/Lunch, Dinner, Supper, Bakeri*), R&R/Parkir/Tandas, Klinik/Pergigian/Farmasi, Bank/ATM/Tabung Haji/Ar-Rahnu, Bengkel/Tayar/Car Wash, Pasaraya/Serbaneka/Dobi, Hotel/Homestay, serta Pengangkutan/Agensi Awam.
4. **Sokongan Tampal Terus Pautan Pendek Google Maps (`maps.app.goo.gl`) Dalam Kotak Carian:** Menghuraikan pautan kongsi Google Maps secara terus dari kotak carian mahupun menu *Share* Android, lengkap dengan butang **`Simpan Lokasi`** (*Tempat Kebiasaan / Kesukaan / Rumah / Pejabat*) & **`Direction To`**.

## Sorotan Keluaran Utama `v2.5.0` (`versionCode = 250`)
1. **Carian Langsung Semasa Menaip (*Live Partial-Typing Search Bar*):** Menyenaraikan cadangan lokasi secara automatik sejurus pengguna mula menaip sebahagian nama destinasi (`>= 2` aksara), disusun mengikut padanan kata kunci & koordinat GPS terdekat dahulu.
2. **Radius Ketat `0 km – 30 km` Bagi Semua Cip Kategori Pantas:** Semua butang kategori pantas (**Makan**, **Stesen Minyak**, **R&R / Parkir**, **Klinik / Hospital**, **Bank / ATM**, dan **Masjid Berdekatan**) dihadkan secara ketat kepada lingkungan **`0 km – 30 km`** dari GPS semasa (manakala **Kesukaan** kekal seluruh Malaysia).
3. **Koleksi "Tempat Kebiasaan" Tanpa Had & Backup Penuh JSON `v3`:** Ikon ke-3 di bar atas (**Tempat Kebiasaan**) kini menyokong simpanan lokasi rutin tanpa had di samping **Rumah** dan **Pejabat**; kesemuanya termasuk **Kesukaan** disimpan dan dipulihkan terus dalam **Settings Backup v3**.
4. **Papan Tanda `HAD LAJU` Disahkan Sahaja + Zon Perlahan (`15/20/30 km/j`) + Amaran `500 m` Penurunan Kelajuan Mendadak:** Menyembunyikan papan tanda `HAD LAJU` sepenuhnya pada jalan yang belum mempunyai data sah; memberi amaran **Zon Sekolah (`30 km/j`)**, **Hospital (`20 km/j`)**, dan **Kediaman (`15–30 km/j`)**, serta amaran awal **`500 m`** apabila memandu laju (`>= 65–70 km/j`) menghampiri kawasan kediaman/perlahan.
5. **Pembelajaran Jalan Baru Belum Dipetakan (`UnplottedRoadLearner` `3–5x` Pemanduan):** Mengesan laluan sah yang belum wujud di atas peta selepas dipandu secara konsisten (`3 hingga 5 kali`), memaparkannya terus di atas peta aplikasi, dan membolehkan perkongsian 1-klik ke repositori GitHub (`community_roads_malaysia.json`) untuk semua pengguna lain.
6. **Mod Pin Manual Atas Peta (`Direction To` & `Simpan Lokasi`):** Butang terapung Pin Manual & tekan-lama peta dengan tindakan segera **`Direction To`** serta **`Simpan Lokasi`** (*Rumah / Pejabat / Tempat Kebiasaan / Kesukaan*).
7. **Mod Gelap Penuh Aplikasi (*Dark Mode*) & Keterlihatan Tinggi Peta Malam (`LaluManaTheme`):** Tema gelap anti-silau (automatik mengikut waktu **Maghrib – Syuruk JAKIM**, atau pilihan Gelap/Cerah) berserta penggalak kontras jalan taman, lebuh raya & nama jalan pada peta malam.

## Kemas Kini Praktikal Musafir Malaysia `v2.1.0` (`versionCode = 210`)
- **Prinsip Ketat Solat Tamam vs Pilihan Musafir (Qasar/Jamak):** Solat Qasar **tidak akan dilaksanakan sama sekali** apabila pengguna tidak berada dalam Mod Musafir (lalai: *Mod Mukim - Solat Tamam 4/3/2 rakaat*). Apabila perjalanan melepasi jarak dibenarkan (`>= 81 km` / 2 Marhalah), Mod Musafir ditawarkan sebagai **pilihan (*Option*)** satu ketikan (`Aktifkan Mod Musafir` vs `Tukar ke Solat Tamam`), lengkap dengan pilihan *Mod Outstation (<= 3 hari)* dan amaran apabila pulang ke *Rumah Mastautin (`HOME`)*.
- **Ufuk Waktu Solat 3-Zon JAKIM + Sandaran Astronomi Luar Talian (`MalaysiaAstronomicalPrayerFallback`):** Menilai serentak waktu solat di **Zon Asal**, **Zon Hentian Tengah**, dan **Zon Destinasi** untuk perjalanan rentas negeri (cth. Lembah Klang ke Pantai Timur/Utara/Selatan), lengkap dengan kiraan solar MABIMS/JAKIM luar talian apabila tiada liputan internet.
- **Direktori R&R Lebuhraya Sehala & Penapisan Masjid Jumaat (`MalaysiaExpresswayRnrRepository`):** Mengandungi 38+ R&R dan Hentian Sebelah utama Malaysia (PLUS, LPT1/LPT2, ELITE, MEX, GCE, Karak, FT4) dengan semakan arah kompas sehala supaya tidak memilih R&R arah bertentangan, menapis keluar surau kecil/R&R pada **Hari Jumaat** (hanya Masjid Jamek untuk Solat Jumaat), serta menyokong hentian **Iftar Ramadan/Puasa**.
- **Amaran Banjir Kilat Berasaskan Cuaca Hujan Masa Nyata (`CorridorWeatherChecker`):** Mengaktifkan amaran suara bagi zon mudah banjir (`WHEN_RAINING`) secara pintar apabila hujan dikesan sepanjang koridor pemanduan.

## Sorotan Keluaran Utama `v2.0.0` (`versionCode = 200`)
1. **Enjin Carian Hibrid Google + OpenStreetMap + Offline (`GoogleHybridSearchEngine`):** Mengaktifkan *Android Native Google Play Geocoder* secara lalai (tanpa kunci API), penghurai penuh pautan *Share* Google Maps (`maps.app.goo.gl`, `goo.gl/maps`, `maps.google.com`, `google.navigation:`), pilihan *BYOK Google Places API Key*, serta pangkalan data Offline OSM Malaysia.
2. **4 Profil Pemilihan Laluan Praktikal Malaysia (`MalaysiaRouteProfile`):** Pilihan **Terpantas & Praktikal**, **Paling Jimat Minyak (~Liter)**, **Kurang Simpang**, dan **Terdekat / Bebas Tol**, lengkap dengan penalti belok kanan melintas arus trafik utama (*Left-Hand Traffic*).
3. **Enjin Had Laju Generasi Ke-2 (`RoadSpeedLimitRepository`):** Penapisan jalan selari arah kompas kereta (`<= 32°`), matriks had laju JKR/LLM Malaysia (`E1–E39`, `FT`, Jalan Negeri, Persiaran Putrajaya), indikator anggaran `~`, serta dialog pembetulan had laju dengan 1 ketikan pada papan tanda `HAD LAJU`.
4. **Database Lalai Kamera AWAS/AES, Zon Operasi Polis & *Blackspot* Kemalangan (`MalaysiaSafetyAlertRepository`):** Dilengkapi 39+ koordinat lalai Malaysia (`community_alerts_malaysia.json`), kad pengesahan **"Masih aktif? [Ya / Tiada]"** di jalanan, *Live Sync* automatik dari GitHub, serta penghantaran sumbangan koordinat 1-klik ke repo `ajid77/LaluMana` (disokong auto-merge `.github/workflows/sync-community-alerts.yml`).
5. **Enjin Memori Laluan Kebiasaan & Budaya Pemandu (`HabitualRouteManager`):** Mempelajari atau mengunci laluan rutin pemandu, **memintas (*bypass*)** algoritma profil laluan biasa apabila menuju destinasi rutin, dan mengekalkan laluan kebiasaan sambil menyenaraikan amaran kritikal (Banjir / Jalan Tutup / Tanah Runtuh) sebagai pilihan pertimbangan tanpa paksaan.
6. **Koleksi Lokasi "Kesukaan" Tanpa Had (`FavouritePlacesRepository`):** Simpan lokasi kegemaran/rutin tanpa had mengikut kategori, disegerakkan penuh ke Telefon, HeadUnit Reloaded / Android Auto, dan sistem JSON *Backup & Restore* v2.

## Sorotan Keluaran Mutakhir `v2.0.0` (`versionCode = 200`)
1. **Peta Offline Malaysia (OpenStreetMap) & Pangkalan Data Penuh Masjid/Surau (`MalaysiaOfflineMapManager`):** Muat turun jubin peta vektor OSM mengikut zon negeri Malaysia atau 35 km sekitar GPS semasa, lengkap dengan ribuan titik Masjid, Surau, Musolla & Surau R&R (termasuk poligon bangunan OSM `way`/`relation`).
2. **Re-Route Segera Sejurus Tukar Arah:** Pengesanan songsang arah pemanduan (`>= 50°`) dan sisihan jalan (`26m/36m`) mengira semula laluan baharu dalam masa ~1.4 saat pada Telefon dan HUR.
3. **Warna Tunggal Memenuhi Keseluruhan Jalan & Tindihan Merah Kesesakan Sahaja:** Lebar laluan aktif mengikut zum penuh jalan dalam satu warna bersih (`#2563EB` / `#059669`), ditindih warna **Merah (`#DC2626`)** hanya pada bahagian jalan yang sesak dan kembali ke warna asal sejurus kesesakan dilepasi.
4. **Taip Penuh Papan Kekunci Tanpa Gangguan Pop-up:** Papan kekunci pada Telefon, Android Auto & HUR tidak diganggu oleh pop-up semasa menaip penuh nama destinasi sehingga butang *Cari / Enter* ditekan.
5. **Sejarah Carian Jalan 1–2 Aksara (`SearchHistoryRepository`):** Menyimpan sejarah jalan yang dicari dan memaparkannya serta-merta apabila pengguna menaip 1 atau 2 huruf pertama.
6. **Bacaan Doa Menghentikan Lagu Aktif (`AUDIOFOCUS_GAIN_TRANSIENT`):** Menghentikan seketika (*pause*) Spotify, YouTube Music & pemain media Android Auto / HUR sepanjang Qari membaca Doa Menaiki Kenderaan.
7. **Simpan, Backup & Restore Tetapan (`SettingsBackupManager`):** Eksport dan pulihkan semua tetapan, lokasi pantas, sejarah carian & jurnal perjalanan melalui fail `.json`.
8. **Semakan Automatik Release Baharu GitHub (`GitHubReleaseUpdater`):** Menyemak `github.com/ajid77/LaluMana` untuk keluaran baharu dan memuat turun APK secara automatik.
9. **Kajian & Emel Ringkasan Perjalanan Harian / Bulanan (`TripAnalyticsJournal`):** Hantar laporan analitik penuh berserta dataset CSV perjalanan harian atau bulanan terus ke emel pilihan pengguna.

## Sorotan Keluaran Mutakhir `v2.0.0` (`versionCode = 200`)
- **Kestabilan Penuh HeadUnit Reloaded (HUR) & Android Auto (`SafeCarTemplates` + `ActionsConstraints`):** Mematuhi sepenuhnya kekangan tindakan primer & had tajuk `androidx.car.app:1.7.0`, menambah kebenaran `androidx.car.app.MAP_TEMPLATES`, mengeluarkan sesi `FEATURE_CLUSTER` yang konflik, serta melengkapkan semua skrin kereta dengan pemulihan templat anti-ranap.
- **Enjin Peta Kereta `TextureView` (`textureMode(true)`) & `MainThread`:** Mengelakkan konflik *nested SurfaceView / Vulkan swapchain* di dalam `VirtualDisplay Presentation` pada Head Unit Android 10+.
- **Perlindungan Servis Latar Belakang Android 14/15 (`safePromoteToForeground`):** Menghalang ralat `ForegroundServiceStartNotAllowedException` apabila HUR disambungkan ketika skrin telefon terkunci, disokong oleh `CarInProcessNavigator`.
- **Pangkalan Data Lokasi Luar Talian Malaysia (`MalaysiaOfflineGazetteer`):** Carian serta-merta (<5 ms) untuk ~90 bandar, pekan, lapangan terbang, universiti & masjid utama seluruh Malaysia (termasuk Putrajaya, Banting, KLIA, Shah Alam, Melaka, JB, Ipoh, Kuantan, Kota Bharu, Kuching, Kota Kinabalu) walaupun ketika rangkaian pejabat/firewall menyekat pelayan carian luar.

## Apa Yang Baharu Dalam `v2.0.0` (Keluaran Mutakhir)

1. **Algoritma *End-of-Time* Jamak Takdim & Jamak Takhir (Format Masa 12 Jam `AM/PM` Sepenuhnya):**
   - **Jamak Takhir:** Mengira keseluruhan tempoh masa sebenar sehingga **tamat waktu kedua** *(contoh: memandu jam `1:00 PM` waktu Zohor dengan Maghrib `7:30 PM` memberikan baki tempoh keseluruhan `6 jam 30 minit` sehingga Maghrib)*. Mengingatkan pemandu memasang niat Jamak Takhir sebelum waktu pertama tamat dan mengutamakan **Laluan Terpantas (Terus)** selagi ETA tiba sebelum waktu kedua berakhir.
   - **Jamak Takdim:** Menyasarkan had masa sebelum masuk waktu kedua *(contoh: selesai Zohor+Asar `2+2` sebelum Asar masuk, atau Maghrib+Isyak `3+2` sebelum Isyak masuk)*.
   - **Sistem Waktu 12 Jam Sahaja:** Semua paparan waktu solat JAKIM, ETA ketibaan, kiraan sasaran solat, dan waktu operasi lokasi OSM diseragamkan 100% kepada format **`h:mm AM/PM`** (tiada lagi format 24 jam).
2. **Overlay Had Laju Kawasan (`HAD LAJU`) + Speedometer Digital `KM/h` & Rekod Sinopsis:**
   - Memaparkan papan tanda had laju jalan raya semasa daripada data `maxspeed` **OpenStreetMap** (dengan anggaran pintar kategori jalan Malaysia) bersebelahan bacaan kelajuan **`KM/h`** pada skrin Telefon dan Android Auto / HUR.
   - Bertukar **Merah Terang** berserta peringatan suara Bahasa Melayu apabila melebihi had laju kawasan (`>= Had Laju + 5 km/j`), dan mencatatkan jumlah kekerapan serta rekod kelajuan tertinggi di dalam **Sinopsis Perjalanan** akhir.
3. **Kestabilan Penuh HeadUnit Reloaded (HUR) Tanpa Ralat *"Please Wait / Exit"* + *Pinch-to-Zoom* & *Recenter*:**
   - Menyelesaikan pertembungan *Main Thread* apabila Telefon dan HUR dibuka serentak melalui *multi-size thread-safe 3D cache* (`YellowCar3DPuck`) dan kawalan kadar bingkai pintar (*companion throttling*), serta jambatan GPS sesi kereta (`CarInProcessNavigator`) yang tahan sekatan latar belakang Android 14/15 / MagicOS.
   - Menyokong perspektif pemanduan melintang 3D (`56°` *tilt*), garisan biru laluan penuh, cubit zum bebas (`pinch +/-`), dan **butang khas Sasaran Lokasi Semasa (*Recenter*)** pada HUR serta Telefon.
4. **Gaya Visual Peta OpenStreetMap Kontras Tinggi Ala Vela Maps:**
   - Penukar tema peta OpenStreetMap secara langsung (**OSM Cerah Kontras**, **OSM Malam Gelap**, dan **OSM Klasik 3D**), lencana kubah masjid zamrud, gelembung masa di atas garisan laluan (*route time pills* seperti `27 min`), cip kategori pantas (*Masjid Berdekatan, Makan, Stesen Minyak, R&R / Parkir*), serta tanda atribusi `© OpenStreetMap`.

---

## Ciri-Ciri Utama LaluMana?

### 1. Menu Sistematik "Ikon Tiga Line Mini" & Petikan Ikonik Jalanan
- Kesemua tetapan disusun secara rapi di dalam **Ikon Tiga Line Mini** di penjuru atas kiri kepada 3 kategori utama:
  1. **Tetapan:** *Aktifkan Android Auto*, *Skrin sentiasa ON (On/Off)*, *Gaya Peta OpenStreetMap (Cerah / Malam / 3D)*, dan *Trafik Live: ON (lalai ON)*.
  2. **Perjalanan:** *Tetapan Mod Musafir* (Definisi Jarak 2 Marhalah, Jamak Takdim, Jamak Takhir, Ikut Waktu), *Kaedah Kekerapan Bacaan Doa*, *Audio Amaran* (*Notifikasi Penuh*, *Amaran sahaja*, *Senyap*), serta suis *Ikon "Masjid Berdekatan"*.
  3. **Perihal aplikasi:** Maklumat *Dicipta oleh: ajid77*, pautan GitHub, dan inspirasi sumber terbuka *Vela Map*.
- **Petikan Ikonik Bawah Skrin:** Memaparkan baris motivasi dalam fon kecil & *italic*: *"Ijazah terbaik datangnya dari jalanan"*.

### 2. Fiqh Musafir Pintar, Laluan Singgah Solat & Doa Memulakan Perjalanan
- **Doa Memulakan Perjalanan Versi Pendek (*Surah Az-Zukhruf 43:13–14*):** Dibacakan oleh 4 pilihan Qari terkenal (**Sheikh Mishary Rashid Alafasy**, **Sheikh Abdurrahman As-Sudais**, **Sheikh Maher Al-Muaiqly**, **Sheikh Saad Al-Ghamdi**) dan **kekal dimainkan walaupun Audio Amaran berada pada mod Senyap**.
- **Pengesanan Poligon Zon JAKIM Luar Talian & Kompas Kiblat Masa Nyata:** Menggunakan `jakim_zone_boundaries.geojson` dan sensor geomagnetik peranti.

### 3. Live Traffic Jam, Amaran Lebuh Raya & Pelaporan Komuniti 8 Keutamaan
- **Jalur Kesesakan & Amaran Tanda Seru Merah (`!`) 3 Saat (`>= 80 km/j`):** Memberi amaran awal apabila menghampiri trafik sesak teruk di lebuh raya.
- **Segi Tiga Kuning `ALERT` (Tanpa Bulatan Luar, Semasa Navigasi Sahaja):** Menyediakan 8 kategori laporan pengguna jalanan mengikut keutamaan (*Jalan Tutup, Tanah Runtuh, Banjir, Kemalangan, Polis Speed Trap, Objek di Jalanan, Haiwan Mati, Hantu*) berserta *re-route* automatik bagi halangan kritikal.

### 4. Pengesahan Ketibaan & Sinopsis Perjalanan Lengkap
- Memaparkan kad **"Anda telah sampai?"** diikuti modal **Sinopsis Perjalanan** penuh: *Jumlah Jarak*, *Tempoh Bergerak (`H:mm:ss`)*, *Kelajuan Purata & Maksima*, *Kekerapan Berhenti `0 KM/Jam` (`> 1 Minit`)*, *Rekod Melebihi Had Laju Kawasan*, dan *Ringkasan Insiden Dilaporkan*.

### 5. Sokongan Penuh Android Auto & HeadUnit Reloaded (HUR)
- Serasi dengan **HeadUnit Reloaded (HUR)** (melalui *Head Unit Server* Android Auto tanpa memerlukan *root* atau *Developer Options* sistem telefon yang dikunci telco) serta unit kereta Android Auto menerusi pembantu **King Installer (`com.android.vending`)**.

---

## Muat Turun & Pemasangan APK

1. Buka halaman [**GitHub Releases**](https://github.com/ajid77/lalumana/releases) dan muat turun **`LaluMana-debug.apk`** daripada keluaran terkini **`v2.0.0`**.
2. Pasang pada peranti Android anda, buka **LaluMana?**, dan benarkan akses **Lokasi (Precise)** serta **Notifikasi**.

### Bina Sendiri Dari Kod Sumber (Build From Source)

```powershell
git clone https://github.com/ajid77/lalumana.git
cd lalumana
.\gradlew.bat :app:assembleDebug
```

Fail APK dijana di: `app/build/outputs/apk/debug/app-debug.apk`.

---

## Struktur Modul Kod Sumber (`v2.0.0`)

- `app/src/main/java/my/muslimmaps/MainActivity.kt` — Skrin utama Jetpack Compose, carian & cip POI OpenStreetMap, pemilih laluan `Takdim`/`Takhir`, dan penyelarasan *overlay*.
- `app/src/main/java/my/muslimmaps/ui/SystematicMenuDrawer.kt` — Ikon Tiga Line Mini penjuru atas kiri (*Tetapan*, *Perjalanan*, *Perihal aplikasi*) & petikan ikonik bawah skrin.
- `app/src/main/java/my/muslimmaps/ui/V1MajorFeaturesOverlay.kt` — Lencana `HAD LAJU` + `KM/h`, butang terapung *Tema Peta & Recenter*, kotak ikon lokasi pantas (`Home`/`Office`/`Tempat Kebiasaan`), Segi Tiga Kuning `ALERT`, dan Sinopsis Perjalanan.
- `app/src/main/java/my/muslimmaps/navigation/` — Peta `OpenMapPanel` (tema OSM Cerah/Malam/3D + gelembung masa laluan), `RoadSpeedLimitRepository` (had laju OSM `maxspeed`), `YellowCar3DPuck`, `OsrmRoutingRepository`, `DoaKenderaanManager`, dan `NavigationTrackingService`.
- `app/src/main/java/my/muslimmaps/prayer/` — Algoritma *End-of-Time* `PrayerJourneyPlanner`, pemformat 12 jam `TimeFormat12h`, `JakimZoneResolver`, dan `JakimPrayerTimesRepository`.
- `app/src/main/java/my/muslimmaps/car/` — Integrasi penuh Android Auto & HUR (`MuslimMapsCarAppService`, `CarMapRenderer`, `CarHudOverlayView`, `CarInProcessNavigator`, `SearchDestinationCarScreen`, `RoutePreviewCarScreen`, `NearbyMosquesCarScreen`, `PrayerTimesCarScreen`, `CarSettingsScreen`, `ReportHazardCarScreen`, `ArrivalAndRerouteCarScreens`).

---

## Amaran Keselamatan & Penafian Tanggungjawab (Disclaimer)

Aplikasi ini dibangunkan sebagai projek komuniti sumber terbuka di bawah lesen **[GNU General Public License v3.0 (GPL-3.0)](LICENSE)** dan disediakan **"SEBAGAIMANA ADANYA" (*AS-IS*)** tanpa sebarang jaminan ketepatan mutlak data peta, had laju, trafik, atau waktu solat. Tetapkan destinasi sebelum memulakan pemanduan dan sentiasa utamakan papan tanda jalan raya sebenar serta undang-undang jalan raya. Pencipta (**ajid77**) dan para penyumbang kod **tidak bertanggungjawab** atas sebarang kecuaian pemanduan, saman, kemalangan, kehilangan, atau kerosakan harta benda/peranti yang timbul kesan daripada penggunaan aplikasi ini.

> **Pemanduan cara Malaysia. Aplikasi Android dicipta oleh ajid77 dan boleh didownload dari (https://github.com/ajid77/LaluMana) Diinspirasi dari code "Vela Map"**
