# LaluMana?

[![Build](https://github.com/ajid77/lalumana/actions/workflows/android.yml/badge.svg)](https://github.com/ajid77/LaluMana/actions/workflows/android.yml)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-green.svg)](LICENSE)

**Navigasi untuk perjalanan di Malaysia, dengan sokongan Android Auto dan alat perjalanan Muslim.** LaluMana? menggunakan MapLibre dan data OpenStreetMap, serta menyediakan carian tempat, pilihan laluan, laporan jalan komuniti, waktu solat JAKIM dan alat perjalanan musafir.

![Paparan LaluMana? pada telefon](docs/images/lalumana-phone-layout.png)

[Lihat paparan Android Auto](docs/images/lalumana-android-auto-layout.png).

# LaluMana?

[![Build](https://github.com/ajid77/lalumana/actions/workflows/android.yml/badge.svg)](https://github.com/ajid77/LaluMana/actions)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-green.svg)](LICENSE)

**Navigasi untuk perjalanan di Malaysia, dengan sokongan Android Auto dan alat perjalanan Muslim.** LaluMana? menggunakan MapLibre dan data OpenStreetMap, serta menyediakan carian tempat, pilihan laluan, laporan jalan komuniti, waktu solat JAKIM dan alat perjalanan musafir.

![Paparan LaluMana? pada telefon](docs/images/lalumana-phone-layout.png)

[Lihat paparan Android Auto](docs/images/lalumana-android-auto-layout.png).

## Bermula

Muat turun APK daripada [GitHub Releases](https://github.com/ajid77/LaluMana/releases). Berikan akses lokasi apabila diperlukan untuk mencari tempat dan menavigasi. Semak [Dasar Privasi](PRIVACY.md) untuk mengetahui penggunaan data lokasi, carian dan laporan komuniti.

Untuk membina APK debug daripada kod sumber, gunakan JDK 17 (atau JDK 21 di CI) dan Android SDK yang diperlukan oleh projek:

```powershell
git clone [https://github.com/ajid77/LaluMana.git](https://github.com/ajid77/LaluMana.git)
cd LaluMana
.\gradlew.bat :app:assembleDebug --no-daemon

## Bermula

Muat turun APK daripada [GitHub Releases](https://github.com/ajid77/LaluMana/releases). Berikan akses lokasi apabila diperlukan untuk mencari tempat dan menavigasi. Semak [Dasar Privasi](PRIVACY.md) untuk mengetahui penggunaan data lokasi, carian dan laporan komuniti.

Untuk membina APK debug daripada kod sumber, gunakan JDK 21 dan Android SDK yang diperlukan oleh projek:

```powershell
git clone https://github.com/ajid77/LaluMana.git
cd LaluMana
.\gradlew.bat :app:assembleDebug
```

APK debug berada di `app/build/outputs/apk/debug/app-debug.apk`. Binaan ini untuk pembangunan dan ujian; ia bukan pakej keluaran bertandatangan untuk edaran stabil.

## Fungsi utama

- Peta MapLibre berasaskan OpenStreetMap dan pilihan laluan untuk pemanduan di Malaysia.
- Android Auto dan HeadUnit Reloaded.
- Waktu solat JAKIM, kompas kiblat dan perancangan perjalanan musafir.
- Laporan komuniti untuk kemalangan, halangan dan keadaan jalan.
- Cadangan destinasi ikut waktu rutin (hari bekerja untuk perjalanan ke pejabat), amaran pembaikan jalan dan laporan amaran dengan lokasi serta arah pemanduan ketika butang amaran ditekan.
- Tempat kegemaran, tempat rutin dan eksport ringkasan perjalanan.
- Road Learner berkongsi segmen jalan yang diperhatikan dan tag akses komuniti melalui Supabase apabila pangkalan data road-community dipasang.

### Laporan jalan komuniti

Road Learner menyimpan sampel GPS pada peranti dan berkongsi segmen jalan yang dipermudahkan. Tag akses komuniti yang disokong ialah **Jalan Persendirian**, **Perlu Kebenaran**, dan **Tak Boleh Lalu**. Laporan dan segmen dikongsi melalui Supabase; semak [Dasar Privasi](PRIVACY.md) sebelum mengaktifkan penyegerakan. Skrin telefon dan Android Auto mengekalkan aliran berasingan yang sesuai dengan ruang dan kawalan setiap peranti.

Data peta, trafik, had laju dan waktu solat boleh tidak lengkap atau berubah. Patuhi papan tanda dan keadaan jalan sebenar. LaluMana? bukan pengganti pertimbangan pemandu.

## Sumbangan dan seni bina

Baca [Panduan Menyumbang](CONTRIBUTING.md) dan [Gambaran Seni Bina](docs/ARCHITECTURE.md). Perubahan navigasi dan Android Auto perlu diterangkan bersama peranti atau emulator yang digunakan untuk pengesahan.

## Keluaran

Versi semasa: **4.3.1** (`versionCode 431`). Lihat [CHANGELOG](CHANGELOG.md) untuk nota keluaran. Versi aplikasi ditetapkan dalam `app/build.gradle.kts`.
