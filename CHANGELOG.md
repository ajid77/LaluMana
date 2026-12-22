# Nota keluaran

## 4.3.1

- Cadangan destinasi mengikut waktu rutin: Pejabat pada hari bekerja (6:00–9:00 pagi dan 1:30–2:30 petang) dan Rumah pada 4:00–6:00 petang.
- Amaran komuniti hanya diumumkan atau mencetuskan lencongan apabila arah laporan sepadan dengan aliran laluan; laporan lama tanpa arah kekal disokong.
- Menambah jenis amaran **Kerja Pembaikan Jalan**.
- Lokasi dan arah laporan diambil ketika butang segi tiga amaran ditekan, sebelum pemilihan kategori.
- Paparan versi aplikasi menggunakan nombor versi binaan semasa.
- Untuk pemasangan Supabase sedia ada, jalankan semula `supabase/community_reports.sql` bagi menambah sokongan arah laporan dan `ROAD_WORKS`.

## 4.2.0

- Road Learner menyegerakkan segmen jalan yang dipermudahkan melalui Supabase dengan ID klien stabil.
- Status akses komuniti merangkumi `PRIVATE`, `ACCESS_REQUIRED`, dan `NO_ACCESS`; konflik menggunakan status paling ketat.
- Raw trip trace kekal setempat. Penyegerakan jalan berjalan bersama kitaran penyegerakan laporan komuniti.

## 4.0.0

- Profil Kurang Simpang boleh menggunakan kiraan lampu isyarat yang dipetakan dalam OpenStreetMap apabila data tersedia bagi semua laluan calon.
- Laporan komuniti disegerakkan melalui Supabase; laporan boleh disahkan dan luput mengikut tempoh kategori.
- Versi ini mengekalkan ciri navigasi, Android Auto, waktu solat, tema peta automatik dan ringkasan perjalanan yang diterangkan dalam aplikasi.

Untuk keluaran terdahulu, rujuk sejarah commit dan tag pada [GitHub](https://github.com/ajid77/LaluMana/releases).
