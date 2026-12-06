# Techtona POS Android Tahap 1 (Native Offline Beta)
**URL server untuk tahap integrasi:** https://techtonabalideveloped.com/pos_fashion/public/
**Kode paket:** com.techtona.pos.offline, dapat dipasang berdampingan dengan APK WebView lama.

## Berfungsi di APK
- Native Java Android + SQLiteOpenHelper; database SQLite lokal, bukan WebView.
- Impor barang, satuan, dan member dari JSON, grid empat kolom, barcode scanner HID.
- Ecer/grosir, diskon per item, diskon member, diskon nota <= 5%, DP, ongkir.
- Keranjang multi-satuan, stok dasar, stok minus sesuai pengaturan per barang.
- Pending dan lanjut pending, transaksi SQLite atomik, riwayat dan nota, outbox UUID idempoten.
- Bluetooth Classic ESC/POS satu printer (58/80 tergantung printer), cetak otomatis/manual/off.
- JobScheduler background retry dan token terenkripsi Android Keystore, tetapi belum bisa sync sebelum API server diinstall.

## Belum siap dipakai di produksi
- Hostinger belum menyediakan Mobile API V1 untuk login/perangkat/push/pull; operasi API belum diuji end-to-end.
- Aktivasi/login offline, otorisasi admin, approval device belum tersedia. Ini versi beta untuk simulasi.
- Master harus diimpor sebagai JSON; contoh JSON data uji ada pada samples/CONTOH_MASTER_UJI.json.
- Pembelian, stok opname dan laporan konsolidasi fase berikutnya.
- Android dibuat native Java+SQLiteOpenHelper; Kotlin/Room/Compose dalam blueprint adalah target pengembangan lanjutan.
- APK debug signed, tidak boleh uninstall sebelum data yang belum tersinkron dibackup.

## Instal
GitHub Actions branch offline-phase1 -> download artifact Techtona-POS-OFFLINE-Phase1-APK -> ekstrak app-debug.apk -> instal di Android 7+.
