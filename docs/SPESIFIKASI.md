# Lempar Teks — Spesifikasi Final MVP

Tanggal: 26 Desember 2026
Status: Terkunci untuk implementasi MVP
Nama aplikasi: Lempar Teks
Application ID: `com.lemparteks.app`
Platform: Android native, Kotlin, Android Views bawaan framework. Aplikasi sederhana dan sangat ringan; tampilan cukup bersih dan fungsional, tidak perlu menarik atau mewah.

## 1. Konsep

Lempar Teks adalah jembatan dari teks yang dimasukkan user ke tujuan yang dipilih user melalui Custom Action.

Prinsip inti:

- Input manual. Tidak ada deteksi konten otomatis, AI, scraping, API eksternal, akun, server, atau sinkronisasi cloud.
- User menentukan sendiri seluruh tujuan melalui Custom Action.
- Mendukung URL `https`/`http` dan deep link skema custom aplikasi.
- Penyimpanan lokal. Aplikasi ringan, cepat, dan fungsional.
- Action bawaan hanya satu: Google.
- Marketplace (Shopee, Tokopedia, Lazada, dan lain-lain) bukan preset bawaan. User menambahkannya sendiri sebagai Custom Action.

## 2. Alur Utama

1. User membuka Lempar Teks dari launcher, Android Sharesheet, atau menu seleksi teks.
2. Jika dibuka dari Sharesheet/seleksi teks, aplikasi TIDAK masuk ke Dashboard: muncul kartu input melayang di tengah layar yang default-nya kosong, dengan grid aksi aktif (2 per baris) langsung di bawah input. Link dari share hanya dipakai jika tombol "Gunakan Link" ditekan. Back menutup aplikasi kembali ke aplikasi asal; selesai membuka tujuan juga menutup aplikasi.
3. User mengetik, menempel, atau mengedit teks.
4. User langsung mengetuk satu aksi aktif di grid bawah input. Tidak ada tombol GO, tidak ada tombol Batal, tidak ada langkah picker terpisah.
5. Lempar Teks mengganti placeholder pada template, memvalidasi hasil, lalu membuka URL/deep link tujuan.
6. Jika gagal dibuka, tampil pesan kesalahan dan tombol salin URL hasil. Teks input tidak hilang.

## 3. Titik Masuk (Entry Points)

- **Launcher** (`ACTION_MAIN`): halaman input kosong.
- **Sharesheet** (`ACTION_SEND`, `text/plain`): tampilkan kartu input melayang yang default-nya kosong; `EXTRA_TEXT` disimpan dan hanya dimasukkan jika tombol "Gunakan Link" ditekan, lalu ketuk aksi di grid bawah input. Jangan memotong atau menebak isi teks, jangan masuk ke Dashboard, dan jangan langsung ke daftar.
- **Seleksi teks** (`ACTION_PROCESS_TEXT`, `text/plain`): tampilkan kartu input melayang yang default-nya kosong; teks seleksi hanya dimasukkan jika tombol "Gunakan Link" ditekan, lalu ketuk aksi di grid bawah input.

Catatan: share dari aplikasi seperti Instagram sering hanya mengirim URL, bukan caption. Lempar Teks tidak menjanjikan judul atau nama produk terisi otomatis dari link saja.

## 4. Layar

Layar utama: Dashboard (launcher), kartu input melayang (share), Pengaturan (navigasi bawah), dan halaman Aksi Baru/Edit. Semua state di satu Activity, tanpa AlertDialog.

Gaya UI mengikuti referensi user: latar abu terang, kartu putih membulat, tombol utama biru, tile ikon, toggle. Judul/tombol Title Case, deskripsi Sentence case. Kartu melayang ringkas dan pas di tengah layar. Mode gelap mengikuti sistem.

### 4.1 Dashboard

- Kotak input teks multi-baris.
- Grid aksi aktif 2 per baris langsung di bawah input. Ketuk aksi untuk membuka tujuan; jika input kosong, aksi redup dan ketukan menampilkan pesan "Ketik teksnya dulu."
- Tombol "Bersihkan Link": menghapus URL (`http://`/`https://`) dari teks dan merapikan spasi berlebih. Ini pemrosesan teks deterministik, bukan deteksi konten. Berguna untuk teks share marketplace yang campur nama produk, harga, dan link.
- Tombol hapus teks.
- Navigasi bawah 2 halaman: Dashboard dan Pengaturan.
- Teks input harus selamat dari rotasi layar dan process death (simpan di SavedState).
- Aksi bawaan: Google dan YouTube.

### 4.2 Grid Aksi Aktif

- Tampil langsung di bawah input, baik di Dashboard maupun kartu input share. Satu baris berisi 2 aksi.
- Setiap tile berisi ikon, nama, dan label Default/Custom Action, sesuai urutan yang diatur user.
- Ketuk tile untuk langsung membuka tujuan. Cegah double-tap membuka tujuan dua kali.
- Tidak ada tombol GO dan tidak ada tombol Batal di alur utama.

### 4.3 Pengaturan (navigasi bawah)

- Daftar seluruh Action.
- Tambah, edit, dan hapus Action. Hapus meminta konfirmasi.
- Mengatur urutan dengan tombol naik/turun. Drag-and-drop tidak diperlukan.
- Aksi bawaan Google dan YouTube sama-sama bisa diedit, diurutkan, dan dinonaktifkan lewat toggle; tidak bisa dihapus.
- Footer Pengaturan hanya menampilkan versi, format "Versi x.y".
- Tentang aplikasi dan versi.
- Tema mengikuti sistem. Pilihan tema manual ditunda.
- Tombol kembali ke Dashboard.

### 4.4 Dialog Tambah/Edit Action (di dalam Pengaturan)

- Nama Action (wajib).
- Pemilihan ikon dari grid emoji.
- Template URL/deep link (wajib).
- Fallback URL opsional (hanya `https`/`http`), dibuka jika deep link utama gagal.
- Daftar placeholder yang dapat diketuk untuk disisipkan ke template.
- Preview hasil template memakai contoh teks, diperbarui real-time.
- Tombol "Uji Buka" untuk mencoba template dengan teks contoh.
- Tombol Simpan dan Batal. Simpan gagal jika validasi tidak lolos, dengan pesan yang menyebut masalahnya.

## 5. Placeholder Final MVP

Hanya enam placeholder berikut. Placeholder metadata seperti `{tmdbId}`, `{imdbId}`, `{season}`, `{episode}`, `{year}`, `{type}`, `{country}` **tidak didukung** karena tidak ada sumber datanya.

| Placeholder | Definisi |
|---|---|
| `{query}` | Teks input setelah trim spasi di awal/akhir. Mentah, tanpa encoding. Beri peringatan di editor bahwa karakter seperti `&`, `?`, `#`, dan spasi dapat merusak URL. |
| `{encoded}` | Teks input setelah trim, lalu percent-encoding UTF-8. Spasi menjadi `%20`. Karakter unreserved `A-Z a-z 0-9 - . _ ~` tidak di-encode. Ini placeholder yang direkomendasikan untuk kata pencarian. |
| `{slug}` | Huruf kecil, aksen/diakritik dihilangkan (normalisasi NFD), setiap rangkaian karakter bukan alfanumerik diganti satu tanda `-`, tanda `-` di awal/akhir dibuang. |
| `{lowercase}` | Teks setelah trim, seluruhnya huruf kecil (Locale.ROOT). Mentah, tanpa encoding. |
| `{uppercase}` | Teks setelah trim, seluruhnya huruf besar (Locale.ROOT). Mentah, tanpa encoding. |
| `{firstword}` | Kata pertama setelah trim. Mentah, tanpa encoding. |

Aturan parser:

- Setiap placeholder diproses independen. Hasil satu placeholder tidak memengaruhi placeholder lain.
- Placeholder boleh dipakai berulang dan digabung dalam satu template, contoh `https://contoh.com/{slug}?q={encoded}`.
- Nama placeholder case-sensitive dan tanpa spasi: `{ query }` tidak valid.
- Placeholder tidak dikenal menyebabkan template gagal disimpan, dengan pesan menyebut placeholder yang salah.
- Tidak ada escape untuk kurung kurawal literal di MVP. Karakter `{` dan `}` di template hanya untuk placeholder.
- Placeholder tidak bisa dirangkai transformasinya (misalnya encoded dari lowercase) di MVP.

Contoh template:

```text
Google (bawaan)  https://www.google.com/search?q={encoded}
Marketplace      https://shopee.co.id/search?keyword={encoded}
Deep link        contohapp://search?q={encoded}
Slug             https://contoh.com/judul/{slug}
```

## 6. Kebijakan Skema dan Keamanan

Template dan hasil akhir divalidasi sebelum disimpan dan sebelum dibuka.

- **`https` dan `http`**: bebas dibuka. Jika aplikasi tujuan mendukung App Links, Android membuka aplikasinya; jika tidak, dibuka di browser.
- **Diblokir total, tidak bisa disimpan**: `intent`, `file`, `content`, `javascript`, `data`, `blob`, `view-source`, `about`, `chrome`, `filesystem`.
- **Perlu konfirmasi user sebelum dibuka**: `tel`, `sms`, `smsto`, `mailto`, `geo`, `market`, dan semua skema custom aplikasi.
  - Konfirmasi menampilkan skema dan tujuan, contoh: "Action ini akan membuka `contohapp://`. Lanjut?"
  - User dapat memilih "Jangan tanya lagi untuk Action ini". Pilihan itu disimpan per Action (`trustedScheme`).
  - Jika template diedit dan skemanya berubah, status percaya direset.
- Skema harus cocok dengan pola `[a-z][a-z0-9+.-]*` setelah diubah ke huruf kecil. Template mengandung karakter kontrol atau baris baru ditolak.
- Fallback URL hanya boleh `https`/`http`.

Membuka tujuan memakai `Intent(ACTION_VIEW, uri)`. Tangani `ActivityNotFoundException` dan `SecurityException`: jika ada fallback URL, buka fallback; jika tidak, tampilkan pesan gagal dan tombol salin URL hasil.

Deep link tetap berfungsi penuh. Yang dibatasi hanya skema yang dapat memicu aksi berbahaya di perangkat, bukan deep link normal.

## 7. Model Data

Penyimpanan Action memakai **SQLite bawaan Android** melalui `SQLiteOpenHelper`, tanpa Room, demi APK yang sangat ringan. Skemanya hanya satu tabel sederhana, jadi migrasi manual berversi sudah cukup. Pengaturan dan penanda seed awal memakai `SharedPreferences` bawaan, tanpa DataStore. Jangan menyimpan daftar Action sebagai satu blob JSON.

Entitas `CustomAction`:

| Field | Tipe | Catatan |
|---|---|---|
| `id` | Long, auto-generate | Primary key |
| `name` | String | Wajib, tidak kosong |
| `icon` | String | Satu emoji |
| `template` | String | Wajib, lolos validasi placeholder dan skema |
| `fallbackUrl` | String? | Opsional, hanya `https`/`http` |
| `sortOrder` | Int | Urutan tampil; ditukar saat tombol naik/turun ditekan |
| `trustedScheme` | Boolean | User sudah menyetujui skema custom Action ini |
| `isDefault` | Boolean | True hanya untuk Action bawaan Google |
| `createdAt` | Long | Epoch millis |
| `updatedAt` | Long | Epoch millis |

Seed awal: satu Action Google, `https://www.google.com/search?q={encoded}`, hanya dibuat sekali pada instalasi pertama. Jika user menghapusnya, jangan dibuat ulang otomatis; pemulihan hanya lewat tombol di Pengaturan.

## 8. Di Luar Scope MVP

Ditunda ke versi berikutnya, jangan dibangun sekarang:

- Favorit dan sembunyikan Action.
- Duplikasi Action.
- Riwayat teks.
- Ekspor/impor konfigurasi. (Saat dibangun nanti: wajib validasi skema dan konfirmasi daftar Action sebelum impor disimpan.)
- Placeholder metadata dan integrasi API apa pun.
- Placeholder `{url}` dan `{textWithoutUrl}`.
- Ikon dari favicon/internet. Ikon MVP hanya emoji bawaan.
- Akun, cloud, sinkronisasi, browser internal, rekomendasi.

## 9. Teknis

Prioritas teknis: **APK sangat ringan dan cepat dibuka**. Ini aplikasi sederhana, jadi tampilan cukup bersih, jelas, dan fungsional. Tidak perlu animasi, ilustrasi, atau desain yang menarik secara visual.

- Kotlin, single-activity, Android Views bawaan framework (`EditText`, `Button`, `ListView`, `AlertDialog`, `GridView` untuk pilihan emoji).
- Tanpa Jetpack Compose, tanpa Material Components, tanpa AppCompat, tanpa RecyclerView. Tema memakai tema bawaan Android.
- Tanpa library pihak ketiga. Dependensi praktis hanya Kotlin standard library. Hindari AndroidX kecuali benar-benar terpaksa.
- SQLite bawaan (`SQLiteOpenHelper`) untuk Action, `SharedPreferences` untuk pengaturan. Tanpa Room dan DataStore.
- Tanpa font kustom. Ikon aplikasi: huruf L dari kertas lipat bergaris buku dengan garis gerak, putih di atas biru navy `#102250` (logo D, dipilih pengguna 2026-12-27 menggantikan bola kertas), sebagai adaptive icon (foreground WebP ringan di `drawable-nodpi`, background warna, plus monochrome untuk themed icon). Ikon Action memakai emoji sistem.
- Build rilis wajib `minifyEnabled` dan `shrinkResources` aktif (R8). Batasi bahasa resource yang dibundel seperlunya.
- Target ukuran: APK rilis di bawah 2 MB, idealnya di bawah 1 MB. APK debug dari CI akan lebih besar karena tanpa minify; itu normal dan bukan ukuran final.
- `minSdk` 26. `targetSdk` mengikuti versi stabil terbaru saat build.
- Tidak ada izin khusus. Tidak ada akses internet dari aplikasi itu sendiri; membuka URL diserahkan ke aplikasi/browser tujuan.
- Ikon aplikasi dan nama: Lempar Teks. Jangan memakai logo marketplace atau layanan lain di materi Play Store seolah didukung resmi.
- Build dan CI melalui GitHub Actions: push ke `main` menjalankan unit test dan `assembleDebug`, APK tersedia sebagai artifact. APK rilis memerlukan signing key yang disimpan sebagai GitHub Secrets, dibahas terpisah sebelum rilis.

## 10. Pengujian Wajib

Unit test parser dan validasi:

- Input kosong/spasi saja: grid aksi redup, ketukan menampilkan pesan, tidak membuka apa pun.
- `{encoded}` untuk teks berisi spasi, `&`, `?`, `#`, `%`, `+`, emoji, dan aksen.
- `{slug}` untuk tanda baca berurutan, aksen, dan spasi di awal/akhir.
- Placeholder berulang dan gabungan dalam satu template.
- Placeholder tidak dikenal: gagal simpan dengan pesan yang benar.
- Skema terblokir (`intent://`, `file://`, `javascript:`) gagal disimpan.
- Skema custom: konfirmasi muncul pertama kali, tidak muncul lagi setelah dipercaya, muncul lagi setelah skema template diganti.
- Deep link ke aplikasi yang tidak terpasang: fallback dibuka, atau pesan gagal plus salin URL.
- Share teks campuran nama produk dan URL, lalu tombol "Bersihkan link".
- Rotasi layar dan process death tidak menghilangkan teks input.

## 11. Kriteria Penerimaan MVP

MVP dianggap selesai jika:

1. User dapat mengetik teks, mengetuk Google atau YouTube di grid, dan hasil pencarian terbuka dengan kata kunci yang benar ter-encode.
2. User dapat menambah Custom Action marketplace dan deep link custom, mengedit, menghapus, dan mengurutkannya.
3. Lempar Teks muncul di Sharesheet dan menu seleksi teks; memilihnya menampilkan kartu input di tengah layar dengan grid aksi aktif di bawahnya, tanpa tombol GO/Batal.
4. Template tidak valid dan skema terblokir tidak dapat disimpan, dengan pesan kesalahan yang jelas.
5. Deep link yang gagal tidak membuat aplikasi crash dan tidak menghilangkan teks input.
6. Seluruh unit test lolos dan build GitHub Actions hijau menghasilkan APK debug yang dapat diinstall.
7. APK rilis hasil minify berukuran di bawah 2 MB.


Aksen visual (v2.0): gradasi lembut biru ke cyan pada header halaman, tombol
utama, dan indikator tab aktif navigasi bawah. Kartu di Dashboard dan
Pengaturan transparan berbingkai tipis; kartu melayang share tetap putih
solid agar terbaca di atas aplikasi lain, dengan header gradasi yang sama.
Ikon aksi tampil besar dan penuh di tile-nya, dan tile tidak memudar saat
input kosong.

Pembaruan v2.2 (disepakati 2026-12-26): seleksi teks (process text)
langsung mengisi teks terpilih ke input dan tanpa tombol Gunakan
Link/Hapus Teks; share membaca ClipData juga, share tanpa teks
menampilkan kartu pesan, dan Gunakan Link hanya tampil jika ada URL.
Semua tombol hapus beraksen background merah. Ikon kontrol konsisten
42dp vektor. Indikator strip di bawah ikon navigasi bawah dihapus;
aksen biru tab aktif sudah cukup.

Pembaruan v2.3 (disepakati 2026-12-26): input kosong ketuk aksi
membuka halaman utama tujuan (template dipotong sampai skema+host;
tel:/mailto: tetap minta teks). Label/kalimat bantuan yang tidak
perlu dibuang, subtitle Default/Custom Action hilang dari tile grid,
tombol Bersihkan Link/Hapus Teks dikecilkan, baris Pengaturan
dipadatkan dengan toggle biru tegas, form edit dirapatkan, header
kartu share diperkecil tanpa subtitle. Poin UI/UX yang tidak disebut
pengguna tidak diubah.

Pembaruan v2.4 (disepakati 2026-12-26): isi awal share ditentukan
dari isinya. Hanya link: input kosong + Gunakan Link/Hapus Teks.
Teks tanpa link: langsung terisi, dua tombol hilang (sama seperti
seleksi teks, karena tidak semua app mendukung menu seleksi
langsung). Caption plus link: caption dibersihkan dari link lalu
terisi, tombol tetap ada.

Pembaruan v2.5 (disepakati 2026-12-26): fitur Quicklaunch dan app
shortcut. Quicklaunch dipilih dari daftar app terpasang (ikon asli,
pencarian), tampil campur satu grid dengan Custom Action di Dashboard
dan ikut tampil di kartu share; di kartu share dengan teks, teks
dilempar ke app tujuan, kosong membuka app biasa. Satu app shortcut
"Lempar Teks" di tekan-lama launcher membuka kartu melayang di atas
launcher. DB v4 menambah kolom type dan package_name.

Pembaruan v2.6 (disepakati 2026-12-26): share judul+link punya tiga
tombol Gunakan Judul/Gunakan Link/Hapus (Gunakan Judul disembunyikan
jika tidak ada judul); header kartu share abu-abu menggantikan biru;
latar kartu share glass tembus pandang; Quicklaunch ke app yang tidak
mendukung menerima teks membuka app biasa dan mengabaikan teks.

Pembaruan v2.7 (disepakati 2026-12-26): header besar biru ikon app
#01337B dengan lingkaran dekorasi, input/daftar bertumpuk menimpa
header, gear/kembali lingkaran tonal, navigasi bawah dibuang;
Quicklaunch murni membuka app dan membuang teks; tile solid tidak
transparan; kartu share menyusut mengikuti isi; UI diperhalus.

Pembaruan v2.8 (disepakati 2026-12-27): header gelombang + lingkaran
dekorasi biru ikon app, penuh sampai bar notifikasi; navigasi bawah
kembali, gear dibuang; konsistensi radius/jarak/tipografi/tombol di
semua layar; rounded dan aksen diperlembut; tinggi input setara tile
aksi.

Pembaruan v2.9: header benar-benar penuh sampai bar notifikasi
(full-bleed tanpa padding root), glass kartu share dikembalikan
semula, aksen putih navigasi bawah dibuang kembali transparan
berbingkai seperti sebelumnya.

Pembaruan v3.1: tile gradasi warna aplikasi (gelap kiri terang
kanan, kotak ikon abu tetap, teks putih), header dan background
kartu share solid abu gelap gradasi bukan glass, tombol konsisten
(utama gradasi biru, sekunder abu solid, hapus merah gelap, semua
font putih), Open in Actions jadi label bagian, toggle diperkuat.

Pembaruan v3.2: tile ringkas, YouTube Music merah gelap, gradasi
kanan dikurangi, header share label kapital, toggle solid buatan
sendiri, kartu Pengaturan terpisah dengan label tegas dan subtitle
fungsi (urutan grid tetap campur), subtitle Dashboard baru, pil
Tempel, judul/subtitle Dashboard monospace, header Aksi Baru/Edit
gelombang dengan back kotak putih, info ketuk ikon di kartu Nama,
Batal kiri Simpan kanan satu baris.

Pembaruan v3.3: pemilih Quicklaunch konsisten dan app terpilih
dibedakan, Tambah Quicklaunch biru gradasi, grid segaris kolom
input, Aksi Baru rapat satu layar.

Pembaruan v3.4: pemilih Quicklaunch multi, pil label share
monospace ketuk ke Dashboard, ikon tile penuh, header diagonal
ke kiri dengan lingkaran.

Pembaruan v3.5: header lengkung sudut bawah kiri, urutan per
kelompok, pil masuk teks sejajar, ikon lingkaran YouTube merah
roket dasar tambah berita/makanan/travel.

Pembaruan v3.6: pil lebih menjorok, YouTube segitiga merah
lingkaran putih di semua tempat, ikon center, jendela opak
di layar app penuh.

Pembaruan v3.7: tanpa alas putih, YouTube persegi merah,
grid ikon 6 kolom, label kotak membulat padding konsisten.

Pembaruan v3.8: latar luar kartu 100% transparan, ukuran
YouTube konsisten, grid ikon 7 kolom tambah uang/kamera/lokasi
di samping kanan.

Pembaruan v3.9: ikon YouTube vektor, panah nonaktif jelas,
judul diberi napas, scrollbar disembunyikan.

Pembaruan 1.0.0.42: versi reset pola 1.x.x.build mengikuti
nomor run GitHub, ikon kembali bola kertas.

Pembaruan 1.0.43: pola versi 1.x.build.

Pembaruan 1.0.45: APK release bertanda tangan tetap dari
GitHub Secrets, update pasang menimpa tanpa uninstall.

Pembaruan 1.0.46: kartu share/shortcut/seleksi tidak masuk
Recent Apps, Quick Settings Tile ditambahkan.

Pembaruan 1.1.47: Activity kartu terpisah tanpa Recent Apps,
picker Quicklaunch memuat di latar belakang dengan cache,
Dashboard tekan lama menu panah atur urutan tanpa getar.

Pembaruan 1.2.48: Translate langsung DeepL API kunci sendiri,
utama EN ke ID, hasil di bawah kolom isi dan bisa dikoreksi,
hanya muncul setelah Translate dipakai.
Sekalian: teks input kartu share gelap tetap di mode malam,
bayangan kartu mengikuti lengkung sudut bawah.

Pembaruan 1.2.49: perbaiki kiriman DeepL, indikator Tersimpan
hijau kecil kanan atas, aksen EN-ID gradasi label, bayangan
kartu share berlapis mengikuti lengkung.

Pembaruan 1.2.50: gradasi kolom hasil sama kolom isi,
Salin Hasil teal gelap, Tutup Hasil gradasi gelap label.

Pembaruan 1.2.51: bayangan kartu share transparan,
tombol sekunder dan bahaya bergradasi.

Pembaruan 1.3.52: Custom Action punya pilihan Buka Dengan
Default Android/Brave. Pilihan Brave membuka URL HTTP/HTTPS
langsung lewat ACTION_VIEW ke com.brave.browser tanpa perantara
Google Search, termasuk dari Uji Buka. Jika Brave tidak ada atau
gagal, URL yang sama dibuka lewat browser default Android, lalu
Fallback URL lama bila masih gagal. Deep link non-HTTP tidak
dipaksa ke Brave dan Quicklaunch tidak berubah. Pilihan disimpan
di kolom target_package terpisah dari package_name Quicklaunch.


Pembaruan 1.2.53: fitur Buka Dengan Brave dari 1.3.52 dihapus
atas permintaan pengguna dan perilaku dikembalikan seperti semula.
Membuka URL langsung tetap bisa lewat Template URL, misalnya
https://{query}. Kolom target_package yang sempat dibuat tetap
ada di database versi 5 tetapi tidak dipakai, supaya pemasangan
menimpa dari 1.3.52 tidak mengalami downgrade database.
