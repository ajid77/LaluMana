# LaluMana?

[![Build](https://github.com/ajid77/LaluMana/actions/workflows/android.yml/badge.svg)](https://github.com/ajid77/LaluMana/actions/workflows/android.yml)
[![Latest Release](https://img.shields.io/github/v/release/ajid77/LaluMana?color=16a34a)](https://github.com/ajid77/LaluMana/releases)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-green.svg)](LICENSE)
[![Buy Me a Coffee](https://img.shields.io/badge/Buy%20Me%20a%20Coffee-ajid1977v-FFDD00?logo=buy-me-a-coffee&logoColor=000000)](https://buymeacoffee.com/ajid1977v)

**Aplikasi navigasi Android & Android Auto khas untuk pemandu dan musafir Muslim di Malaysia.**  
Dibina berasaskan **Google Maps SDK** dengan penghalaan pintar **OSRM / Valhalla / Google Routes v2**, **LaluMana? v5.6.0** menggabungkan ketepatan peta moden bersama amaran keselamatan jalan raya Malaysia (kamera **AWAS/AES** berikon kamera ikonik di atas laluan sebenar, kamera lampu merah, titik kemalangan, zon banjir) dan keperluan ibadah perjalanan harian — daripada waktu solat **JAKIM**, kompas **Kiblat**, doa kenderaan, sehinggalah carian **Masjid & Surau R&R** berhampiran laluan.

---

## Paparan Android Phone & Android Auto

<table>
  <tr>
    <td align="center" width="50%">
      <img src="docs/images/lalumana-phone-layout.png" alt="Paparan LaluMana? pada Android Phone" /><br />
      <sub><b>Android Phone</b> — Peta 3D Google Maps, Amaran AWAS, Waktu Solat, Kiblat & Navigasi Malam</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/images/lalumana-android-auto-layout.png" alt="Paparan LaluMana? pada Android Auto" /><br />
      <sub><b>Android Auto & HeadUnit Reloaded</b> — Paparan Infotainmen Kereta, Kereta Kuning 3D & HUD Keselamatan</sub>
    </td>
  </tr>
</table>

---

## Apa Itu LaluMana? & Falsafah Projek

Kebanyakan aplikasi navigasi sedia ada dibina untuk pasaran global — ia sering penuh dengan iklan, paparan trafik yang berserabut pada setiap lorong kecil, tiada waktu solat atau arah kiblat, dan tidak memberi fokus kepada tabiat pemanduan serta laluan lebuh raya di Malaysia.

**Falsafah LaluMana?** bertunjangkan 4 prinsip utama:

1. **Selamat & Tenang di Jalan Raya:** Mengurangkan risiko **saman kamera had laju** dan **kemalangan** melalui amaran awal yang hanya bersuara apabila perlu (peka terhadap kelajuan sebenar kenderaan), tanpa mengganggu fokus pemandu.
2. **Ibadah & Musafir Diutamakan:** Pemandu Muslim di Malaysia tidak perlu bertukar-tukar aplikasi untuk menyemak masuk waktu solat **JAKIM**, mencari **Masjid / Surau R&R** di sepanjang lebuh raya, atau menentukan arah **Kiblat** ketika berhenti rehat.
3. **Paparan Bersih, Tidak Serabut:** Aliran trafik hanya ditonjolkan pada **laluan aktif anda** (biru untuk lancar, jingga untuk perlahan, merah untuk sesak teruk) dengan peralihan automatik siang/malam mengikut waktu **Maghrib dan Syuruk** tempatan.
4. **Privasi, Komuniti & Tanpa Iklan:** 100% bebas iklan dan penjejakan komersial. Lokasi peribadi kekal di peranti sahaja, manakala laporan bahaya jalan dan lokasi surau dibina bersama komuniti pemandu Malaysia.

---

## Kekuatan Utama LaluMana? (`v5.1.0`)

### 1. Enjin Peta Google Maps SDK + Aliran Trafik Bersih
- **Bangunan 3D & Pelan Dalaman:** Paparan terperinci (`isBuildingsEnabled`, `isIndoorEnabled`) serta mod **Satelit Hibrid** untuk mengenal pasti simpang, R&R, dan bangunan dengan tepat.
- **Trafik Fokus Laluan Aktif:** Semasa navigasi, peta sekeliling kekal bersih daripada garisan hijau/merah yang berserabut — hanya segmen perlahan (`#F59E0B`) dan sesak (`#EF4444`) di atas laluan anda ditonjolkan.
- **Penghalaan Fleksibel:** Menyokong OSRM/Valhalla secara percuma serta **Google Routes API v2** untuk anggaran masa ketibaan (ETA) dan lencongan trafik masa nyata.

### 2. Sistem Kamera AWAS/AES & Amaran 2-Peringkat Peka-Kelajuan
- **55+ Lokasi Kamera & Zon Berisiko Malaysia:** Merangkumi kamera **AWAS / AES JPJ**, **Kamera Lampu Isyarat Merah (`RLC`)**, **Kamera Trafik (`CAM`)**, **Zon Mudah Banjir (`BJR`)**, dan **Kawasan Kerap Kemalangan (`!`)**.
- **Ikon Bulat Berkod Warna + Angka Had Laju:** Kamera AWAS memaparkan terus angka had laju (`110`, `90`, `80`) dengan bulatan zon amaran **500 m** apabila dizum dekat (`zoom >= 11.5f`).
- **Amaran Suara Bahasa Melayu 2-Peringkat + Spotify Ducking:**
  - **Peringkat 1 (≤800 m):** Notis awal jarak, jenis kamera, dan had laju (muzik Spotify/YouTube Music diperlahankan seketika secara automatik).
  - **Peringkat 2 (≤300 m, HANYA jika melebihi had laju):** Bunyi *chime* + amaran tegas *"Amaran! Kurangkan kelajuan..."* — jika anda sudah memandu di bawah had laju, aplikasi kekal senyap dan tidak mengganggu.
- **Penapisan Arah Perjalanan:** Amaran hanya dicetuskan untuk kamera yang menghala ke arah pemanduan anda (bukan lorong bertentangan lebuh raya).

### 3. Keperluan Musafir & Ibadah Dalam Satu Skrin
- **Waktu Solat JAKIM & Sandaran Astronomi:** Paparan waktu solat mengikut zon Malaysia beserta kiraan luar talian apabila tiada liputan internet.
- **Perancang Solat Musafir & Pit-Stop:** Mengira sama ada anda sempat tiba di destinasi sebelum tamat waktu solat (termasuk panduan Jamak/Qasar) dan mencadangkan Masjid/Surau R&R di laluan.
- **Kompas Kiblat & Doa Kenderaan:** Kompas kiblat terbina terus di skrin telefon dan HUD Android Auto, berserta bacaan Doa Naik Kenderaan.

### 4. Android Auto & HeadUnit Reloaded (*Plug & Drive*)
- Menyokong skrin infotainmen kereta termasuk **HeadUnit Reloaded (HUR)** dengan susun atur HUD khas ([`CarHudOverlayView`](app/src/main/java/my/muslimmaps/car/CarHudOverlayView.kt)), penanda **Kereta Kuning 3D**, carian destinasi, kad waktu solat, dan butang lapor pantas bahaya jalan.

### 5. Laporan Komuniti Masa Nyata (Supabase) & Sumbangan OpenStreetMap
- **Lapor Insiden 2-Ketikan (`⚠️`):** Kongsi **Kemalangan**, **Kenderaan Rosak di Bahu Jalan**, **Objek di Jalan**, **Banjir**, **Kerja Jalan**, dan **Penutupan Lorong** terus ke **Supabase** untuk amaran sehaluan pemandu lain.
- **Sumbang Surau ke OpenStreetMap:** Memudahkan komuniti memetakan surau R&R, pejabat kerajaan, dan pusat beli-belah yang sering tiada dalam peta komersial.

---

## Kelebihan LaluMana? Berbanding Aplikasi Navigasi Lain

| Ciri / Keperluan | LaluMana? (`v5.1.0`) | Google Maps | Waze |
| :--- | :--- | :--- | :--- |
| **Peta Terperinci & Bangunan 3D** | ✅ Google Maps SDK | ✅ Google Maps | ⚠️ Asas |
| **Kamera AWAS/AES & Had Laju Malaysia** | ✅ 55+ lokasi + angka had laju di ikon | ⚠️ Terhad | ✅ Ada |
| **Amaran Suara Peka-Kelajuan (2-Peringkat)** | ✅ Bunyi tegas hanya jika laju > had | ❌ Umum sahaja | ⚠️ Bunyi setiap kamera |
| **Aliran Trafik Tidak Serabut (Fokus Laluan)** | ✅ Hanya segmen sesak pada laluan | ❌ Semua jalan diwarnakan | ⚠️ Banyak ikon sosial |
| **Waktu Solat JAKIM, Kiblat & Surau R&R** | ✅ Terbina dalam navigasi & Android Auto | ❌ Tiada | ❌ Tiada |
| **Mod Malam Automatik Maghrib–Syuruk** | ✅ Ikut waktu tempatan Malaysia | ⚠️ Ikut jam / sistem | ⚠️ Ikut jam / sistem |
| **Iklan & Gangguan Komersial** | ✅ Tiada iklan sepenuhnya | ⚠️ Tempat tajaan | ❌ Banyak iklan pop-up |

---

## Praktikaliti: Elak Saman, Elak Kemalangan & Corak Pemanduan Terbaik

- **Mengelak Saman Tanpa Rasa Cemas:** Dengan ikon nombor had laju (`110`, `90`, `80`) yang jelas di peta serta amaran suara peringkat kedua hanya apabila melebihi had laju, pemandu sentiasa peka sebelum memasuki zon kamera AWAS atau kamera lampu merah tanpa perlu sentiasa melihat meter kelajuan.
- **Mengurangkan Risiko Kemalangan:** Amaran awal titik *blackspot* kemalangan, zon banjir ketika hujan, kenderaan berhenti di bahu jalan, dan amaran nyahpecutan mendadak membantu pemandu mengekalkan jarak selamat dan kelajuan yang stabil.
- **Corak Pemanduan Terbaik Masyarakat Malaysia:** Menggalakkan pemanduan berhemah, berhenti rehat tepat pada waktunya di R&R atau masjid/surau untuk solat, dan mengurangkan keletihan perjalanan jauh (*balik kampung* / kerja luar daerah).

---

## Perancangan Masa Hadapan (*Roadmap*)

1. **Pengesahan Komuniti 1-Ketikan di Skrin Navigasi & Android Auto:** Butang pantas *"Masih ada / Sudah tiada"* apabila menghampiri insiden kemalangan atau kenderaan rosak supaya data trafik komuniti sentiasa segar.
2. **Perluasan Pangkalan Data Kamera Lampu Merah (`RLC`) & CCTV Trafik Bandar:** Menambah koordinat kamera persimpangan di Lembah Klang, Pulau Pinang, Johor Bahru, dan bandar utama lain.
3. **Cadangan Pit-Stop R&R & Solat Pintar Automatik:** Pemberitahuan proaktif apabila waktu solat hampir tamat di pertengahan perjalanan jauh beserta jarak ke surau R&R terdekat di hadapan.
4. **Road Learner Komuniti (Jalan Kampung & Akses Terhad):** Memperhalusi perkongsian laluan pintas luar bandar serta status akses jalan persendirian/berpalang melalui Supabase.
5. **Penerbitan Rasmi Google Play Store (Internal Testing → Public Release):** Memudahkan pemasangan automatik di telefon tanpa perlu *sideload* APK untuk pengguna Android Auto.

---

## Bermula & Bina Dari Kod Sumber

1. Muat turun fail APK terkini (`LaluMana-v5.1.0-release.apk` atau `debug`) daripada halaman [GitHub Releases](https://github.com/ajid77/LaluMana/releases).
2. Berikan kebenaran lokasi untuk navigasi, amaran kamera AWAS, dan waktu solat setempat.
3. *(Untuk pembangun)* Salin `maps.properties.example` kepada `secrets.properties`, masukkan `MAPS_API_KEY` anda, dan bina menggunakan JDK 17/21:

```powershell
git clone https://github.com/ajid77/LaluMana.git
cd LaluMana
.\gradlew.bat :app:assembleDebug --no-daemon
```

---

## Sumbangan, Seni Bina & Nota Penting

- Baca [Panduan Menyumbang](CONTRIBUTING.md), [Gambaran Seni Bina](docs/ARCHITECTURE.md), dan [Dasar Privasi](PRIVACY.md).
- Lihat [CHANGELOG.md](CHANGELOG.md) untuk sejarah keluaran penuh. Versi semasa: **5.6.0** (`versionCode 560`, ditetapkan dalam [app/build.gradle.kts](app/build.gradle.kts)).
- **Penafian Keselamatan:** Data peta, trafik, had laju, dan waktu solat mungkin berubah. Sentiasa patuhi papan tanda dan keadaan jalan sebenar; LaluMana? bukan pengganti pertimbangan pemandu.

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
