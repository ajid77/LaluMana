# LaluMana?

[![Build LaluMana APK](https://github.com/ajid77/lalumana/actions/workflows/android.yml/badge.svg)](https://github.com/ajid77/lalumana/actions/workflows/android.yml)
[![Release](https://img.shields.io/badge/Version-v1.1.0-059669.svg)](https://github.com/ajid77/lalumana/releases)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-green.svg)](LICENSE)
[![Platform](https://img.shields.io/badge/Platform-Android%20%7C%20Android%20Auto-blue.svg)](#5-sokongan-penuh-android-auto--instrument-cluster)

> **Pemanduan cara Malaysia. Aplikasi Android dicipta oleh ajid77 dan boleh didownload dari (https://github.com/ajid77/LaluMana) Diinspirasi dari code "Vela Map"**

**LaluMana?** ialah aplikasi navigasi komuniti & teman permusafiran Muslim sumber terbuka untuk Malaysia pada **Android** dan **Android Auto**. Dibina di atas enjin peta vektor **MapLibre Native + OpenStreetMap + OSRM + Valhalla** tanpa memerlukan sebarang kunci API berbayar, lengkap dengan pertimbangan **Fiqh Musafir (Jamak Takdim, Jamak Takhir & Qasar >= 2 Marhalah / 81 km)**, bacaan **Doa Menaiki Kenderaan oleh Qari terkenal dunia**, lapisan **Live Traffic Jam**, serta **Sinopsis Perjalanan** penuh.

---

## Ciri-Ciri Utama (v1.1.0)

### 0. Menu Sistematik "Ikon Tiga Line Mini" (`v1.1.0`) & Petikan Ikonik Jalanan
- **Menu Penjuru Atas Kiri Tanpa Berserabut:** Kesemua butang tetapan yang sebelum ini bertaburan di atas peta kini disusun secara sistematik di dalam **Ikon Tiga Line Mini** di penjuru atas kiri kepada 3 kategori utama:
  1. **Tetapan:** *Aktifkan Android Auto* (deskripsi ringkas & pembantu King Installer), *Skrin sentiasa ON (On/Off)*, dan *Trafik Live: ON (lalai ON)*.
  2. **Perjalanan:** *Tetapan Mod Musafir* (Definisi Jarak 2 Marhalah, Jamak Takdim, Jamak Takhir, Ikut Waktu), *Kaedah Kekerapan Bacaan Doa*, *Audio Amaran* (Notifikasi Penuh, Amaran sahaja, Senyap), serta suis *Pilihan Ikon "Masjid Berdekatan" di bawah Box Carian Navigasi*.
  3. **Perihal aplikasi:** Maklumat *Dicipta oleh: ajid77*, pautan muat turun rasmi GitHub, dan inspirasi sumber terbuka *Vela Map*.
- **Petikan Ikonik Bawah Skrin:** Memaparkan baris motivasi dalam fon kecil & *italic* di bahagian bawah skrin: *"Ijazah terbaik datangnya dari jalanan"*.

### 1. Fiqh Musafir Pintar, Laluan Singgah Solat & Doa Menaiki Kenderaan
- **Pertimbangan Automatik 2 Marhalah (`>= 81 km`):** Mengesan perjalanan jauh secara automatik dan membolehkan pemandu memilih mod **`Takdim`**, **`Takhir`**, atau **`Ikut Waktu`** (turut menyokong suis manual *"Saya Musafir"* bagi perjalanan pendek jika sudah berada di luar mukim).
  - **Jamak Takdim + Qasar:** Membina **Laluan Singgah Solat** melalui masjid/surau R&R terbaik di koridor jalan raya pada waktu pertama (Zohor+Asar `2+2` atau Maghrib+Isyak `3+2`) supaya pemandu tidak perlu berhenti lagi pada waktu kedua.
  - **Jamak Takhir + Qasar:** Melangkau hentian waktu pertama (mengingatkan niat Jamak Takhir), mengutamakan laluan terus jika sempat tiba sebelum waktu kedua tamat, atau mencari hentian dalam waktu kedua (Asar/Isyak) bagi perjalanan ultra-jauh.
  - **Pengecualian Subuh:** Sentiasa mencadangkan hentian Subuh sebelum Syuruk kerana Subuh tidak boleh dijamak atau diqasar.
- **Bacaan Doa Menaiki Kenderaan (Suara Qari Lelaki Terkenal Dunia):**
  - Membacakan **versi pendek gabungan sebahagian Surah Az-Zukhruf ayat 13 & 14** (*Subhanallazi sakh-khara lana haza... wa inna ila Rabbina lamunqalibun*) dengan *audio ducking* automatik oleh 4 pilihan Qari terkenal: **Sheikh Mishary Rashid Alafasy**, **Sheikh Abdurrahman As-Sudais**, **Sheikh Maher Al-Muaiqly**, dan **Sheikh Saad Al-Ghamdi** (disimpan dalam *cache* peranti untuk mainan luar talian + *fallback* TTS lelaki bernada dalam).
  - **3 Mod Notifikasi Audio Alert (`Notifikasi Penuh`, `Amaran sahaja`, `Senyap`):** Pemandu bebas memilih sama ada mahu mendengar panduan penuh, amaran penting sahaja (Traffic Jam, Lencongan & Insiden Komuniti), atau mod senyap — **bacaan Doa Menaiki Kenderaan tetap akan dimainkan** mengikut jadual doa tanpa mengira mod audio mana yang dipilih.
  - Boleh ditetapkan kepada: **(1) Setiap kali navigasi bermula**, **(2) Sehari sekali**, atau **(3) Hanya perjalanan melebihi jarak minima** *(lalai `15 km`, boleh diubah bebas)*.
- **Overlay Waktu Solat JAKIM & Kompas Kiblat Masa Nyata:**
  - Pengesanan poligon zon waktu solat JAKIM secara luar talian (`jakim_zone_boundaries.geojson`).
  - Sebaik navigasi bermula, memaparkan **Ikon Bulan Bintang** (waktu solat sasaran), **Ikon Jam** (kiraan detik langsung `H:mm:ss`), dan **Ikon Masjid** (masjid terdekat pada titik masuk waktu) di sebelah Kompas Kiblat.

### 2. Kereta Kuning Mesh 3D Interaktif & UI Mesra Pemandu
- **Model Poligon Kereta Kuning 3D Sebenar:** Berdiri timbul di atas jalan 3D (`58°` tilt), berubah perspektif secara langsung apabila peta diputar/dicondongkan, menyenget sedikit (*body-roll*) ketika membelok tajam, dan menyalakan **lampu brek LED merah** apabila memperlahankan kelajuan.
- **Pintasan Ikon Lokasi Kebiasaan (`Home`, `Office`, `Tempat Kebiasaan`):** Kotak overlay berikon tulen di skrin mula — ketik untuk terus memandu ke destinasi harian, atau tekan lama / ketik ikon pensel untuk mengedit alamat dan koordinat lokasi.
- **Banner Belokan Latar Peach & Anak Panah Hijau + Auto Word-Wrap:** Menggantikan teks arahan panjang dengan simbol vektor anak panah hijau besar di penjuru atas kiri, manakala semua teks UI menggunakan pembalutan baris automatik (*word-wrap*) tanpa terpotong.
- **Kotak Bar Carian Destinasi Berkontras Tinggi & Skrin Sentiasa Menyala (Always-On):** Kotak input destinasi berbingkai hijau zamrud yang menyerlah di atas peta serta jaminan skrin telefon kekal menyala (`FLAG_KEEP_SCREEN_ON`) sepanjang mod navigasi aktif.
- **Bar Telemetri Bawah Navigasi & Penamatan Selamat:** Memaparkan **ETA Tiba** masa nyata, **Tempoh Sesi Aplikasi (`H:mm:ss`)** semenjak aplikasi dibuka (reset apabila keluar aplikasi), serta butang bulat merah `X` dengan pengesahan *"Adakah anda pasti?"*.

### 3. Live Traffic Jam, Amaran Lebuh Raya & Pelaporan Komuniti 8 Keutamaan
- **Lapisan Live Traffic Jam & Jalur Kesesakan Atas Laluan:** Memaparkan jubin trafik langsung dan insiden jalan raya pada peta telefon serta Android Auto (dengan suis `Trafik Live: ON/OFF`), mewarnakan segmen laluan sesak (**Jingga `#E8923D`**, **Merah `#D93838`**, **Merah Gelap `#A11D1D`**), dan menyemak semula trafik setiap 2 minit.
- **Amaran Tanda Seru Merah Besar (`!`) 3 Saat di Lebuh Raya:** Apabila memandu laju (`>= 80 km/j`) menghampiri kesesakan teruk dalam jarak `150 m – 3.5 km` di hadapan, amaran merah besar `!` muncul selama 3 saat berserta peringatan suara.
- **Ikon Segi Tiga Kuning `ALERT` (Tanpa Bulatan Luar, Semasa Navigasi Sahaja):** Menyediakan 8 kategori laporan pengguna jalanan tersusun mengikut keutamaan berserta ikon khusus:
  1. **Jalan Tutup** *(Kritikal — Lencongan Wajib)*
  2. **Tanah Runtuh** *(Kritikal — Lencongan Wajib)*
  3. **Banjir** *(Kritikal — Lencongan Wajib)*
  4. **Kemalangan**
  5. **Polis Speed Trap**
  6. **Objek di Jalanan**
  7. **Haiwan Mati**
  8. **Hantu**
- **Notifikasi Re-Route Wajib dengan Pilihan Laluan Alternatif:** Jika laluan di hadapan terkena laporan kritikal (seperti *Jalan Tutup*) atau tersasar, aplikasi melencong secara automatik sambil memaparkan kad pilihan laluan alternatif (seperti di menu mula).

### 4. Pengesahan Ketibaan & Sinopsis Perjalanan Penuh
- Apabila tiba di destinasi, kad berikon **"Anda telah sampai?"** dipaparkan terlebih dahulu.
- Sebaik pemandu menekan **"Ya"**, muncul modal besar **Sinopsis Perjalanan** lengkap dengan ikon setiap metrik:
  - **Jumlah Jarak Keseluruhan**
  - **Tempoh Kenderaan Bergerak (`H:mm:ss`)**
  - **Kelajuan Purata (`km/j`)**
  - **Kekerapan Berhenti `0 KM/Jam` (`> 1 Minit`)** sebelum kembali bergerak *(indikator kesesakan Trafik Jam)*
  - **Kelajuan Maksima (`km/j`)**
  - **Ringkasan Insiden Penting** yang ditemui/dilaporkan sepanjang perjalanan (*Objek, Hantu, Kemalangan*, dsb.)

### 5. Sokongan Penuh Android Auto & Instrument Cluster
- Dioptimumkan mengikut kaedah **Vela Maps** (`minCarApiLevel = 1`, `targetSdk = 35`, `<queries>` Android 11+, `HostValidator.ALLOW_ALL_HOSTS_VALIDATOR`, `distractionOptimized`, alias `APP_MAPS`, serta `ClusterCarSession` untuk skrin meter pemandu).
- Memaparkan kereta kuning 3D, lapisan *Live Traffic*, carian 6 Masjid/Surau terdekat, jadual 5 waktu solat JAKIM, serta butang diagnostik **`Status Android Auto`** di telefon untuk perkongsian 1-klik APK ke **King Installer**.

---

## Muat Turun & Pemasangan APK

### Pilihan A: Muat Turun Terus dari GitHub Releases / Actions
1. Pergi ke halaman [**Releases**](https://github.com/ajid77/lalumana/releases) (atau tab [**Actions**](https://github.com/ajid77/lalumana/actions)) di repositori ini.
2. Muat turun fail **`LaluMana-debug.apk`** daripada keluaran terkini **`v1.1.0`**.
3. Pasang pada peranti Android anda, buka **LaluMana?** sekali, dan benarkan akses **Lokasi (Precise)** serta **Notifikasi**.

### Cara Mengaktifkan LaluMana? di Android Auto (Sideload Kaedah Vela / King Installer)
Oleh sebab Android Auto menyemak rekod pemasang Google Play (`com.android.vending`) bagi aplikasi kategori `NAVIGATION` yang dipasang di luar Play Store:
1. Buka **LaluMana?** di telefon -> ketik **`Status Android Auto`** di bawah Menu Utama -> tekan **`Kongsi APK ke King Installer`** (dan pasang semula menggunakan [King Installer](https://github.com/fcaronte/KingInstaller/releases) dengan pakej pemasang `com.android.vending`).
2. Buka **Settings** telefon -> **Connected devices** -> **Connection preferences** -> **Android Auto**.
3. Skrol ke bawah dan ketik **Version** sebanyak **10 kali** untuk membuka mod pembangun.
4. Buka menu **3 titik** (atas kanan) -> **Developer settings** -> tandakan **Unknown sources**.
5. **Force stop** aplikasi Android Auto sekali di telefon dan sambungkan semula ke kereta.

---

## Bina Sendiri Dari Kod Sumber (Build From Source)

Projek ini tidak memerlukan sebarang kunci API rahsia atau `maps.properties`.

```powershell
git clone https://github.com/ajid77/lalumana.git
cd lalumana
.\gradlew.bat :app:assembleDebug
```

Fail APK akan dijana di: `app/build/outputs/apk/debug/app-debug.apk`.

---

## Struktur Modul Kod Sumber (`v1.1.0`)

- `app/src/main/java/my/muslimmaps/MainActivity.kt` — Skrin utama Jetpack Compose, carian OSM, pemilih laluan `Takdim`/`Takhir`, dan penyelarasan *overlay*.
- `app/src/main/java/my/muslimmaps/ui/SystematicMenuDrawer.kt` — Ikon Tiga Line Mini penjuru atas kiri, panel menu sistematik (*Tetapan*, *Perjalanan*, *Perihal aplikasi*), dan komponen petikan ikonik bawah skrin.
- `app/src/main/java/my/muslimmaps/ui/V1MajorFeaturesOverlay.kt` — Kotak ikon lokasi pantas (`Home`/`Office`/`Tempat Kebiasaan`), bar telemetri bawah, ikon Segi Tiga Kuning `ALERT` tanpa bulatan, pengesahan ketibaan, Sinopsis Perjalanan, dan kredit aplikasi.
- `app/src/main/java/my/muslimmaps/navigation/` — Peta `OpenMapPanel`, model poligon `YellowCar3DPuck`, penghalaan pelbagai enjin `OsrmRoutingRepository` (OSRM + Valhalla + Elak Tol + Singgah Solat), pengurus audio Qari `DoaKenderaanManager`, dan servis telemetri `NavigationTrackingService`.
- `app/src/main/java/my/muslimmaps/prayer/` — Perancang Fiqh Musafir `PrayerJourneyPlanner` (`>= 81 km`), penyelesai poligon `JakimZoneResolver`, dan takwim `JakimPrayerTimesRepository`.
- `app/src/main/java/my/muslimmaps/traffic/` — Enjin jubin trafik langsung & jalur kesesakan `GoogleLiveTrafficRepository`.
- `app/src/main/java/my/muslimmaps/report/` — Repositori 8 kategori insiden jalanan mengikut keutamaan `CommunityHazardRepository`.
- `app/src/main/java/my/muslimmaps/places/` — Storan lokasi kebiasaan boleh-edit `QuickTagRepository`.
- `app/src/main/java/my/muslimmaps/car/` — Integrasi penuh Android Auto, `ClusterCarSession`, & diagnostik `CarAutoReadiness`.
- `app/src/main/java/my/muslimmaps/mosque/` & `qibla/` — Carian masjid Overpass OSM & kompas Kiblat sensor geomagnetik.

---

## Hala Tuju Seterusnya (Post-v1.0.0 Roadmap)

Lihat [CONTRIBUTING.md](CONTRIBUTING.md) jika anda ingin menyumbang kepada sasaran komuniti seterusnya:
- [x] Enjin pelbagai laluan (OSRM + Valhalla + Elak Tol + Laluan Singgah Solat).
- [x] Pertimbangan Fiqh Musafir 2 Marhalah (`Takdim`, `Takhir`, `Qasar`) & Doa Menaiki Kenderaan Qari Lelaki.
- [x] Kereta Kuning Mesh 3D Interaktif, Live Traffic Jam, Amaran Lebuh Raya `>= 80 km/j`, & Sinopsis Perjalanan.
- [ ] Penyegerakan awan masa nyata (*Supabase / PostGIS*) supaya laporan 8 kategori insiden jalanan & status kemudahan surau dikongsi serentak merentas semua peranti pengguna.
- [ ] Panduan suara arahan belokan Bahasa Melayu Malaysia semula jadi & panduan lorong (*lane guidance*).
- [ ] Pakej peta & penghalaan luar talian penuh Malaysia (*Offline PMTiles*).

---

## Atribusi Data, Lesen & Kredit Pencipta

- Data peta © [Penyumbang OpenStreetMap](https://www.openstreetmap.org/copyright) (ODbL) & jubin vektor oleh [OpenFreeMap](https://openfreemap.org/).
- Data waktu solat rasmi daripada e-Solat JAKIM & bacaan ayat Al-Quran oleh Qari menerusi arkib terbuka EveryAyah.
- Sebahagian seni bina peta 3D, lapisan trafik, dan keserasian Android Auto diadaptasi daripada projek sumber terbuka **Vela Maps** (GPLv3).
- Kod sumber aplikasi ini dilesenkan di bawah **[GNU General Public License v3.0 (GPL-3.0)](LICENSE)**.

> **Pemanduan cara Malaysia. Aplikasi Android dicipta oleh ajid77 dan boleh didownload dari (https://github.com/ajid77/LaluMana) Diinspirasi dari code "Vela Map"**

nak send tips?? http://buymeacoffee.com/ajid1977v
<img width="236" height="244" alt="image" src="https://github.com/user-attachments/assets/23549140-7700-4061-9ff9-15ec75a5a521" />

