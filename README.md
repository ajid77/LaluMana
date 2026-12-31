# LaluMana?

[![Build](https://github.com/ajid77/LaluMana/actions/workflows/android.yml/badge.svg)](https://github.com/ajid77/LaluMana/actions/workflows/android.yml)
[![Latest Release](https://img.shields.io/github/v/release/ajid77/LaluMana?color=16a34a)](https://github.com/ajid77/LaluMana/releases/tag/v6.1.1)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-green.svg)](LICENSE)
[![Buy Me a Coffee](https://img.shields.io/badge/Buy%20Me%20a%20Coffee-ajid1977v-FFDD00?logo=buy-me-a-coffee&logoColor=000000)](https://buymeacoffee.com/ajid1977v)

**Aplikasi navigasi Android & Android Auto khas untuk pemandu dan musafir Muslim di Malaysia.**  
Dibina berasaskan **Google Maps SDK** (`$0.00` peta asas) dengan penghalaan pintar bebas kos **OSRM & Valhalla**, **LaluMana? v6.1.1** menggabungkan navigasi 3D moden `64°` *look-ahead* bersama amaran keselamatan jalan raya Malaysia (kamera **AWAS/AES** berikon kamera ikonik di atas laluan sebenar, kamera lampu merah, titik kemalangan, cuaca destinasi masa nyata) dan keperluan ibadah perjalanan harian — daripada waktu solat **JAKIM**, kompas **Kiblat**, doa kenderaan, sehinggalah kad **R&R Lebuhraya 1-ketik `Singgah`** serta pangkalan data **Masjid & Surau seluruh Malaysia**.

---

## Paparan Android Phone & Android Auto

<table>
  <tr>
    <td align="center" width="50%">
      <img src="docs/images/lalumana-phone-layout.png" alt="Paparan LaluMana? pada Android Phone" /><br />
      <sub><b>Android Phone (v6.1.1)</b> — Peta 3D Google Maps 64°, Panduan 3-Lorong, Cuaca Destinasi, Kad R&R 1-Ketik Singgah, Amaran AWAS & Waktu Solat</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/images/lalumana-android-auto-layout.png" alt="Paparan LaluMana? pada Android Auto" /><br />
      <sub><b>Android Auto & HeadUnit Reloaded (v6.1.1)</b> — Pariti Penuh Telefon ↔ Kereta, Kereta Kuning 3D Terkunci Atas Jalan, HUD Solat/Cuaca/R&R & Margin Selamat HUR</sub>
    </td>
  </tr>
</table>

---

## Apa Itu LaluMana? & Falsafah Projek

Kebanyakan aplikasi navigasi sedia ada dibina untuk pasaran global — ia sering penuh dengan iklan, paparan trafik yang berserabut pada setiap lorong kecil, label komersial yang mengganggu tumpuan, tiada waktu solat atau arah kiblat, dan tidak memahami keperluan musafir di lebuh raya Malaysia.

**Falsafah LaluMana?** bertunjangkan 4 prinsip utama:

1. **Selamat & Tenang di Jalan Raya:** Mengurangkan risiko **saman kamera had laju** dan **kemalangan** melalui panduan lorong awal serta amaran suara wanita Bahasa Malaysia yang hanya berbunyi tegas apabila kelajuan melebihi had, tanpa mengganggu fokus pemandu.
2. **Ibadah & Musafir Diutamakan:** Pemandu Muslim di Malaysia tidak perlu bertukar-tukar aplikasi untuk menyemak waktu solat **JAKIM**, mencari **Masjid / Surau** di kawasan tiada liputan, memilih hentian **R&R Lebuhraya sehala**, atau menentukan arah **Kiblat**.
3. **Paparan Bersih, Fokus Pada Selekoh Di Hadapan:** Aliran trafik hanya ditonjolkan pada **laluan aktif anda** (biru untuk lancar, jingga untuk perlahan, merah untuk sesak), label bangunan/kediaman dilembutkan secara visual, dan mod malam bertukar automatik mengikut waktu **Maghrib dan Syuruk** tempatan.
4. **Privasi Tanpa Nama (*Anonymous*), Komuniti & Tanpa Iklan:** 100% bebas iklan komersial. Aplikasi berfungsi penuh secara **Anonymous secara lalai**, dengan pilihan (*opt-in*) log masuk Google Account semata-mata untuk simpanan & pemulihan tetapan automatik (*cloud auto-backup*).

---

## Kekuatan Utama LaluMana? (`v6.1.1`)

### 1. Enjin Peta Google Maps SDK, Kamera 3D `64°` & Aliran Trafik Bersih
- **Perspektif 3D Mendatar & Penguncian Jalan Pintar (`lockToRoutePolyline`):** Enjin `SmoothCarMotionEngine` + `GeoMath.lockToRoutePolyline` menggerakkan **Kereta Kuning 3D** pada `30fps` dengan unjuran tayar tepat di atas garisan jalan berpandukan arah pemanduan (*heading-aware*), sudut kecondongan **`64°`**, dan sasaran pandangan **55 m ke hadapan** supaya kenderaan tidak terbabas ke jejambat/lorong sebelah dan selekoh seterusnya jelas kelihatan.
- **Panduan Lorong Visual (*3-Lane Guidance*) & Suara Awal:** Memaparkan bar lorong visual (`<= 650 m` sebelum simpang, bulatan, atau pusingan-U) berserta panduan suara awal supaya pemandu berada di petak lorong yang betul.
- **Gaya Peta Fokus Pemanduan & Trafik Laluan Aktif:** Gaya peta siang (`map_style_day.json`) dan malam (`map_style_night.json`) melembutkan teks bangunan/kawasan kediaman serta mematikan garisan trafik jalan sekeliling semasa memandu — hanya segmen perlahan (`#F59E0B`) dan sesak (`#EF4444`) di atas laluan anda ditonjolkan.
- **Penghalaan Pintar Pelbagai Enjin (100% Bebas Caj API):** Menggunakan enjin penghalaan **OSRM** dan **Valhalla** secara percuma bersama lapisan trafik laluan aktif masa nyata tanpa sebarang caj tersembunyi Google Cloud Routes/Places.

### 2. Sistem Kamera AWAS/AES Ikonik, Cuaca Destinasi & Suara Wanita Bahasa Malaysia
- **55+ Lokasi Kamera & Zon Berisiko Malaysia:** Merangkumi kamera **AWAS / AES JPJ** (dijajarkan tepat di atas lebuh raya PLUS, ELITE, Guthrie, LPT, dll.), **Kamera Lampu Isyarat Merah (`RLC`)**, **Kamera Trafik (`CAM`)**, **Zon Mudah Banjir (`BJR`)**, dan **Kawasan Kerap Kemalangan (`!`)**.
- **Ikon Siluet Kamera Ikonik + Angka Had Laju:** Memaparkan ikon kamera perangkap had laju yang jelas bersama angka had laju (`110`, `90`, `80`) dan bulatan zon amaran **500 m**.
- **Suara Pembantu Wanita Bahasa Malaysia 2-Peringkat + *Audio Ducking*:**
  - **Peringkat 1 (≤ 800 m):** Makluman awal jarak, jenis kamera, dan had laju dalam suara wanita Bahasa Malaysia (`ms-MY`) sambil memperlahankan muzik Spotify/YouTube Music seketika.
  - **Peringkat 2 (≤ 300 m, HANYA jika melebihi had laju):** Bunyi *chime* + amaran tegas *"Amaran! Kurangkan kelajuan..."* — kekal senyap jika anda sudah memandu mengikut had laju.
- **Info Cuaca Semasa & Destinasi + Makluman Proaktif:** Pil cuaca ringkas di bahagian atas skrin memaparkan suhu dan cuaca semasa serta destinasi (`📍 31°C Cerah → 🏁 25°C Ribut Petir`) menggunakan Open-Meteo & MET Malaysia, lengkap dengan makluman suara awal jika destinasi sedang dilanda hujan lebat atau ribut petir.

### 3. Ibadah Musafir, Kad R&R Lebuhraya 1-Ketik `Singgah` & Masjid Seluruh Malaysia
- **Kad R&R & Hentian Lebuhraya Sehala (`350 m – 25 km`):** Mengesan R&R lebuh raya yang **sehala** di hadapan anda beserta ringkasan kemudahan (`Surau · Minyak · Makan`). Tekan **`Singgah`** sekali sahaja pada telefon atau Android Auto untuk menambah singgahan R&R tanpa membatalkan destinasi akhir.
- **Waktu Solat JAKIM, Mod Musafir & Peringatan Suara `≤ 30 Minit`:** Menilai secara langsung sama ada anda sempat tiba sebelum tamat waktu solat (menyokong mod Mukim Tamam, Jamak Takdim, Jamak Takhir & Qasar) serta memberi peringatan suara mesra sekali sahaja apabila baki waktu solat tinggal `≤ 30 minit`.
- **Pangkalan Data Masjid & Surau Seluruh Malaysia Automatik:** Menyegerakkan semua lokasi Masjid, Surau, dan Musolla merentas 5 zon seluruh Malaysia (Semenanjung, Sabah, Sarawak & Labuan) secara automatik di latar belakang untuk carian luar talian.
- **Kompas Kiblat & Doa Menaiki Kenderaan:** Terbina terus pada skrin utama telefon dan HUD kereta.

### 4. Penyelarasan Penuh Android Auto & HeadUnit Reloaded (HUR)
- **Pariti Penuh Telefon ↔ Skrin Kereta:** Paparan [`CarHudOverlayView`](app/src/main/java/my/muslimmaps/car/CarHudOverlayView.kt) dan [`CarMapRenderer`](app/src/main/java/my/muslimmaps/car/CarMapRenderer.kt) diselaraskan sepenuhnya dengan versi telefon — merangkumi kad undur waktu solat langsung, pin masjid berdekatan automatik, pil cuaca & R&R, banner merah `AWAS`, panduan lorong, serta kamera 3D `64°`.
- **Kestabilan Khas HUR & Flyover GPS:** Dilengkapi margin selamat *overscan* automatik untuk skrin **HeadUnit Reloaded (HUR)**, peralihan Sinopsis Perjalanan yang stabil apabila tiba di destinasi, serta pemulihan isyarat GPS pintar (`≤ 120 m`) selepas keluar dari bawah jejambat (*flyover*).

### 5. Komuniti Tanpa Nama (Supabase), Cloud Auto-Backup & Diagnostik Tanpa ADB
- **Laporan Komuniti Sehaluan (`⚠️`):** Kongsi dan sahkan insiden **Kemalangan**, **Kenderaan di Bahu Jalan**, **Objek/Halangan**, **Banjir**, **Kerja Jalan**, dan **Jalan Ditutup** secara tanpa nama melalui **Supabase**.
- **Log Masuk Google Pilihan (*Opt-in*) & Auto-Backup Awan:** Simpan dan pulihkan semua tetapan, lokasi Rumah/Pejabat, Tempat Kebiasaan, Lokasi Kesukaan/Peribadi, serta Jurnal Perjalanan secara automatik ke Supabase apabila menukar telefon (atau eksport fail `.json` secara manual).
- **Log Diagnostik Tanpa ADB & Penyemak Sijil SHA-1:** Perakam log tempatan (`DiagnosticLogRecorder`) memudahkan eksport laporan ralat/GPS/HUR terus dari menu pada peranti yang dikunci akses ADB oleh telco, lengkap dengan paparan cap jari **SHA-1** (`AppSignatureInspector`) dan sokongan **Release Keystore**.

---

## Kelebihan LaluMana? Berbanding Aplikasi Navigasi Lain

| Ciri / Keperluan | LaluMana? (`v6.1.1`) | Google Maps | Waze |
| :--- | :--- | :--- | :--- |
| **Peta Terperinci, Bangunan 3D & Perspektif 64°** | ✅ Google Maps SDK + Label Dilembutkan | ✅ Google Maps | ⚠️ Asas |
| **Kamera AWAS/AES Ikonik & Had Laju Malaysia** | ✅ 55+ lokasi di atas jalan + had laju | ⚠️ Terhad | ✅ Ada |
| **Amaran Suara Wanita BM Peka-Kelajuan (2-Peringkat)** | ✅ Tegas hanya jika laju > had | ❌ Umum sahaja | ⚠️ Bunyi setiap kamera |
| **Kad R&R Lebuhraya Sehala + 1-Ketik `Singgah`** | ✅ Terbina (Telefon & Android Auto) | ❌ Carian manual | ❌ Carian manual |
| **Cuaca Semasa & Destinasi + Suara Proaktif** | ✅ Suhu, status & amaran ribut destinasi | ⚠️ Ikon kecil sahaja | ❌ Tiada |
| **Waktu Solat JAKIM, Kiblat & Masjid Offline Malaysia** | ✅ Automatik seluruh Malaysia & HUR | ❌ Tiada | ❌ Tiada |
| **Aliran Trafik Bersih & Mod Malam Maghrib–Syuruk** | ✅ Fokus laluan aktif & waktu tempatan | ❌ Semua jalan diwarnakan | ⚠️ Banyak ikon sosial |
| **Privasi Anonymous + Cloud Auto-Backup Pilihan** | ✅ Anonymous lalai + Google Sync *opt-in* | ❌ Terikat akaun | ⚠️ Terikat profil iklan |
| **Iklan & Gangguan Komersial** | ✅ 100% Tiada iklan | ⚠️ Pin tajaan | ❌ Banyak iklan *pop-up* |

---

## Praktikaliti: Elak Saman, Elak Kemalangan & Corak Pemanduan Terbaik

- **Mengelak Saman Tanpa Rasa Cemas:** Ikon kamera had laju ikonik (`110`, `90`, `80`) di atas laluan sebenar serta amaran suara peringkat kedua hanya apabila melebihi had laju memastikan pemandu peka sebelum memasuki zon AWAS atau kamera lampu merah.
- **Mengurangkan Risiko Kemalangan:** Panduan 3-lorong awal sebelum simpang, makluman cuaca ribut di destinasi, amaran *blackspot* kemalangan, zon banjir waktu hujan, serta amaran nyahpecutan mendadak membantu pemandu mengekalkan jarak dan lorong selamat.
- **Corak Pemanduan Terbaik Masyarakat Malaysia:** Menggalakkan pemanduan berhemah dengan singgahan rehat & solat tepat pada masanya melalui kad R&R sehala 1-ketik `Singgah`, serta menilai disiplin kelajuan melalui **Sinopsis Perjalanan** di akhir pemanduan.

---

## Perancangan Masa Hadapan (*Roadmap* Selepas `v6.1.1`)

1. **Perluasan Pangkalan Data Kamera Lampu Merah (`RLC`) & Had Laju Bandar:** Menambah liputan kamera persimpangan pihak berkuasa tempatan di seluruh bandar utama Malaysia.
2. **Anggaran Kadar Tol Lebuhraya Malaysia:** Memaparkan anggaran kos tol (Touch 'n Go / RFID) bagi perbandingan laluan bertol lawan laluan bebas tol.
3. **Status Masa Nyata Kemudahan R&R & Parkir Masjid:** Maklum balas pantas komuniti semasa musim perayaan/waktu puncak (contohnya R&R penuh, penutupan sementara surau, atau kesesakan keluar masuk).
4. **Pemerkasaan Enjin *Road Learner* Luar Bandar:** Memperluas perkongsian jalan kampung baharu dan status akses laluan komuniti melalui Supabase.
5. **Penerbitan Google Play Store (*Internal Testing → Production*):** Pengedaran rasmi menggunakan sijil tandatangan produksi penuh untuk pemasangan terus ke semua peranti Android Auto.

---

## Bermula & Bina Dari Kod Sumber

1. Muat turun fail APK terkini (`LaluMana-v6.1.1-release.apk` atau `LaluMana-v6.1.1-debug.apk`) daripada halaman [GitHub Releases v6.1.1](https://github.com/ajid77/LaluMana/releases/tag/v6.1.1).
2. Berikan kebenaran lokasi untuk navigasi 3D, amaran kamera AWAS, cuaca koridor, dan waktu solat setempat (pangkalan data Masjid & Surau seluruh Malaysia akan disegerakkan secara automatik di latar belakang).
3. *(Untuk pembangun)* Salin `maps.properties.example` kepada `secrets.properties`, masukkan `MAPS_API_KEY` (serta opsyenal `GOOGLE_WEB_CLIENT_ID` untuk Cloud Auto-Backup dan `RELEASE_STORE_FILE` untuk tandatangan produksi), kemudian bina menggunakan JDK 17/21:

```powershell
git clone https://github.com/ajid77/LaluMana.git
cd LaluMana
.\gradlew.bat :app:assembleDebug --no-daemon
```

---

## Sumbangan, Seni Bina & Nota Penting

- Baca [Panduan Menyumbang](CONTRIBUTING.md), [Gambaran Seni Bina](docs/ARCHITECTURE.md), dan [Dasar Privasi](PRIVACY.md).
- Lihat [CHANGELOG.md](CHANGELOG.md) untuk nota keluaran rasmi. Versi mutakhir: **6.1.1** (`versionCode 611`, ditetapkan dalam [app/build.gradle.kts](app/build.gradle.kts)).
- **Penafian Keselamatan:** Data peta, trafik, cuaca, had laju, dan waktu solat mungkin berubah. Sentiasa patuhi papan tanda dan keadaan jalan sebenar; LaluMana? bukan pengganti pertimbangan pemandu.

---

## Sokong Pembangunan

Jika LaluMana? membantu perjalanan harian atau musafir anda, anda boleh menyokong pembangunan projek sumber terbuka ini melalui **Buy Me a Coffee**:

<p align="center">
  <a href="https://buymeacoffee.com/ajid1977v">
    <img src="https://img.shields.io/badge/Buy%20Me%20a%20Coffee-Sokong%20LaluMana%3F-FFDD00?style=for-the-badge&logo=buy-me-a-coffee&logoColor=000000" alt="Buy Me a Coffee" />
  </a>
  <br /><br />
  <a href="https://buymeacoffee.com/ajid1977v">
    <img src="docs/images/buymeacoffee-qr.jpg" alt="Kod QR Buy Me a Coffee - ajid1977v" width="180" />
  </a>
  <br />
  <sub>Imbas kod QR atau lawati <a href="https://buymeacoffee.com/ajid1977v">buymeacoffee.com/ajid1977v</a></sub>
</p>
