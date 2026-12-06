package com.techtona.poswebview;

import android.app.*;
import android.os.*;
import android.content.*;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.graphics.Color;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import android.text.*;
import org.json.*;
import java.util.*;

public class OfflineActivity extends Activity {
  private OfflineStore store;
  private BluetoothPrinter printer;
  private OfflineSync sync;
  private LinearLayout root, productList, cartList, titleBar;
  private EditText searchBox, discBox, shippingBox, dpBox;
  private TextView statusText, totalText;
  private String searchText="";
  private final int PICK_JSON=99;
  private boolean busy=false;
  private static final int NAVY=Color.rgb(15,29,52),BLUE=Color.rgb(35,98,206),LIGHT=Color.rgb(244,248,253);
  private int dp(int value){return (int)(getResources().getDisplayMetrics().density*value+0.5f);}
  @Override public void onCreate(Bundle state){
    super.onCreate(state);
    store=new OfflineStore(this);
    printer=new BluetoothPrinter(this,getSharedPreferences("techtona",MODE_PRIVATE));
    sync=new OfflineSync(getApplicationContext());
    setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
    getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    getWindow().setFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    build();
    if(store.count("products")==0)new AlertDialog.Builder(this).setTitle("Techtona POS Offline — Persiapan")
      .setMessage("Database SQLite sudah siap, tetapi data barang belum diimpor. Impor file JSON master barang dari export web POS sebelum memulai transaksi. API sinkronisasi Hostinger masih memerlukan pemasangan backend.")
      .setPositiveButton("Impor JSON",(d,w)->importFile())
      .setNegativeButton("Nanti",null).show();
    sync.schedule();
  }
  private TextView label(String value,int size,int color){TextView v=new TextView(this);v.setText(value);v.setTextSize(size);v.setTextColor(color);v.setPadding(dp(5),dp(5),dp(5),dp(5));return v;}
  private Button button(String t,Runnable fn){Button b=new Button(this);b.setText(t);b.setTextSize(12);b.setAllCaps(false);b.setMinHeight(0);b.setMinimumHeight(0);b.setPadding(dp(5),dp(6),dp(5),dp(6));if(fn!=null)b.setOnClickListener(v->fn.run());return b;}
  private void notifyMsg(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
  private void build(){
    root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(LIGHT);setContentView(root);
    titleBar=new LinearLayout(this);titleBar.setOrientation(LinearLayout.HORIZONTAL);titleBar.setGravity(Gravity.CENTER_VERTICAL);
    titleBar.setBackgroundColor(NAVY);titleBar.setPadding(dp(10),dp(3),dp(10),dp(3));root.addView(titleBar,new LinearLayout.LayoutParams(-1,dp(52)));
    TextView brand=label("TECHTONA POS  •  OFFLINE",15,Color.WHITE);brand.setTypeface(null,1);titleBar.addView(brand,new LinearLayout.LayoutParams(0,-2,1));
    for(String n:new String[]{"Pending","Riwayat","Sync","Import","Printer","Setelan"})
      titleBar.addView(button(n,()->{
        if(n.equals("Pending"))showPending();
        if(n.equals("Riwayat"))showSales();
        if(n.equals("Sync"))showSync();
        if(n.equals("Import"))importFile();
        if(n.equals("Printer"))printer.showSettings();
        if(n.equals("Setelan"))showSettings();
      }),new LinearLayout.LayoutParams(-2,dp(45)));
    LinearLayout main=new LinearLayout(this);
    boolean wide=getResources().getConfiguration().orientation==Configuration.ORIENTATION_LANDSCAPE;
    main.setOrientation(wide?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
    root.addView(main,new LinearLayout.LayoutParams(-1,0,1));
    LinearLayout left=new LinearLayout(this);left.setOrientation(LinearLayout.VERTICAL);left.setPadding(dp(8),dp(6),dp(4),dp(6));
    main.addView(left,wide?new LinearLayout.LayoutParams(0,-1,1.18f):new LinearLayout.LayoutParams(-1,0,1.0f));
    LinearLayout right=new LinearLayout(this);right.setOrientation(LinearLayout.VERTICAL);right.setPadding(dp(6),dp(6),dp(8),dp(6));
    main.addView(right,wide?new LinearLayout.LayoutParams(0,-1,0.98f):new LinearLayout.LayoutParams(-1,0,1.0f));
    searchBox=new EditText(this);searchBox.setSingleLine(true);searchBox.setTextSize(16);searchBox.setHint("Cari barang / scan barcode + Enter");
    searchBox.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
    left.addView(searchBox,new LinearLayout.LayoutParams(-1,dp(46)));
    searchBox.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int b,int c){searchText=s.toString();refreshProducts();}public void afterTextChanged(Editable e){}});
    searchBox.setOnEditorActionListener((v,action,event)->{
      if(action==EditorInfo.IME_ACTION_SEARCH|| (event!=null&&event.getKeyCode()==KeyEvent.KEYCODE_ENTER)){
        scan(searchBox.getText().toString().trim());return true;
      }return false;
    });
    ScrollView scroll=new ScrollView(this);scroll.setFillViewport(false);left.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
    productList=new LinearLayout(this);productList.setOrientation(LinearLayout.VERTICAL);scroll.addView(productList);
    TextView cartTitle=label("KERANJANG  •  Multi Satuan",16,NAVY);cartTitle.setTypeface(null,1);right.addView(cartTitle);
    LinearLayout saleOpts=new LinearLayout(this);saleOpts.setOrientation(LinearLayout.HORIZONTAL);
    right.addView(saleOpts,new LinearLayout.LayoutParams(-1,dp(46)));
    Spinner mode=new Spinner(this);ArrayAdapter<String> ma=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Eceran","Grosir"});mode.setAdapter(ma);mode.setSelection("grosir".equals(store.get("sale_kind","eceran"))?1:0);
    saleOpts.addView(mode,new LinearLayout.LayoutParams(0,dp(44),0.7f));
    mode.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
      public void onNothingSelected(android.widget.AdapterView<?> p){}
      public void onItemSelected(android.widget.AdapterView<?> p,View v,int position,long id){store.set("sale_kind",position==0?"eceran":"grosir");refreshCart();}
    });
    Button member=button("Member",()->selectCustomer());saleOpts.addView(member,new LinearLayout.LayoutParams(0,dp(44),0.8f));
    Button clear=button("Kosongkan",()->new AlertDialog.Builder(this).setMessage("Kosongkan keranjang?").setNegativeButton("Batal",null).setPositiveButton("Ya",(d,w)->{store.clearCart();refreshCart();}).show());
    saleOpts.addView(clear,new LinearLayout.LayoutParams(0,dp(44),0.8f));
    ScrollView cartScroll=new ScrollView(this);right.addView(cartScroll,new LinearLayout.LayoutParams(-1,0,1));
    cartList=new LinearLayout(this);cartList.setOrientation(LinearLayout.VERTICAL);cartScroll.addView(cartList);
    LinearLayout inputs=new LinearLayout(this);inputs.setOrientation(LinearLayout.HORIZONTAL);
    right.addView(inputs);
    discBox=numericInput("Diskon %",store.get("note_discount","0"),inputs,1f);
    shippingBox=numericInput("Ongkir Rp",store.get("shipping","0"),inputs,1f);
    dpBox=numericInput("DP Rp",store.get("dp","0"),inputs,1f);
    totalText=label("",16,NAVY);totalText.setTypeface(null,1);right.addView(totalText);
    LinearLayout foot=new LinearLayout(this);foot.setOrientation(LinearLayout.HORIZONTAL);right.addView(foot,new LinearLayout.LayoutParams(-1,dp(50)));
    Button save=button("SIMPAN PENDING",()->savePending());foot.addView(save,new LinearLayout.LayoutParams(0,-1,1));
    Button pay=button("BAYAR",()->openPayment());pay.setTextColor(Color.WHITE);pay.setBackgroundTintList(android.content.res.ColorStateList.valueOf(BLUE));
    foot.addView(pay,new LinearLayout.LayoutParams(0,-1,1));
    statusText=label("",12,NAVY);root.addView(statusText,new LinearLayout.LayoutParams(-1,dp(31)));
    refreshProducts();refreshCart();refreshStatus();
  }
  private EditText numericInput(String hint,String val,LinearLayout parent,float weight){
    LinearLayout wrap=new LinearLayout(this);wrap.setOrientation(LinearLayout.VERTICAL);parent.addView(wrap,new LinearLayout.LayoutParams(0,dp(74),weight));
    TextView l=label(hint,11,NAVY);wrap.addView(l);
    EditText box=new EditText(this);box.setSingleLine(true);box.setTextSize(14);box.setInputType(2);
    box.setText(val);wrap.addView(box,new LinearLayout.LayoutParams(-1,dp(43)));
    return box;
  }
  private void refreshStatus(){
    if(statusText!=null)statusText.setText("SQLite: "+store.count("products")+" barang | "+store.count("sales")+" nota lokal | "+store.unsynced()+" menunggu sinkron | "+OfflineStore.now());
  }
  private void scan(String code){
    if(code.isEmpty())return;
    JSONObject unit=store.first("SELECT pid,uid FROM units WHERE barcode=? LIMIT 1",code);
    JSONObject product=store.first("SELECT pid FROM products WHERE code=? OR barcode=? LIMIT 1",code,code);
    try{
      if(unit!=null)store.changeCart(unit.optString("pid"),unit.optString("uid"),100);
      else if(product!=null){JSONArray units=store.units(product.optString("pid"));if(units.length()==1)store.changeCart(product.optString("pid"),units.getJSONObject(0).getString("uid"),100);else pickUnit(product.optString("pid"));}
      else {notifyMsg("Barcode tidak ditemukan");return;}
      refreshCart();searchBox.setText("");
    }catch(Exception e){notifyMsg(e.getMessage());}
  }
  private void refreshProducts(){
    if(productList==null)return;
    productList.removeAllViews();
    JSONArray p=store.products(searchText);
    int columns=getResources().getConfiguration().orientation==Configuration.ORIENTATION_LANDSCAPE?4:2;
    GridLayout grid=new GridLayout(this);grid.setColumnCount(columns);productList.addView(grid);
    for(int i=0;i<p.length();i++){
      JSONObject o=p.optJSONObject(i);if(o==null)continue;
      final String pid=o.optString("pid");
      LinearLayout tile=new LinearLayout(this);tile.setOrientation(LinearLayout.VERTICAL);tile.setPadding(dp(7),dp(7),dp(7),dp(7));tile.setBackgroundColor(Color.WHITE);
      TextView name=label(o.optString("name"),12,NAVY);name.setMaxLines(2);tile.addView(name);
      tile.addView(label(OfflineStore.rupiah(o.optLong("retail_sen")),13,BLUE));
      String stk=o.optInt("manage_stock",1)==0?"Non-stok":"Stok "+String.format(Locale.US,"%.2f",o.optLong("stock_centi")/100.0);
      if(o.optInt("allow_negative")==1)stk+=" (- diizinkan)";
      tile.addView(label(stk,10,Color.DKGRAY));
      tile.setOnClickListener(v->pickUnit(pid));
      GridLayout.LayoutParams lp=new GridLayout.LayoutParams();
      lp.width=0;lp.columnSpec=GridLayout.spec(GridLayout.UNDEFINED,1,1f);
      lp.setMargins(dp(2),dp(2),dp(2),dp(2));grid.addView(tile,lp);
    }
    if(p.length()==0)productList.addView(label("Barang tidak ditemukan. Gunakan Impor JSON untuk mengisi master.",14,NAVY));
  }
  private void pickUnit(String pid){
    JSONArray units=store.units(pid);if(units.length()==0){notifyMsg("Satuan barang belum tersedia");return;}
    if(units.length()==1){try{store.changeCart(pid,units.getJSONObject(0).getString("uid"),100);refreshCart();}catch(Exception e){notifyMsg(e.getMessage());}return;}
    String[] options=new String[units.length()];
    for(int i=0;i<units.length();i++){JSONObject u=units.optJSONObject(i);options[i]=u.optString("name")+" (isi "+u.optLong("factor_centi")/100.0+" unit dasar)";}
    new AlertDialog.Builder(this).setTitle("Pilih satuan").setItems(options,(d,index)->{
      try{store.changeCart(pid,units.getJSONObject(index).getString("uid"),100);refreshCart();}
      catch(Exception e){notifyMsg(e.getMessage());}
    }).setNegativeButton("Batal",null).show();
  }
  private void refreshCart(){
    if(cartList==null)return;cartList.removeAllViews();
    JSONArray rows=store.cart();
    for(int i=0;i<rows.length();i++){
      JSONObject row=rows.optJSONObject(i);if(row==null)continue;
      String pid=row.optString("pid"),uid=row.optString("uid");
      LinearLayout line=new LinearLayout(this);line.setGravity(Gravity.CENTER_VERTICAL);line.setBackgroundColor(Color.WHITE);
      TextView name=label(row.optString("name")+" • "+row.optString("unit_name"),12,NAVY);
      line.addView(name,new LinearLayout.LayoutParams(0,dp(40),1));
      line.addView(button("−",()->alterQty(pid,uid,-100)),new LinearLayout.LayoutParams(dp(38),dp(40)));
      line.addView(label(String.format(Locale.US,"%.2f",row.optLong("qty_centi")/100.0),13,NAVY),new LinearLayout.LayoutParams(-2,dp(40)));
      line.addView(button("+",()->alterQty(pid,uid,100)),new LinearLayout.LayoutParams(dp(38),dp(40)));
      cartList.addView(line,new LinearLayout.LayoutParams(-1,dp(42)));
    }
    if(rows.length()==0)cartList.addView(label("Keranjang kosong. Pilih barang atau scan barcode.",13,NAVY));
    try{OfflineStore.Quote q=store.quote();
      totalText.setText("TOTAL "+OfflineStore.rupiah(q.grand)+"  •  Tagihan "+OfflineStore.rupiah(q.due));
    }catch(Exception e){totalText.setText("TOTAL Rp 0");}
    refreshStatus();
  }
  private void alterQty(String pid,String uid,long delta){try{store.changeCart(pid,uid,delta);refreshCart();}catch(Exception e){notifyMsg(e.getMessage());}}
  private void persistFields()throws Exception{
    String disc=discBox.getText().toString().trim();
    long d=disc.isEmpty()?0:Long.parseLong(disc);
    if(d<0||d>5)throw new Exception("Diskon nota offline maksimal 5%");
    String ong=shippingBox.getText().toString().trim();String dp=dpBox.getText().toString().trim();
    if(!ong.matches("\\d{0,12}")||!dp.matches("\\d{0,12}"))throw new Exception("Ongkir dan DP harus angka rupiah");
    store.set("note_discount",String.valueOf(d*100));store.set("shipping",ong.isEmpty()?"0":ong);store.set("dp",dp.isEmpty()?"0":dp);
  }
  private void selectCustomer(){
    JSONArray list=store.customers();String[] labels=new String[list.length()+1];labels[0]="Umum / Tidak ada member";
    for(int i=0;i<list.length();i++)labels[i+1]=list.optJSONObject(i).optString("name")+" (diskon "+list.optJSONObject(i).optLong("discount_bp")/100.0+"%)";
    new AlertDialog.Builder(this).setTitle("Pilih member").setItems(labels,(d,i)->{
      store.set("selected_customer",i==0?"":list.optJSONObject(i-1).optString("cid"));refreshCart();
    }).setNegativeButton("Batal",null).show();
  }
  private void savePending(){
    EditText input=new EditText(this);input.setHint("Nama pending");
    new AlertDialog.Builder(this).setTitle("Simpan Pending").setView(input).setPositiveButton("Simpan",(d,w)->{
      try{persistFields();store.savePending(input.getText().toString().trim().isEmpty()?"Pending "+OfflineStore.now():input.getText().toString().trim());refreshCart();}
      catch(Exception e){notifyMsg(e.getMessage());}
    }).setNegativeButton("Batal",null).show();
  }
  private void showPending(){
    JSONArray a=store.pending();if(a.length()==0){notifyMsg("Tidak ada pending");return;}
    String[] labels=new String[a.length()];for(int i=0;i<a.length();i++)labels[i]=a.optJSONObject(i).optString("name")+"  "+a.optJSONObject(i).optString("created_at");
    new AlertDialog.Builder(this).setTitle("Pending tersimpan").setItems(labels,(d,index)->{
      JSONObject p=a.optJSONObject(index);
      new AlertDialog.Builder(this).setTitle(p.optString("name")).setItems(new String[]{"Lanjutkan","Hapus pending"},(dd,n)->{
        if(n==0)try{store.resumePending(p.optString("pending_id"));build();}catch(Exception e){notifyMsg(e.getMessage());}
        if(n==1)new AlertDialog.Builder(this).setMessage("Hapus pending ini?").setNegativeButton("Batal",null).setPositiveButton("Hapus",(ddd,w)->{store.deletePending(p.optString("pending_id"));refreshStatus();}).show();
      }).show();
    }).setNegativeButton("Tutup",null).show();
  }
  private void openPayment(){
    try{
      persistFields();OfflineStore.Quote q=store.quote();refreshCart();
      LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);body.setPadding(dp(14),dp(6),dp(14),dp(6));
      body.addView(label("Total : "+OfflineStore.rupiah(q.grand)+"\nDP: "+OfflineStore.rupiah(q.dp)+"\nTAGIHAN: "+OfflineStore.rupiah(q.due),18,NAVY));
      Spinner method=new Spinner(this);String[] methods={"cash","transfer","qris","debit","tiktok","shopee"};
      method.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,methods));body.addView(method,new LinearLayout.LayoutParams(-1,dp(52)));
      EditText amount=new EditText(this);amount.setInputType(2);amount.setSingleLine(true);amount.setText(String.valueOf(q.due/100));amount.selectAll();
      body.addView(label("Nominal bayar (rupiah)",13,NAVY));body.addView(amount);
      TextView change=label("Kembali Rp 0",14,BLUE);body.addView(change);
      amount.addTextChangedListener(new TextWatcher(){
        public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int b,int c){
          try{long paid=OfflineStore.rupiahToSen(s.toString());change.setText("Kembali: "+OfflineStore.rupiah(Math.max(0,paid-q.due)));}
          catch(Exception e){change.setText("Nominal tidak valid");}
        }public void afterTextChanged(Editable e){}
      });
      LinearLayout keypad=new LinearLayout(this);keypad.setOrientation(LinearLayout.VERTICAL);body.addView(keypad);
      String[][] keys={{"1","2","3","⌫"},{"4","5","6","C"},{"7","8","9","00"},{"000","0","PAS",""}};
      for(String[] row:keys){
        LinearLayout r=new LinearLayout(this);keypad.addView(r,new LinearLayout.LayoutParams(-1,dp(45)));
        for(String key:row){
          if(key.isEmpty()){r.addView(new TextView(this),new LinearLayout.LayoutParams(0,-1,1));continue;}
          r.addView(button(key,()->{
            String cur=amount.getText().toString();
            if(key.equals("PAS"))amount.setText(String.valueOf(q.due/100));
            else if(key.equals("C"))amount.setText("0");
            else if(key.equals("⌫"))amount.setText(cur.length()<=1?"0":cur.substring(0,cur.length()-1));
            else amount.setText(cur.equals("0")?key:cur+key);
            amount.setSelection(amount.length());
          }),new LinearLayout.LayoutParams(0,-1,1));
        }
      }
      ScrollView sc=new ScrollView(this);sc.addView(body);
      AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Pembayaran POS • Lokal")
        .setView(sc).setNegativeButton("Batal",null).setPositiveButton("SIMPAN BAYAR",null).create();
      dialog.setOnShowListener(v->{
        Window w=dialog.getWindow();if(w!=null)w.setLayout((int)(getResources().getDisplayMetrics().widthPixels*.85),(int)(getResources().getDisplayMetrics().heightPixels*.90));
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view->{
          if(busy)return;busy=true;
          try{
            OfflineStore.Sale sale=store.checkout(method.getSelectedItem().toString(),OfflineStore.rupiahToSen(amount.getText().toString()));
            dialog.dismiss();discBox.setText("0");shippingBox.setText("0");dpBox.setText("0");
            refreshProducts();refreshCart();printAfterSale(sale);sync.scheduleSoon();
          }catch(Exception e){notifyMsg(e.getMessage());}finally{busy=false;}
        });
      });dialog.show();
    }catch(Exception e){notifyMsg(e.getMessage());}
  }
  private void printAfterSale(OfflineStore.Sale s){
    String mode=store.get("receipt_mode","manual");
    if("auto".equals(mode))printReceipt(s.receipt);
    else if(!"off".equals(mode))new AlertDialog.Builder(this).setTitle("Nota tersimpan lokal").setMessage("Nota "+s.note+" tersimpan. Kembali "+OfflineStore.rupiah(s.change)+". Cetak nota sekarang?")
      .setPositiveButton("Cetak",(d,w)->printReceipt(s.receipt)).setNegativeButton("Tidak",null).show();
    else notifyMsg("Nota "+s.note+" tersimpan lokal (tanpa cetak).");
  }
  private void printReceipt(String receipt){
    if("off".equals(store.get("receipt_mode","manual"))){notifyMsg("Cetak dimatikan di pengaturan");return;}
    printer.send(receipt,1,(ok,msg)->runOnUiThread(()->notifyMsg(ok?"Nota dikirim ke printer Bluetooth":msg)));
  }
  private void showSales(){
    JSONArray a=store.sales();if(a.length()==0){notifyMsg("Belum ada transaksi");return;}
    String[] labels=new String[a.length()];
    for(int i=0;i<a.length();i++){JSONObject s=a.optJSONObject(i);labels[i]=s.optString("code")+"  "+OfflineStore.rupiah(s.optLong("grand_sen"))+"  ["+s.optString("sync_state")+"]";}
    new AlertDialog.Builder(this).setTitle("Riwayat transaksi lokal").setItems(labels,(d,index)->{
      JSONObject sale=store.sale(a.optJSONObject(index).optString("sale_id"));
      if(sale==null)return;
      TextView receipt=label(sale.optString("receipt"),13,NAVY);receipt.setTypeface(android.graphics.Typeface.MONOSPACE);
      ScrollView sc=new ScrollView(this);sc.addView(receipt);
      new AlertDialog.Builder(this).setTitle(sale.optString("code")).setView(sc)
        .setPositiveButton("Cetak ulang",(dd,w)->printReceipt(sale.optString("receipt")))
        .setNegativeButton("Tutup",null).show();
    }).setNegativeButton("Tutup",null).show();
  }
  private void showSync(){
    String url=store.get("server_url",OfflineStore.DEFAULT_URL)+"/api/mobile/v1";
    new AlertDialog.Builder(this).setTitle("Sinkronisasi Hostinger")
      .setMessage("Nota belum tersinkron: "+store.unsynced()+"\nAPI target: "+url+
        "\nSync otomatis: "+("1".equals(store.get("sync_enabled","0"))?"AKTIF":"NONAKTIF")+
        "\n\nAktifkan hanya setelah API Mobile V1 dan otorisasi perangkat selesai dipasang di server. Nota lokal tidak pernah dihapus bila server belum ACK.")
      .setPositiveButton("Coba Sinkron",(d,w)->sync.runNow(result->runOnUiThread(()->{notifyMsg(result);refreshStatus();})))
      .setNeutralButton("Pengaturan API",(d,w)->configSync())
      .setNegativeButton("Tutup",null).show();
  }
  private void configSync(){
    String[] options={"URL Server","Token API perangkat (disimpan terenkripsi)","Sinkronisasi otomatis: "+("1".equals(store.get("sync_enabled","0"))?"AKTIF":"NONAKTIF")};
    new AlertDialog.Builder(this).setTitle("Pengaturan Sinkronisasi").setItems(options,(d,i)->{
      if(i==0)editApi();
      if(i==1){
        EditText token=new EditText(this);token.setSingleLine(true);token.setHint("Token dari server API yang disetujui admin");
        token.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        new AlertDialog.Builder(this).setTitle("Token API (bukan password PHP)").setView(token)
          .setPositiveButton("Simpan",(dd,w)->{
            try{OfflineSync.saveToken(this,token.getText().toString().trim());notifyMsg("Token tersimpan di Android Keystore");}
            catch(Exception e){notifyMsg("Token gagal disimpan: "+e.getMessage());}
          }).setNegativeButton("Batal",null).show();
      }
      if(i==2){
        boolean enabled="1".equals(store.get("sync_enabled","0"));
        if(enabled){store.set("sync_enabled","0");notifyMsg("Sync otomatis dimatikan.");}
        else new AlertDialog.Builder(this).setTitle("Aktifkan Sinkronisasi?")
          .setMessage("Jangan aktifkan sebelum backend Mobile API V1 dan token perangkat sah tersedia. Tanpa server siap, semua transaksi tetap aman tersimpan lokal dan sync akan gagal.")
          .setPositiveButton("Aktifkan",(dd,w)->{store.set("sync_enabled","1");sync.schedule();sync.scheduleSoon();notifyMsg("Sync otomatis dijadwalkan.");})
          .setNegativeButton("Batal",null).show();
      }
    }).setNegativeButton("Tutup",null).show();
  }
  private void editApi(){
    EditText url=new EditText(this);url.setText(store.get("server_url",OfflineStore.DEFAULT_URL));
    new AlertDialog.Builder(this).setTitle("URL server POS (HTTPS)").setView(url)
      .setPositiveButton("Simpan",(d,w)->{
        String value=url.getText().toString().trim().replaceAll("/+$","");
        if(!value.startsWith("https://")){notifyMsg("URL harus HTTPS");return;}
        store.set("server_url",value);sync.scheduleSoon();
      }).setNegativeButton("Batal",null).show();
  }
  private void showSettings(){
    String[] entries={"Nama perangkat: "+store.get("device_code","T01"),
      "Kop nota","Bawah nota","Mode cetak: "+store.get("receipt_mode","manual"),"Tentang aplikasi"};
    new AlertDialog.Builder(this).setTitle("Pengaturan Offline").setItems(entries,(d,index)->{
      if(index==0)editSetting("device_code","Kode tablet (unik per perangkat)");
      if(index==1)editSetting("receipt_header","Kop nota");
      if(index==2)editSetting("receipt_footer","Bawah nota");
      if(index==3)new AlertDialog.Builder(this).setTitle("Mode cetak")
        .setItems(new String[]{"Otomatis","Manual","Tidak cetak"},(dd,n)->store.set("receipt_mode",n==0?"auto":n==1?"manual":"off")).show();
      if(index==4)new AlertDialog.Builder(this).setTitle("Techtona Offline Tahap 1")
        .setMessage("Aplikasi native dengan SQLite lokal. Ini versi beta uji satu tablet. Login/approval dan sinkronisasi produksi membutuhkan backend Mobile API di Hostinger. Jangan gunakan untuk penjualan riil sampai diuji end-to-end.")
        .setPositiveButton("OK",null).show();
    }).setNegativeButton("Tutup",null).show();
  }
  private void editSetting(String key,String title){
    EditText input=new EditText(this);input.setText(store.get(key,""));input.setSingleLine(!key.equals("receipt_header")&&!key.equals("receipt_footer"));
    new AlertDialog.Builder(this).setTitle(title).setView(input).setPositiveButton("Simpan",(d,w)->store.set(key,input.getText().toString().trim()))
      .setNegativeButton("Batal",null).show();
  }
  private void importFile(){
    Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("application/json");
    i.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"application/json","text/plain","application/octet-stream"});
    try{startActivityForResult(i,PICK_JSON);}catch(Exception e){notifyMsg("Pemilih file tidak tersedia");}
  }
  @Override protected void onActivityResult(int req,int result,Intent data){
    super.onActivityResult(req,result,data);
    if(req==PICK_JSON&&result==RESULT_OK&&data!=null&&data.getData()!=null){
      new Thread(()->{
        try{
          java.io.InputStream in=getContentResolver().openInputStream(data.getData());
          if(in==null)throw new Exception("Gagal membuka file");
          java.io.ByteArrayOutputStream bytes=new java.io.ByteArrayOutputStream();byte[] buffer=new byte[8192];int n;
          while((n=in.read(buffer))!=-1){bytes.write(buffer,0,n);if(bytes.size()>64*1024*1024)throw new Exception("File JSON maksimum 64 MB");}
          in.close();
          store.importMaster(new JSONObject(bytes.toString("UTF-8")));
          runOnUiThread(()->{notifyMsg("Data barang dan member berhasil diimpor");refreshProducts();refreshCart();});
        }catch(Exception e){runOnUiThread(()->notifyMsg("Impor gagal: "+e.getMessage()));}
      }).start();
    }
  }
  @Override public void onBackPressed(){
    new AlertDialog.Builder(this).setMessage("Keluar dari kasir? Semua transaksi tersimpan di SQLite.").setPositiveButton("Keluar",(d,w)->finish()).setNegativeButton("Batal",null).show();
  }
  @Override protected void onDestroy(){if(printer!=null)printer.close();if(store!=null)store.close();super.onDestroy();}
}
