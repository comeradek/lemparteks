# Lempar Teks

Aplikasi Android ringan untuk melempar teks ke tujuan yang ditentukan
sendiri oleh pengguna.

## Ringkasan Fitur

- **Custom Action** — buka URL atau deep link dari template buatan
  pengguna. Google dan YouTube tersedia sebagai bawaan dan dapat diubah.
  URL HTTP/HTTPS dapat diatur membuka langsung di Brave.
- **Quicklaunch** — buka aplikasi terpasang langsung dari tile.
- **Kartu share** — bagikan teks dari aplikasi lain, ketik atau edit,
  lalu ketuk tujuan. Tanpa langkah tambahan.
- **Seleksi teks dan shortcut** — kirim teks terpilih langsung ke
  Lempar Teks, atau buka kartu lempar dari shortcut tekan lama ikon.
- **Ringan dan lokal** — tanpa akun, tanpa server, tanpa izin khusus,
  dan aplikasi tidak mengakses internet sendiri.

## Cara Pakai

1. Ketik atau tempel teks di Dashboard, atau bagikan teks dari
   aplikasi lain ke Lempar Teks.
2. Ketuk Custom Action untuk membuka tujuan dengan teks tersebut,
   atau ketuk Quicklaunch untuk membuka aplikasi.
3. Atur Custom Action dan Quicklaunch di halaman Pengaturan:
   tambah, edit, urutkan, aktifkan, atau nonaktifkan.

Mengetuk Custom Action tanpa teks akan membuka halaman utama tujuan.

## Contoh Template

```text
Google     https://www.google.com/search?q={encoded}
YouTube    https://www.youtube.com/results?search_query={encoded}
Shopee     https://shopee.co.id/search?keyword={encoded}
Tokopedia  https://www.tokopedia.com/search?st=product&q={encoded}
Lazada     https://www.lazada.co.id/catalog/?q={encoded}
Deep link  contohapp://search?q={encoded}
```

Placeholder yang tersedia: `{query}`, `{encoded}`, `{slug}`,
`{lowercase}`, `{uppercase}`, dan `{firstword}`. Gunakan `{encoded}`
untuk kata pencarian agar spasi dan karakter khusus aman di URL.
