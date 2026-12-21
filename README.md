# LaluMana?

[![Build LaluMana APK](https://github.com/ajid77/lalumana/actions/workflows/android.yml/badge.svg)](https://github.com/ajid77/lalumana/actions/workflows/android.yml)
[![Release](https://img.shields.io/badge/Version-v4.0.0-059669.svg)](https://github.com/ajid77/lalumana/releases)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-green.svg)](LICENSE)
[![Platform](https://img.shields.io/badge/Platform-Android%20%7C%20Android%20Auto-blue.svg)](#5-sokongan-penuh-android-auto--headunit-reloaded-hur)

> **Pemanduan cara Malaysia. Aplikasi Android dicipta oleh ajid77 dan boleh didownload dari (https://github.com/ajid77/LaluMana) Diinspirasi dari code "Vela Map"**

**LaluMana?** ialah aplikasi navigasi komuniti & teman permusafiran Muslim sumber terbuka untuk Malaysia pada **Android** dan **Android Auto / HeadUnit Reloaded (HUR)**. Dibina di atas ekosistem peta vektor terbuka (**MapLibre Native + OpenStreetMap + OSRM + Valhalla**) tanpa memerlukan kunci API berbayar, lengkap dengan **Peta Automatik Siang & Malam (`AUTO_DAY_NIGHT`)** mengikut waktu Maghrib–Syuruk JAKIM, **Enjin Pembelajaran Corak Laluan Manual Pemandu & Perbandingan `Route A / B / C`**, algoritma **Fiqh Musafir (*End-of-Time* Jamak Takdim, Jamak Takhir & Qasar >= 2 Marhalah / 81 km)**, bacaan **Doa Memulakan Perjalanan versi pendek oleh Qari terkenal dunia**, **Overlay Had Laju Kawasan & Speedometer `KM/h`**, lapisan **Live Traffic Jam**, serta **Sinopsis Perjalanan & Eksport Kajian Infografik `.PNG` + `.CSV`** dalam sistem waktu **12 Jam (`AM/PM`)**.

---

## Sorotan Keluaran Utama `v4.0.0` (`versionCode = 400`)
1. **Cadangan Laluan Lebih Peka Lampu Isyarat (`RouteTrafficSignalRepository`):**
   - Profil **Kurang Simpang** mengira lampu isyarat OpenStreetMap yang dipetakan pada setiap laluan calon dan mengambil kira kiraan tersebut semasa menyusun cadangan, hanya apabila data tersedia untuk semua laluan.
   - Laluan terpilih memaparkan ikon lampu isyarat dan jumlah anggaran. Kiraan ini mungkin tidak lengkap jika lampu isyarat belum dipetakan dalam OpenStreetMap.
2. **Laporan Komuniti Masa Hampir Nyata (Supabase):**
   - Laporan kemalangan, halangan dan keadaan jalan disegerakkan dengan pangkalan data komuniti dan dipaparkan pada peta.
   - Pemandu boleh mengesahkan laporan sebagai masih berlaku atau sudah tiada. Laporan sementara luput secara automatik; pengesahan komuniti boleh memanjangkan tempohnya.
   - Pengesahan menggunakan identiti tanpa nama yang disimpan pada peranti. Polisi pangkalan data menghadkan setiap identiti kepada lima laporan sejam dan satu undian bagi setiap laporan.

## Sorotan Keluaran `v3.5.0` (`versionCode = 350`)
1. **Sistem Tema Peta Automatik Siang & Malam (`MapVisualTheme.AUTO_DAY_NIGHT`):**
   - Menjadi mod lalai baharu yang menukar gaya peta OpenStreetMap secara dinamik antara **OSM Cerah (`Positron`)** pada waktu siang dan **OSM Malam (`Dark`)** sebaik memasuki waktu **Maghrib hingga Syuruk JAKIM** lokasi semasa (atau mengikut mod gelap sistem), diselaraskan serentak pada skrin **Telefon** dan **Android Auto** walaupun skrin telefon berada di dalam poket.
   - Kawalan putaran lapisan peta kini menyokong 4 pilihan: **Auto (Siang/Malam)** ➔ **Cerah** ➔ **Malam** ➔ **3D Klasik (`Liberty`)**.
2. **6 Bar Kategori Pelaporan Pastel Jajaran Kanan & Sub-Bar Meluncur (`RoadHazardType` & `HazardSubOption`):**
   - Reka bentuk semula sepenuhnya menu pelaporan tanpa kotak modal besar di tengah skrin dan tanpa kategori lelucon lama (`Hantu`), menggunakan **6 bar pil terapung berbingkai tegas dengan palet pastel bukan-hijau** yang dijajarkan kemas di sebelah kanan skrin (mudah dicapai ibu jari kanan):
     1. **Kemalangan** (`2 jam`)
     2. **Kenderaan di Bahu Jalan** (`1 jam` — ikon kereta berlampu kecemasan)
     3. **Jalan Rosak / Halangan `›`** *(Sub-bar meluncur ke kiri: **Lubang** [disambung ke pangkalan data kekal sehingga disahkan sudah dibaiki], **Objek** [`1.5 jam`], dan **Haiwan** [`1.5 jam`])*
     4. **Polis Speed Trap `›`** *(Sub-bar meluncur ke kiri dengan dua simbol berbeza: **Nyata** & **Menyorok** [`1.5 jam`])*
     5. **Jalan Tutup** *(Kritikal — Lencongan Wajib Automatik, `6 jam`)*
     6. **Bencana Alam** *(Banjir kilat / tanah runtuh / pokok tumbang — Lencongan Wajib Automatik, `6 jam`)*
3. **Smart Route Engine — Pembelajaran Corak Laluan Manual & Penanda Aras `Route A / B / C` (`HabitualRouteManager`):**
   - Mempelajari corak laluan manual pilihan pemandu (*Adaptive Driver Pattern Learning*, sisihan konsisten `> 180 m` daripada templat asal) merentasi 5 blok masa (`PAGI`, `TENGAH_HARI`, `PETANG`, `MALAM`, `HUJUNG_MINGGU`) tanpa dihadkan kepada destinasi Kesukaan semata-mata, lalu mengangkatnya sebagai cadangan berlencana **`"Corak Pilihan Anda"`** pada pemanduan seterusnya.
   - Mengunci *snapshot* penanda aras cadangan asal (**Route A, Route B, Route C...**) ketika mula memandu dan mengekalkannya tanpa *reset* walaupun berlaku pengiraan semula laluan (*mid-drive reroute*).
4. **Kad Ketibaan Kecil di Tengah Peta (`"Belum Lagi"` vs `"Tamat"`):**
   - Memaparkan kad kompak berbingkai pastel **"Anda sudah tiba di lokasi"** di tengah skrin Telefon dan HUD Android Auto tanpa menutup pandangan peta.
   - Memilih **`Belum Lagi`** meneruskan kiraan masa, jarak, kelajuan, dan rakaman titik jejak laluan (*breadcrumbs*) tanpa gangguan pusingan-U (sesuai semasa mencari parkir); manakala memilih **`Tamat`** mengunci titik akhir sebenar, menjalankan pembelajaran corak laluan penuh sehingga titik tersebut, dan membuka Sinopsis Perjalanan.
5. **Kad Sinopsis Kompak & Eksport Emel Kajian Dwi-Lampiran (`.PNG` + `.CSV`) (`TripAnalyticsJournal`):**
   - Kad sinopsis kompak berbingkai pastel dengan grid metrik `2x2` berikon (serta 4 baris padat berikon vektor pada Android Auto) dan carta bar perbandingan masa/jarak **Laluan Anda vs Cadangan (`Route A / B / C`)**.
   - Butang **`Emel Grafik & Data`** menjana sekeping **Kad Infografik Kajian Resolusi Tinggi (`.PNG`)** bersama **Dataset Perbandingan Lengkap (`.CSV`)** dan melampirkan kedua-duanya serentak ke dalam draf emel pengguna (`Intent.ACTION_SEND_MULTIPLE`).

## Sorotan Keluaran `v3.1.1` (`versionCode = 311`)
1. **Semua Menu Carian & Pilihan Laluan Boleh Dilaras Naik-Turun (`ResizableMapBottomSheet` & `ResizableTopSearchDropdownContainer`):**
   - Setiap menu carian dalam mod aplikasi Android (**Senarai Cadangan Carian & Cip Kategori**, **Koleksi Kesukaan**, **Tempat Kebiasaan**, **Editor Alamat Rumah/Pejabat**, serta **Panel Pin & Pilihan Pelbagai Laluan**) mempunyai pemegang tarik naik-turun (*drag handle*) serta butang saiz pantas (**`Ringkas`** / **`Separuh`** / **`Penuh`**) tanpa menggelapkan atau menutupi keseluruhan skrin peta, termasuk bar header atas responsif untuk telefon beresolusi besar.
   - **Auto-Ringkas Semasa Menggeser Peta:** Sebaik sahaja pengguna menggeser atau meneroka peta 3D dengan jari, panel carian akan melipat ke tahap **`Ringkas`** secara automatik supaya pandangan peta kekal luas.
2. **Penyegerakan Waktu Malam `AUTO_NIGHT` Tepat Mengikut Minit Maghrib & Syuruk JAKIM Setempat:** Pertukaran automatik Mod Gelap & Peta Malam menggunakan waktu Maghrib dan Syuruk rasmi zon GPS JAKIM semasa (termasuk Sabah, Sarawak, dan Semenanjung).

## Sorotan Keluaran `v3.0.0` (`versionCode = 300`)
1. **Peraturan Tepat Waktu Tamat Solat Wajib & Paparan Waktu Imsak (`JakimPrayerTimesRepository` & `PrayerJourneyPlanner`):**
   - **Subuh:** Disertakan maklumat **Waktu Imsak** pada setiap paparan Subuh (Skrin Utama, Navigasi Langsung, Dialog Jadual Penuh & Android Auto), bermula pada waktu Subuh dan **tamat sejurus masuk waktu Syuruk**.
   - **Zohor, Asar, Maghrib & Isyak:** Waktu tamat bagi setiap solat wajib ditetapkan tepat sejurus masuknya waktu solat wajib seterusnya (*Zohor tamat masuk Asar, Asar tamat masuk Maghrib, Maghrib tamat masuk Isyak, dan Isyak tamat masuk Subuh*).
2. **Pil Status Solat Langsung & Dialog Jadual Penuh JAKIM di Skrin Utama (`MainScreenPrayerStatusPill` & `JakimFullPrayerScheduleDialog`):** Memaparkan waktu solat aktif beserta baki masa sebelum tamat waktu tepat di sebelah Kompas Kiblat (dan boleh diketik bila-bila masa untuk melihat kesemua 5 waktu solat wajib lengkap dengan Imsak & Waktu Tamat).
3. **Liputan Tag Carian Menyeluruh 9 Kategori Malaysia (`SearchPrecisionRanker`):** Merangkumi semua jenama Stesen Minyak tanpa bias & Pengecas EV (*Gentari, ChargEV, JomCharge, DC Handal*), Makanan/Waktu Makan (*Hawker, Stall, Gerai, Sarapan/Breakfast, Makanan Tengah Hari/Lunch, Dinner, Supper, Bakeri*), R&R/Parkir/Tandas, Klinik/Pergigian/Farmasi, Bank/ATM/Tabung Haji/Ar-Rahnu, Bengkel/Tayar/Car Wash, Pasaraya/Serbaneka/Dobi, Hotel/Homestay, serta Pengangkutan/Agensi Awam.
4. **Sokongan Tampal Terus Pautan Pendek Google Maps (`maps.app.goo.gl`) Dalam Kotak Carian:** Menghuraikan pautan kongsi Google Maps secara terus dari kotak carian mahupun menu *Share* Android, lengkap dengan butang **`Simpan Lokasi`** (*Tempat Kebiasaan / Kesukaan / Rumah / Pejabat*) & **`Direction To`**.

## Sorotan Keluaran `v2.5.0` (`versionCode = 250`)
1. **Carian Langsung Semasa Menaip (*Live Partial-Typing Search Bar*):** Menyenaraikan cadangan lokasi secara automatik sejurus pengguna mula menaip sebahagian nama destinasi (`>= 2` aksara), disusun mengikut padanan kata kunci & koordinat GPS terdekat dahulu.
2. **Radius Ketat `0 km – 30 km` Bagi Semua Cip Kategori Pantas:** Semua butang kategori pantas (**Makan**, **Stesen Minyak**, **R&R / Parkir**, **Klinik / Hospital**, **Bank / ATM**, dan **Masjid Berdekatan**) dihadkan secara ketat kepada lingkungan **`0 km – 30 km`** dari GPS semasa (manakala **Kesukaan** kekal seluruh Malaysia).
3. **Koleksi "Tempat Kebiasaan" Tanpa Had & Backup Penuh JSON `v3`:** Ikon ke-3 di bar atas (**Tempat Kebiasaan**) menyokong simpanan lokasi rutin tanpa had di samping **Rumah** dan **Pejabat**; kesemuanya termasuk **Kesukaan** disimpan dan dipulihkan terus dalam **Settings Backup v3**.
4. **Papan Tanda `HAD LAJU` Disahkan Sahaja + Zon Perlahan (`15/20/30 km/j`) + Amaran `500 m` Penurunan Kelajuan Mendadak:** Menyembunyikan papan tanda `HAD LAJU` pada jalan yang belum mempunyai data sah; memberi amaran **Zon Sekolah (`30 km/j`)**, **Hospital (`20 km/j`)**, dan **Kediaman (`15–30 km/j`)**, serta amaran awal **`500 m`** apabila memandu laju (`>= 65–70 km/j`) menghampiri kawasan kediaman/perlahan.
5. **Pembelajaran Jalan Baru Belum Dipetakan (`UnplottedRoadLearner` `3–5x` Pemanduan):** Mengesan laluan sah yang belum wujud di atas peta selepas dipandu secara konsisten (`3 hingga 5 kali`), memaparkannya terus di atas peta aplikasi, dan membolehkan perkongsian 1-klik ke repositori GitHub (`community_roads_malaysia.json`).
6. **Mod Pin Manual Atas Peta (`Direction To` & `Simpan Lokasi`):** Butang terapung Pin Manual & tekan-lama peta dengan tindakan segera **`Direction To`** serta **`Simpan Lokasi`** (*Rumah / Pejabat / Tempat Kebiasaan / Kesukaan*).
7. **Mod Gelap Penuh Aplikasi (*Dark Mode*) & Keterlihatan Tinggi Peta Malam (`LaluManaTheme`):** Tema gelap anti-silau (automatik mengikut waktu **Maghrib – Syuruk JAKIM**, atau pilihan Gelap/Cerah) berserta penggalak kontras jalan taman, lebuh raya & nama jalan pada peta malam.

## Kemas Kini Praktikal Musafir Malaysia `v2.0.0 – v2.1.0`
- **Prinsip Ketat Solat Tamam vs Pilihan Musafir (Qasar/Jamak):** Solat Qasar tidak dilaksanakan apabila pengguna berada dalam *Mod Mukim - Solat Tamam*. Apabila perjalanan melepasi jarak dibenarkan (`>= 81 km` / 2 Marhalah), Mod Musafir ditawarkan sebagai pilihan satu ketikan (`Aktifkan Mod Musafir` vs `Tukar ke Solat Tamam`), lengkap dengan *Mod Outstation (<= 3 hari)*, penilaian 3-Zon JAKIM + sandaran astronomi luar talian (`MalaysiaAstronomicalPrayerFallback`), serta direktori 38+ R&R Lebuhraya Sehala & penapisan Masjid Jumaat (`MalaysiaExpresswayRnrRepository`).
- **Enjin Carian Hibrid, 4 Profil Laluan Malaysia & Keselamatan Komuniti:** Menggabungkan *Android Native Google Play Geocoder*, pilihan *BYOK Google Places API*, pangkalan data Peta & Masjid Offline Malaysia (`MalaysiaOfflineMapManager` & `MalaysiaOfflineGazetteer`), 4 profil laluan praktikal Malaysia (`Terpantas & Praktikal`, `Jimat Minyak`, `Kurang Simpang`, `Terdekat / Elak Tol`), pangkalan data Kamera AWAS/AES & *Blackspot* (`MalaysiaSafetyAlertRepository`), serta kestabilan penuh `TextureView` Android Auto & HeadUnit Reloaded (`SafeCarTemplates`).

---

## Ciri-Ciri Utama LaluMana?

### 1. Menu Sistematik "Ikon Tiga Line Mini" & Petikan Ikonik Jalanan
- Kesemua tetapan disusun secara rapi di dalam **Ikon Tiga Line Mini** di penjuru atas kiri kepada 3 kategori utama:
  1. **Tetapan:** *Aktifkan Android Auto*, *Skrin sentiasa ON (On/Off)*, *Gaya Peta OpenStreetMap (Auto Siang/Malam / Cerah / Malam / 3D)*, *Profil Laluan Malaysia*, dan *Trafik Live: ON (lalai ON)*.
  2. **Perjalanan:** *Tetapan Mod Musafir* (Definisi Jarak 2 Marhalah, Jamak Takdim, Jamak Takhir, Qasar), *Kaedah Kekerapan Bacaan Doa*, *Audio Amaran* (*Notifikasi Penuh*, *Amaran sahaja*, *Senyap*), *Kajian & Emel Ringkasan Perjalanan (`.PNG` + `.CSV`)*, serta suis *Ikon "Masjid Berdekatan"*.
  3. **Perihal aplikasi:** Maklumat *Versi `v4.0.0`*, *Dicipta oleh: ajid77*, semakan kemas kini automatik GitHub, dan inspirasi sumber terbuka *Vela Map*.
- **Petikan Ikonik Bawah Skrin:** Memaparkan baris motivasi dalam fon kecil & *italic*: *"Ijazah terbaik datangnya dari jalanan"*.

### 2. Fiqh Musafir Pintar, Laluan Singgah Solat & Doa Memulakan Perjalanan
- **Doa Memulakan Perjalanan Versi Pendek (*Surah Az-Zukhruf 43:13–14*):** Dibacakan oleh 4 pilihan Qari terkenal (**Sheikh Mishary Rashid Alafasy**, **Sheikh Abdurrahman As-Sudais**, **Sheikh Maher Al-Muaiqly**, **Sheikh Saad Al-Ghamdi**) dan kekal dimainkan walaupun Audio Amaran berada pada mod Senyap.
- **Pengesanan Poligon Zon JAKIM Luar Talian & Kompas Kiblat Masa Nyata:** Menggunakan `jakim_zone_boundaries.geojson` dan sensor geomagnetik peranti.

### 3. Live Traffic Jam, Amaran Lebuh Raya & 6 Bar Amaran Pastel Jajaran Kanan
- **Jalur Kesesakan & Amaran Tanda Seru Merah (`!`) 3 Saat (`>= 80 km/j`):** Memberi amaran awal apabila menghampiri trafik sesak teruk di lebuh raya.
- **Segi Tiga Kuning `ALERT` (Semasa Navigasi Aktif):** Membuka 6 bar pil kategori berbingkai pastel di sebelah kanan skrin (*Kemalangan*, *Kenderaan di Bahu Jalan*, *Jalan Rosak / Halangan* [*Lubang*, *Objek*, *Haiwan*], *Polis Speed Trap* [*Nyata*, *Menyorok*], *Jalan Tutup*, dan *Bencana Alam*) tanpa menutup peta utama, lengkap dengan lencongan wajib automatik bagi halangan kritikal.

### 4. Aliran Ketibaan `"Belum Lagi" / "Tamat"` & Sinopsis Kajian Laluan (`.PNG` + `.CSV`)
- Memaparkan kad kecil **"Anda sudah tiba di lokasi"** di tengah skrin dengan pilihan **`Belum Lagi`** (teruskan kiraan jarak/masa dan jejak laluan) atau **`Tamat`** (kunci titik akhir sebenar, pelajari corak laluan pemandu, dan papar kad kompak **Sinopsis Perjalanan** lengkap dengan perbandingan **Laluan Anda vs Route A / B / C** serta eksport emel dwi-lampiran Infografik `.PNG` + Dataset `.CSV`).

### 5. Sokongan Penuh Android Auto & HeadUnit Reloaded (HUR)
- Serasi dengan **HeadUnit Reloaded (HUR)** serta unit skrin kereta **Android Auto** menerusi pembantu **King Installer (`com.android.vending`)**, lengkap dengan pertukaran peta siang/malam automatik, kad HUD ketibaan kompak di tengah peta kereta, dan skrin sinopsis 4 baris berikon vektor.

---

## Muat Turun & Pemasangan APK

1. Buka halaman [**GitHub Releases**](https://github.com/ajid77/lalumana/releases) dan muat turun fail APK daripada keluaran terkini **`v4.0.0`**.
2. Pasang pada peranti Android anda, buka **LaluMana?**, dan benarkan akses **Lokasi (Precise)** serta **Notifikasi**.

### Bina Sendiri Dari Kod Sumber (Build From Source)

```powershell
git clone https://github.com/ajid77/lalumana.git
cd lalumana
.\gradlew.bat assembleDebug assembleRelease
```

Fail APK dijana di:
- Debug: `app/build/outputs/apk/debug/app-debug.apk`
- Release: `app/build/outputs/apk/release/app-release.apk`

---

## Struktur Modul Kod Sumber (`v4.0.0`)

- `app/src/main/java/my/muslimmaps/MainActivity.kt` — Skrin utama Jetpack Compose, carian hibrid & cip POI OpenStreetMap, 6 bar pil pelaporan pastel jajaran kanan + sub-bar meluncur, pengikat penanda aras `Route A/B/C`, dan aliran ketibaan `Belum Lagi` / `Tamat`.
- `app/src/main/java/my/muslimmaps/analytics/TripAnalyticsJournal.kt` — Jurnal perjalanan kajian, pelukis kad infografik resolusi tinggi `.PNG` (`Canvas`), penjana dataset perbandingan laluan `.CSV`, dan penghantar emel dwi-lampiran (`ACTION_SEND_MULTIPLE`).
- `app/src/main/java/my/muslimmaps/report/CommunityHazardRepository.kt` — Definisi 6 kategori insiden rasmi `v3.5.0`, sub-ikon khusus (`Lubang`, `Objek`, `Haiwan`, `Nyata`, `Menyorok`), dan jambatan penyimpanan kekal bagi laporan `Lubang`.
- `app/src/main/java/my/muslimmaps/ui/` — `LaluManaTheme.kt` (penyelesai waktu siang/malam Maghrib–Syuruk JAKIM & penggalak peta malam), `SystematicMenuDrawer.kt` (menu tiga garisan), `ResizableMapBottomSheet.kt`, dan `V1MajorFeaturesOverlay.kt` (kad ketibaan kompak, kad sinopsis pastel `2x2` + bar perbandingan laluan, speedometer `HAD LAJU` & butang lapisan peta).
- `app/src/main/java/my/muslimmaps/navigation/` — `OpenMapPanel.kt` (peta MapLibre dengan penukaran automatik `AUTO_DAY_NIGHT` dan ikon lampu isyarat laluan terpilih), `RouteModels.kt` (model `SuggestedRouteBenchmark`, `RouteComparisonEntry` & `GuidanceState`), `RouteTrafficSignalRepository.kt` (anggaran lampu isyarat OpenStreetMap untuk profil Kurang Simpang), `HabitualRouteManager.kt` (pembelajaran corak laluan manual pemandu & kiraan perbandingan laluan), `OsrmRoutingRepository.kt`, `RoadSpeedLimitRepository.kt`, `UnplottedRoadLearner.kt`, `YellowCar3DPuck.kt`, `DoaKenderaanManager.kt`, dan `NavigationTrackingService.kt`.
- `app/src/main/java/my/muslimmaps/prayer/` — Algoritma *End-of-Time* `PrayerJourneyPlanner`, pemformat 12 jam `TimeFormat12h`, `MalaysiaAstronomicalPrayerFallback`, `JakimZoneResolver`, dan `JakimPrayerTimesRepository`.
- `app/src/main/java/my/muslimmaps/car/` — Integrasi penuh Android Auto & HUR (`MuslimMapsCarAppService`, `MuslimMapsCarScreen`, `CarMapRenderer`, `CarHudOverlayView`, `CarInProcessNavigator`, `CarIconFactory`, `ReportHazardCarScreen`, `ArrivalAndRerouteCarScreens`, `RoutePreviewCarScreen`, `SearchDestinationCarScreen`, `NearbyMosquesCarScreen`, `PrayerTimesCarScreen`, `CarSettingsScreen`, `SafeCarTemplates`).

---

## Amaran Keselamatan & Penafian Tanggungjawab (Disclaimer)

Aplikasi ini dibangunkan sebagai projek komuniti sumber terbuka di bawah lesen **[GNU General Public License v3.0 (GPL-3.0)](LICENSE)** dan disediakan **"SEBAGAIMANA ADANYA" (*AS-IS*)** tanpa sebarang jaminan ketepatan mutlak data peta, had laju, trafik, atau waktu solat. Tetapkan destinasi sebelum memulakan pemanduan dan sentiasa utamakan papan tanda jalan raya sebenar serta undang-undang jalan raya. Pencipta (**ajid77**) dan para penyumbang kod **tidak bertanggungjawab** atas sebarang kecuaian pemanduan, saman, kemalangan, kehilangan, atau kerosakan harta benda/peranti yang timbul kesan daripada penggunaan aplikasi ini.

> **Pemanduan cara Malaysia. Aplikasi Android dicipta oleh ajid77 dan boleh didownload dari (https://github.com/ajid77/LaluMana) Diinspirasi dari code "Vela Map"**
