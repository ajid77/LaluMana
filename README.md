# LaluMana?

[![Build](https://github.com/ajid77/LaluMana/actions/workflows/android.yml/badge.svg)](https://github.com/ajid77/LaluMana/actions/workflows/android.yml)
[![Latest Release](https://img.shields.io/github/v/release/ajid77/LaluMana?color=16a34a)](https://github.com/ajid77/LaluMana/releases)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-green.svg)](LICENSE)
[![Buy Me a Coffee](https://img.shields.io/badge/Buy%20Me%20a%20Coffee-ajid1977v-FFDD00?logo=buy-me-a-coffee&logoColor=000000)](https://buymeacoffee.com/ajid1977v)

**Aplikasi navigasi Android & Android Auto untuk pemandu Muslim di Malaysia.**  
Dibina berasaskan **Google Maps SDK**, **LaluMana? v5.0.0** menggabungkan paparan peta terperinci (bangunan 3D, pelan dalaman, trafik langsung, dan mod satelit) bersama keperluan musafir Malaysia — daripada waktu solat JAKIM dan arah kiblat, amaran kamera AWAS/speedtrap, sehinggalah sumbangan komuniti lokasi Masjid, Surau R&R, dan laporan jalan masa nyata.

<table>
  <tr>
    <td align="center" width="50%">
      <img src="docs/images/lalumana-phone-layout.png" alt="Paparan LaluMana? pada telefon" /><br />
      <sub><b>Paparan Telefon</b> — Google Maps 3D, Carian POI & Navigasi Malam</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/images/lalumana-android-auto-layout.png" alt="Paparan LaluMana? pada Android Auto" /><br />
      <sub><b>Paparan Android Auto</b> — Infotainment & HeadUnit Reloaded</sub>
    </td>
  </tr>
</table>

---

## Falsafah Projek

- **Navigasi Terperinci & Fokus Pemandu:** Paparan **Google Maps SDK** siang dan malam (mengikut waktu Maghrib/Syuruk Malaysia) lengkap dengan bangunan 3D, trafik langsung, serta susun atur *lower-third* di telefon, Android Auto, dan HeadUnit Reloaded.
- **Keperluan Musafir Malaysia Diutamakan:** Waktu solat JAKIM (berserta kiraan astronomi tempatan apabila luar talian), kompas kiblat, dan kemudahan mencari tempat solat berhampiran laluan sentiasa tersedia tanpa perlu bertukar aplikasi.
- **Dari Komuniti, Untuk Komuniti:** Pengguna digalakkan memetakan surau kecil yang sering terlepas pandang — seperti surau di R&R, pejabat kerajaan, pusat beli-belah, dan stesen minyak — serta berkongsi laporan jalan berbahaya melalui Supabase.
- **Privasi & Kawalan Penuh (Tanpa Iklan):** Tiada iklan dan tiada penjejakan komersial. **Lokasi Peribadi** kekal di peranti sahaja.

---

## Ciri-Ciri Utama

### Navigasi & Trafik (Telefon & Android Auto)
- **Peta Google Maps SDK (3D & Satelit):** Paparan jalan, bangunan 3D (`isBuildingsEnabled`), pelan dalaman (`isIndoorEnabled`), dan mod satelit hibrid beserta pilihan penghalaan OSRM/Valhalla dan **Google Routes API v2**.
- **Trafik Langsung, Kesesakan & Lencongan:** Lapisan trafik langsung Google Maps serta jalur kesesakan (`SLOW` dan `TRAFFIC_JAM`) di atas laluan aktif pada telefon dan Android Auto, berserta cadangan lencongan pantas.
- **Ikon Kereta Kuning 3D & Amaran AWAS:** Penanda kenderaan 3D animasi lancar, amaran kamera AWAS/AES Malaysia dengan bulatan zon 500m (apabila zum dekat), dan paparan had laju.
- **Android Auto & HeadUnit Reloaded:** Menyokong skrin infotainmen kereta termasuk carian destinasi, paparan HUD (`CarHudOverlayView`), laporan amaran pantas, serta kad waktu solat dan kiblat.
- **Laporan Jalan Komuniti:** Kongsi dan terima amaran kemalangan, halangan, kerja pembaikan jalan, serta zon banjir secara sehaluan di hadapan laluan anda melalui Supabase.

### Ibadah & Perjalanan Musafir
- **Waktu Solat JAKIM & Sandaran Astronomi:** Paparan waktu solat mengikut zon Malaysia beserta pengiraan astronomi luar talian.
- **Kompas Kiblat & Alat Musafir:** Kompas kiblat terbina dan pembantu perjalanan musafir.
- **Carian Masjid & Surau Diperluas:** Cari masjid, surau, *musholla*, *musola*, dan *balaisah* berhampiran atau sepanjang perjalanan dengan sokongan penyegerakan luar talian.

### Peta Komuniti & Sumbangan OpenStreetMap
- **Mod Peta Satelit Hibrid:** Paparan satelit Google Maps untuk mengenal pasti bangunan R&R, kompleks kerajaan, atau premis sebelum menanda lokasi surau.
- **Sumbang POI Tempat Solat ke OpenStreetMap:** Hantar Nota OSM berstruktur untuk Masjid, Surau Diri Jumaat, Surau R&R, Surau Pejabat Kerajaan, Surau Mall/Stesen Minyak, dan Musolla lengkap dengan cadangan tag OSM. Nota yang gagal dihantar ketika luar talian boleh dihantar semula apabila ada sambungan internet. *(Sila tanda lokasi yang anda lihat sendiri atau jelas pada imej.)*

### Privasi & Storan Peranti
- **Lokasi Peribadi (Peranti Sahaja):** Simpan lokasi persendirian (rumah kampung, kebun, tapak kerja) dengan pin ungu di peta dan carian tempatan. Data ini **tidak** dimuat naik ke Supabase, GitHub, atau OpenStreetMap, dan boleh dieksport sebagai sandaran JSON oleh anda sendiri.
- **Road Learner & Akses Komuniti:** Simpan sampel GPS mentah secara setempat dan kongsi segmen jalan serta status akses (**Jalan Persendirian**, **Perlu Kebenaran**, **Tak Boleh Lalu**) melalui Supabase apabila diaktifkan. Semak [Dasar Privasi](PRIVACY.md) untuk butiran penuh.

---

## Bermula

1. Muat turun fail APK terkini daripada halaman [GitHub Releases](https://github.com/ajid77/LaluMana/releases) atau artifak [GitHub Actions](https://github.com/ajid77/LaluMana/actions).
2. Berikan kebenaran lokasi untuk navigasi, carian tempat berhampiran, dan waktu solat setempat.
3. *(Pilihan)* Masukkan kunci **Google Routes API v2** di menu **Tetapan** jika mahu penghalaan peka-trafik tersuai.

### Bina Dari Kod Sumber

Projek ini menggunakan JDK 17 (atau JDK 21 di CI) dan Android SDK:

```powershell
git clone https://github.com/ajid77/LaluMana.git
cd LaluMana
# Salin maps.properties.example kepada secrets.properties dan masukkan MAPS_API_KEY anda
.\gradlew.bat :app:assembleDebug --no-daemon
```

APK debug akan dijana di `app/build/outputs/apk/debug/app-debug.apk` (untuk pembangunan dan ujian).

---

## Sumbangan, Seni Bina & Nota Penting

- Baca [Panduan Menyumbang](CONTRIBUTING.md) dan [Gambaran Seni Bina](docs/ARCHITECTURE.md) sebelum menghantar *pull request*. Perubahan pada aliran navigasi dan Android Auto perlu disertakan dengan maklumat peranti atau emulator ujian.
- Lihat [CHANGELOG.md](CHANGELOG.md) untuk sejarah keluaran penuh. Versi semasa: **5.0.0** (`versionCode 500`, ditetapkan dalam [app/build.gradle.kts](app/build.gradle.kts)).
- **Penafian Keselamatan:** Data peta, trafik, had laju, dan waktu solat mungkin tidak lengkap atau berubah. Sentiasa patuhi papan tanda dan keadaan jalan sebenar; LaluMana? bukan pengganti pertimbangan pemandu.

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
