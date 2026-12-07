# Techtona POS Kasir Android

APK WebView khusus empat menu yang memakai tampilan dan database website POS asli. URL default https://techtonabalideveloped.com/pos_fashion/public/penjualan-apotik

Menu: Penjualan (/penjualan-apotik), Data Jual (/penjualan-apotik/data), Pending (/penjualan-apotik/pending), Mutasi (/penjualan-toko/data). Navigasi tab Android native; sidebar HTML disembunyikan bawaan untuk memperbesar ruang layar, dapat dimunculkan via menu untuk kebutuhan tertentu. Jangan anggap penyembunyian sidebar sebagai pembatasan keamanan. **Login sebagai user level kasir; server PHP harus mempertahankan role checks**.

Printer Bluetooth Classic ESC/POS dari branch utama tetap tersedia via ⋮ → Printer Bluetooth. Setting kop/footer/mode cetak membutuhkan patch website V1.2 dan data printer/config pada server.

APK tidak memiliki SQLite offline. Database tetap MySQL di Hostinger; internet diperlukan untuk transaksi. Perubahan website otomatis terlihat setelah refresh. Disarankan orientasi landscape tablet 7–10 inci. File ini adalah debug APK build; belum diuji fisik. Application ID com.techtona.pos.kasir, tidak menimpa aplikasi lainnya.

## Build
GitHub Actions pada branch `kasir-webview` → Build Techtona POS Kasir APK → download artifact → ekstrak `app-debug.apk`.
