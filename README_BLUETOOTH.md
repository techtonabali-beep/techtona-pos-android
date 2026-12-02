# Techtona POS WebView + Bluetooth ESC/POS (satu printer)

## Yang sudah terhubung
- URL utama: https://techtonabalideveloped.com/pos_fashion/public/
- Menggunakan script printer_bridge_client.js asli aplikasi POS yang dicegat dan diganti dengan bridge Android di WebView. **Tidak perlu mengedit PHP atau database**.
- Setelah transaksi, POS meminta nota via endpoint terautentikasi /penjualan-apotik/print-receipt dan mengirim teks ke printer Bluetooth Classic (SPP/ESC-POS).
- Menu aplikasi **Printer Bluetooth** untuk memilih satu printer yang sudah di-pairing, ukuran 58/80 mm, satu hingga tiga salinan, cetak otomatis, dan test print.
- Android 12+ menggunakan izin Nearby Devices / BLUETOOTH_CONNECT. Android lama menggunakan izin Bluetooth klasik.

## Cara memakai
1. Pair printer thermal Bluetooth lewat menu Bluetooth bawaan tablet Android.
2. Instal APK yang dibangun dari GitHub Actions, buka aplikasi, izinkan Nearby Devices apabila diminta.
3. Tekan **Menu → Printer Bluetooth → Pilih printer** lalu pilih perangkat yang sudah paired.
4. **Test print** dari menu APK. Pastikan printer benar-benar menggunakan mode ESC/POS Bluetooth Classic SPP.
5. Login pada POS melalui WebView, lakukan transaksi. Nota otomatis tercetak bila opsi **Cetak otomatis** aktif. Jika OFF, POS akan bertanya apakah nota ingin dicetak.
6. Untuk print ulang buka Data Penjualan → tombol cetak; aplikasi mengirim hasilnya melalui printer pilihan APK.

## Batasan
- **Printer Bluetooth Classic ESC/POS saja**. Printer BLE-only atau TSPL label barcode tidak didukung.
- Pengiriman berhasil berarti byte diterima oleh socket, bukan jaminan fisik kertas sudah keluar.
- Memerlukan internet untuk website POS. Mode offline transaksi tidak tersedia.
- Tidak perlu memasang Printer Bridge Windows/PC; pengaturan printer per user pada website ditimpa oleh pengaturan printer lokal APK saat WebView.
- Source di sini menggunakan satu printer. Tidak otomatis mendukung printer kedua.
- APK debug untuk uji; sebelum disebar luas gunakan keystore signing release sendiri.

## Unduh APK
GitHub → repository techtona-pos-android → Actions → Build Techtona POS APK → workflow sukses → Artifacts → Techtona-POS-debug-APK.
