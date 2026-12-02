# Techtona POS Android WebView

Aplikasi Android untuk Techtona POS Toko.

URL bawaan: `https://techtonabalideveloped.com/pos_fashion/public/`

- WebView Java + JavaScript/DOM storage + sesi login server Hostinger
- Tablet orientasi landscape, layar penuh
- Scanner barcode keyboard HID, unggah file dan download laporan
- Tombol home, refresh, dan pengaturan URL HTTPS
- Cetak PDF via Android Print Framework (printer Bluetooth ESC/POS langsung belum tersedia)

## APK

Buka tab **Actions** lalu pilih workflow **Build Techtona POS APK**. Setelah build berhasil, pilih artifact **Techtona-POS-debug-APK**, ekstrak ZIP, dan instal `app-debug.apk` pada tablet Android.

**Penting:** APK debug untuk pengujian. Untuk distribusi, gunakan release APK dengan keystore sendiri. Program ini memerlukan koneksi internet, tidak mendukung transaksi offline.
