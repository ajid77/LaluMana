# Dasar Privasi LaluMana?

**Tarikh semakan: 21 Disember 2026**

LaluMana? ialah aplikasi sumber terbuka. Ciri tertentu memerlukan rangkaian dan boleh menghantar maklumat kepada penyedia perkhidmatan yang berkenaan. Semak kod sumber untuk butiran pelaksanaan semasa.

## Data pada peranti

Aplikasi menggunakan lokasi peranti untuk memusatkan peta, mencari tempat berhampiran, mengira laluan dan memaparkan maklumat perjalanan. Semasa navigasi aktif, lokasi digunakan oleh perkhidmatan navigasi latar hadapan. Kegemaran, sejarah carian, tetapan dan data perjalanan disimpan secara setempat. Sandaran JSON yang dimulakan pengguna boleh mengandungi sebahagian data tersebut; simpan dan kongsi fail sandaran dengan berhati-hati.

## Permintaan rangkaian

- Peta dan maklumat OpenStreetMap dihantar atau diminta daripada penyedia jubin, geokod dan penghalaan yang digunakan oleh aplikasi. Permintaan carian atau laluan boleh mendedahkan teks carian atau titik perjalanan kepada penyedia itu.
- Jika pengguna mengaktifkan geokoder Android atau memasukkan kunci Google Places sendiri, pertanyaan lokasi boleh dihantar kepada perkhidmatan Google. Kunci API yang dimasukkan disimpan dalam tetapan aplikasi. Pengguna perlu mengurus sekatan dan pengebilan kunci tersebut melalui akaun Google mereka.
- Laporan komuniti dihantar ke projek Supabase yang dikonfigurasi dalam binaan. Apabila penyegerakan digunakan, aplikasi mencipta sesi tanpa nama dan menghantar kategori laporan, koordinat, masa serta pengesahan laporan. Identiti sesi disimpan pada peranti untuk kegunaan seterusnya. Dasar pangkalan data menetapkan had laporan dan satu pengesahan bagi setiap identiti untuk setiap laporan.
- Aplikasi boleh mengambil data amaran atau jalan komuniti daripada repositori GitHub dan menyemak keluaran aplikasi.

Penyedia rangkaian boleh menerima alamat IP dan metadata sambungan biasa. LaluMana? tidak menjanjikan bahawa semua permintaan adalah tanpa nama.

## Kawalan pengguna

Matikan ciri carian atau penyegerakan yang tidak mahu digunakan, padam data aplikasi untuk membuang data setempat dan sesi yang disimpan, atau nyahpasang aplikasi. Untuk laporan yang telah dihantar, pemadaman aplikasi tidak memadam rekod pelayan. Hubungi penyelenggara repositori jika anda memerlukan bantuan berkaitan rekod tersebut.

## Had dan perubahan

Data komuniti dan peta mungkin tidak tepat atau terkini. Jangan gunakan laporan aplikasi sebagai pengganti papan tanda jalan atau pertimbangan pemanduan. Dasar ini boleh dikemas kini apabila tingkah laku aplikasi atau penyedia perkhidmatan berubah; tarikh semakan di atas menunjukkan tarikh dokumen ini disunting.
