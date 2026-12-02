package com.techtona.poswebview;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import java.io.OutputStream;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class BluetoothPrinter {
    static final int BLUETOOTH_PERMISSION_REQUEST = 44;
    private static final UUID SPP = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");
    private final Activity activity;
    private final SharedPreferences prefs;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());

    public interface Result { void complete(boolean success, String message); }
    BluetoothPrinter(Activity activity, SharedPreferences prefs) {
        this.activity = activity;
        this.prefs = prefs;
    }
    boolean hasPermission() {
        return Build.VERSION.SDK_INT < 31
            || activity.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED;
    }
    void ensurePermission() {
        if (!hasPermission() && Build.VERSION.SDK_INT >= 31) {
            activity.requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT}, BLUETOOTH_PERMISSION_REQUEST);
        }
    }
    String printerName() { return prefs.getString("bt_printer_name", ""); }
    String printerAddress() { return prefs.getString("bt_printer_mac", ""); }
    int paperWidth() { return prefs.getInt("bt_paper", 58); }
    boolean autoPrint() { return prefs.getBoolean("bt_auto", true); }
    int copies() { return Math.max(1, Math.min(3,prefs.getInt("bt_copies", 1))); }
    void showSettings() {
        String[] items = {
            "Pilih printer Bluetooth" + (printerName().isEmpty() ? " (belum dipilih)" : " (" + printerName() + ")"),
            "Test print koneksi Bluetooth",
            "Pengaturan kop/bawah nota dan mode cetak via Web"
        };
        new AlertDialog.Builder(activity)
            .setTitle("Printer Bluetooth Techtona")
            .setItems(items, (d,which) -> {
                switch(which) {
                    case 0: choosePrinter(); break;
                    case 1: testPrint(); break;
                    case 2:
                        new AlertDialog.Builder(activity)
                            .setTitle("Pengaturan dari Web")
                            .setMessage("Login sebagai Admin pada POS: Perangkat → Printer Bridge. Pilih user, isi Kop Nota, Bawah Nota dan Mode Cetak Otomatis / Manual / Tidak Cetak. Simpan. Kertas dan jumlah copy juga mengikuti setting di web.")
                            .setPositiveButton("OK",null).show();
                        break;
                }
            }).setNegativeButton("Tutup",null).show();
    }
    private void choosePaper() {
        String[] values={"58 mm","80 mm"};
        new AlertDialog.Builder(activity).setTitle("Lebar kertas nota")
            .setSingleChoiceItems(values, paperWidth()==80?1:0, (d,i) -> {
                prefs.edit().putInt("bt_paper",i==1?80:58).apply();
                d.dismiss();
            }).setNegativeButton("Batal",null).show();
    }
    private void chooseCopies() {
        String[] values={"1 salinan","2 salinan","3 salinan"};
        new AlertDialog.Builder(activity).setTitle("Jumlah salinan")
            .setSingleChoiceItems(values,copies()-1,(d,i) -> {
                prefs.edit().putInt("bt_copies",i+1).apply();
                d.dismiss();
            }).setNegativeButton("Batal",null).show();
    }
    void choosePrinter() {
        if (!hasPermission()) { ensurePermission(); return; }
        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        if (adapter==null) { notice("Tablet tidak mendukung Bluetooth."); return; }
        if (!adapter.isEnabled()) { notice("Hidupkan Bluetooth dan pairing printer melalui Pengaturan Android."); return; }
        List<BluetoothDevice> paired = new ArrayList<>();
        try { paired.addAll(adapter.getBondedDevices()); }
        catch(SecurityException e) { ensurePermission(); return; }
        if (paired.isEmpty()) {
            new AlertDialog.Builder(activity).setTitle("Printer belum dipasangkan")
                .setMessage("Pasangkan printer Bluetooth di Pengaturan Android terlebih dahulu, lalu buka menu ini kembali.")
                .setPositiveButton("Pengaturan Bluetooth",(d,w) -> {
                    try { activity.startActivity(new android.content.Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)); }
                    catch(Exception e) { notice("Buka pengaturan Bluetooth tablet."); }
                }).setNegativeButton("Tutup",null).show();
            return;
        }
        String[] labels = new String[paired.size()];
        for (int i=0;i<paired.size();i++) {
            BluetoothDevice p=paired.get(i);
            labels[i]=(p.getName()==null?"Perangkat Bluetooth":p.getName())+"\n"+p.getAddress();
        }
        new AlertDialog.Builder(activity).setTitle("Pilih SATU printer")
            .setItems(labels,(d,i) -> {
                BluetoothDevice p=paired.get(i);
                prefs.edit()
                    .putString("bt_printer_mac",p.getAddress())
                    .putString("bt_printer_name",p.getName()==null?p.getAddress():p.getName()).apply();
                notice("Printer dipilih: "+printerName()+". Gunakan Test print untuk memastikan kompatibel.");
            }).setNegativeButton("Batal",null).show();
    }
    void testPrint() {
        String content="        TECHTONA POS\n"
            +"================================\n"
            +"  TEST PRINTER BLUETOOTH\n"
            +"Tanggal: "+new java.text.SimpleDateFormat("dd/MM/yyyy HH:mm",java.util.Locale.US).format(new java.util.Date())+"\n"
            +"Printer: "+printerName()+"\n"
            +"================================\n"
            +"        Tes berhasil\n\n";
        send(content,1,(ok,msg)->notice(ok?"Data tes berhasil dikirim ke printer.":msg));
    }
    private void notice(String message) {
        main.post(()->Toast.makeText(activity,message,Toast.LENGTH_LONG).show());
    }
    void send(String text,int requestedCopies,Result result) {
        final String mac=printerAddress();
        if(mac.isEmpty()){ result.complete(false,"Pilih printer di menu aplikasi → Printer Bluetooth."); return; }
        if(!hasPermission()){ result.complete(false,"Izinkan Nearby devices/Bluetooth pada pengaturan izin aplikasi.");ensurePermission(); return;}
        if(text==null || text.length()>60000){result.complete(false,"Isi nota tidak valid atau terlalu panjang.");return;}
        final int count=Math.max(1,Math.min(3,requestedCopies));
        executor.execute(()->{
            BluetoothSocket socket=null;
            try {
                BluetoothAdapter adapter=BluetoothAdapter.getDefaultAdapter();
                if(adapter==null || !adapter.isEnabled())throw new Exception("Bluetooth tablet belum aktif.");
                BluetoothDevice device=adapter.getRemoteDevice(mac);
                socket=device.createRfcommSocketToServiceRecord(SPP);
                socket.connect();
                OutputStream out=socket.getOutputStream();
                for(int n=0;n<count;n++){
                    out.write(new byte[]{0x1B,0x40}); // ESC/POS initialize
                    out.write(new byte[]{0x1B,0x74,0x00}); // printer default character table
                    out.write(new byte[]{0x1B,0x61,0x00}); // left alignment
                    String clean=text.replace("\r\n","\n").replace('\r','\n');
                    out.write(clean.getBytes(Charset.forName("CP437")));
                    out.write(new byte[]{0x0A,0x0A,0x1B,0x64,0x03}); // feed 3 lines
                    out.flush();
                }
                Thread.sleep(300);
                result.complete(true,"Nota dikirim.");
            } catch(Exception e) {
                String m=e.getMessage()==null?e.getClass().getSimpleName():e.getMessage();
                result.complete(false,"Gagal cetak Bluetooth: "+m);
            } finally {
                if(socket!=null)try{socket.close();}catch(Exception ignored){}
            }
        });
    }
    void close(){executor.shutdownNow();}
}
