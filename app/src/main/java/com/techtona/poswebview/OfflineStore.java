package com.techtona.poswebview;

import android.content.*;
import android.database.Cursor;
import android.database.sqlite.*;
import org.json.*;
import java.util.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.SimpleDateFormat;

public final class OfflineStore extends SQLiteOpenHelper {
  static final String DEFAULT_URL="https://techtonabalideveloped.com/pos_fashion/public";
  private final Context ctx;
  OfflineStore(Context c) {super(c,"techtona_pos_offline.db",null,1);ctx=c;}
  @Override public void onConfigure(SQLiteDatabase db){super.onConfigure(db);db.setForeignKeyConstraintsEnabled(true);}
  @Override public void onCreate(SQLiteDatabase db){
    db.execSQL("CREATE TABLE products(pid TEXT PRIMARY KEY,server_id INTEGER,code TEXT NOT NULL UNIQUE,barcode TEXT,name TEXT NOT NULL,category TEXT,stock_centi INTEGER NOT NULL DEFAULT 0,manage_stock INTEGER NOT NULL DEFAULT 1,allow_negative INTEGER NOT NULL DEFAULT 0,retail_sen INTEGER NOT NULL DEFAULT 0,bulk_sen INTEGER NOT NULL DEFAULT 0,item_discount_bp INTEGER NOT NULL DEFAULT 0,active INTEGER NOT NULL DEFAULT 1)");
    db.execSQL("CREATE INDEX ix_products_find ON products(name,code)");
    db.execSQL("CREATE INDEX ix_products_barcode ON products(barcode)");
    db.execSQL("CREATE TABLE units(uid TEXT PRIMARY KEY,pid TEXT NOT NULL REFERENCES products(pid),name TEXT NOT NULL,factor_centi INTEGER NOT NULL,barcode TEXT,retail_sen INTEGER NOT NULL DEFAULT 0,bulk_sen INTEGER NOT NULL DEFAULT 0,is_base INTEGER NOT NULL DEFAULT 0,UNIQUE(pid,name))");
    db.execSQL("CREATE INDEX ix_units_barcode ON units(barcode)");
    db.execSQL("CREATE TABLE customers(cid TEXT PRIMARY KEY,name TEXT NOT NULL,number TEXT,discount_bp INTEGER NOT NULL DEFAULT 0,kind TEXT NOT NULL DEFAULT 'member')");
    db.execSQL("CREATE TABLE cart(pid TEXT NOT NULL REFERENCES products(pid),uid TEXT NOT NULL REFERENCES units(uid),qty_centi INTEGER NOT NULL CHECK(qty_centi>0),PRIMARY KEY(pid,uid))");
    db.execSQL("CREATE TABLE pending(pending_id TEXT PRIMARY KEY,name TEXT NOT NULL,snapshot TEXT NOT NULL,created_at TEXT NOT NULL)");
    db.execSQL("CREATE TABLE sales(sale_id TEXT PRIMARY KEY,code TEXT NOT NULL UNIQUE,local_date TEXT NOT NULL,kind TEXT NOT NULL,customer_id TEXT,subtotal_sen INTEGER NOT NULL,item_discount_sen INTEGER NOT NULL,note_discount_sen INTEGER NOT NULL,shipping_sen INTEGER NOT NULL,dp_sen INTEGER NOT NULL,grand_sen INTEGER NOT NULL,due_sen INTEGER NOT NULL,paid_sen INTEGER NOT NULL,change_sen INTEGER NOT NULL,payment TEXT NOT NULL,receipt TEXT NOT NULL,sync_state TEXT NOT NULL DEFAULT 'pending')");
    db.execSQL("CREATE TABLE sale_lines(line_id TEXT PRIMARY KEY,sale_id TEXT NOT NULL REFERENCES sales(sale_id),pid TEXT,uid TEXT,code TEXT,name TEXT,unit TEXT,factor_centi INTEGER,qty_centi INTEGER,price_sen INTEGER,discount_sen INTEGER,total_sen INTEGER)");
    db.execSQL("CREATE TABLE movements(move_id TEXT PRIMARY KEY,sale_id TEXT NOT NULL REFERENCES sales(sale_id),pid TEXT NOT NULL REFERENCES products(pid),delta_centi INTEGER NOT NULL)");
    db.execSQL("CREATE TABLE outbox(event_id TEXT PRIMARY KEY,sale_id TEXT NOT NULL REFERENCES sales(sale_id),payload TEXT NOT NULL,state TEXT NOT NULL DEFAULT 'pending',last_error TEXT,attempts INTEGER NOT NULL DEFAULT 0)");
    db.execSQL("CREATE TABLE settings(k TEXT PRIMARY KEY,v TEXT NOT NULL)");
    db.execSQL("CREATE TABLE print_jobs(id TEXT PRIMARY KEY,sale_id TEXT REFERENCES sales(sale_id),receipt TEXT NOT NULL,state TEXT NOT NULL DEFAULT 'queued',error TEXT)");
    String deviceUuid=UUID.randomUUID().toString();
    put(db,"device_uuid",deviceUuid);
    put(db,"device_code","T"+deviceUuid.substring(0,6).toUpperCase(Locale.US));
    put(db,"server_url",DEFAULT_URL);
    put(db,"receipt_header","TECHTONA POS TOKO");
    put(db,"receipt_footer","Terima kasih atas kunjungannya");
    put(db,"receipt_mode","manual");
    put(db,"sale_kind","eceran");
  }
  @Override public void onUpgrade(SQLiteDatabase d,int oldV,int newV) {throw new IllegalStateException("Database migration is required; no destructive upgrade");}
  static String now(){SimpleDateFormat f=new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX",Locale.US);f.setTimeZone(TimeZone.getTimeZone("Asia/Makassar"));return f.format(new Date());}
  static String date(){SimpleDateFormat f=new SimpleDateFormat("yyyyMMdd",Locale.US);f.setTimeZone(TimeZone.getTimeZone("Asia/Makassar"));return f.format(new Date());}
  static long sen(Object v) {try{return new BigDecimal(String.valueOf(v==null?"0":v)).multiply(new BigDecimal("100")).setScale(0,RoundingMode.HALF_UP).longValueExact();}catch(Exception e){return 0;}}
  static long centi(Object v){return sen(v);}
  static String rupiah(long value){return "Rp "+String.format(new Locale("id","ID"),"%,d",value/100);}
  static long asLong(JSONObject o,String key,long fallback) {try {return o.has(key)&&!o.isNull(key)?o.getLong(key):fallback;}catch(Exception e){return fallback;}}
  static String val(JSONObject o,String key,String fallback){String s=o.optString(key,fallback);return s==null||s.isEmpty()?fallback:s;}
  static long rupiahToSen(String text) throws Exception {String s=text.trim().replace(".","").replace(",","");if(!s.matches("\\d{1,13}"))throw new Exception("Nominal harus angka rupiah tanpa desimal");return Math.multiplyExact(Long.parseLong(s),100);}
  static void put(SQLiteDatabase d,String k,String v){ContentValues c=new ContentValues();c.put("k",k);c.put("v",v);d.insertWithOnConflict("settings",null,c,SQLiteDatabase.CONFLICT_REPLACE);}
  void set(String k,String v){put(getWritableDatabase(),k,v);}
  String get(String k,String def){try(Cursor c=getReadableDatabase().rawQuery("SELECT v FROM settings WHERE k=?",new String[]{k})){return c.moveToFirst()?c.getString(0):def;}}
  int count(String table){String safe=Arrays.asList("products","customers","cart","pending","sales","outbox").contains(table)?table:"products";try(Cursor c=getReadableDatabase().rawQuery("SELECT COUNT(*) FROM "+safe,null)){c.moveToFirst();return c.getInt(0);}}
  int unsynced(){try(Cursor c=getReadableDatabase().rawQuery("SELECT COUNT(*) FROM outbox WHERE state!='synced'",null)){c.moveToFirst();return c.getInt(0);}}
  JSONArray list(String query,String[] args) {
    JSONArray out=new JSONArray();
    try(Cursor c=getReadableDatabase().rawQuery(query,args)){
      while(c.moveToNext()){JSONObject o=new JSONObject();for(int i=0;i<c.getColumnCount();i++){try {switch(c.getType(i)){case Cursor.FIELD_TYPE_INTEGER:o.put(c.getColumnName(i),c.getLong(i));break;case Cursor.FIELD_TYPE_FLOAT:o.put(c.getColumnName(i),c.getDouble(i));break;default:o.put(c.getColumnName(i),c.isNull(i)?JSONObject.NULL:c.getString(i));}}catch(Exception e){}}out.put(o);}
    }return out;
  }
  JSONObject first(String query,String... args){JSONArray a=list(query,args);return a.length()>0?a.optJSONObject(0):null;}
  JSONArray products(String q){String like="%"+q.trim()+"%";return list("SELECT p.*,u.uid base_uid,u.name base_unit,u.factor_centi FROM products p LEFT JOIN units u ON u.pid=p.pid AND u.is_base=1 WHERE p.active=1 AND (p.name LIKE ? OR p.code LIKE ? OR p.barcode LIKE ? OR u.barcode LIKE ?) ORDER BY p.name LIMIT 80",new String[]{like,like,like,like});}
  JSONArray units(String pid){return list("SELECT * FROM units WHERE pid=? ORDER BY is_base DESC,name",new String[]{pid});}
  JSONArray customers(){return list("SELECT * FROM customers ORDER BY name LIMIT 1000",null);}
  JSONArray cart(){return list("SELECT c.pid,c.uid,c.qty_centi,p.name,p.code,p.stock_centi,p.manage_stock,p.allow_negative,p.retail_sen p_retail,p.bulk_sen p_bulk,p.item_discount_bp,u.name unit_name,u.factor_centi,u.retail_sen u_retail,u.bulk_sen u_bulk,u.is_base FROM cart c JOIN products p ON p.pid=c.pid JOIN units u ON u.uid=c.uid ORDER BY p.name,u.is_base DESC",null);}
  void changeCart(String pid,String uid,long delta) throws Exception{
    SQLiteDatabase d=getWritableDatabase();d.beginTransaction();
    try{
      JSONObject u=first("SELECT * FROM units WHERE pid=? AND uid=?",pid,uid);
      if(u==null)throw new Exception("Satuan tidak ditemukan");
      JSONObject c=first("SELECT qty_centi FROM cart WHERE pid=? AND uid=?",pid,uid);
      long quantity=(c==null?0:asLong(c,"qty_centi",0))+delta;
      if(quantity<=0){d.execSQL("DELETE FROM cart WHERE pid=? AND uid=?",new Object[]{pid,uid});}
      else {
        if(quantity>100000000L)throw new Exception("Jumlah terlalu besar");
        ContentValues cv=new ContentValues();cv.put("pid",pid);cv.put("uid",uid);cv.put("qty_centi",quantity);d.insertWithOnConflict("cart",null,cv,SQLiteDatabase.CONFLICT_REPLACE);
      }
      verifyStock(d);d.setTransactionSuccessful();
    } finally{d.endTransaction();}
  }
  private void verifyStock(SQLiteDatabase d)throws Exception{
    try(Cursor c=d.rawQuery("SELECT p.name,p.stock_centi,p.allow_negative,COALESCE(SUM(c.qty_centi*u.factor_centi/100),0) need FROM products p JOIN cart c ON c.pid=p.pid JOIN units u ON u.uid=c.uid WHERE p.manage_stock=1 GROUP BY p.pid",null)) {
      while(c.moveToNext())if(c.getInt(2)==0 && c.getLong(3)>c.getLong(1))
        throw new Exception("Stok "+c.getString(0)+" kurang. Tersedia "+c.getLong(1)/100.0+" unit dasar.");
    }
  }
  void clearCart(){getWritableDatabase().execSQL("DELETE FROM cart");}
  void savePending(String name)throws Exception{
    JSONArray a=cart();if(a.length()==0)throw new Exception("Keranjang kosong");
    JSONObject snapshot=new JSONObject();snapshot.put("lines",a);snapshot.put("kind",get("sale_kind","eceran"));snapshot.put("customer",get("selected_customer",""));snapshot.put("discount",get("note_discount","0"));snapshot.put("shipping",get("shipping","0"));snapshot.put("dp",get("dp","0"));
    SQLiteDatabase d=getWritableDatabase();d.beginTransaction();
    try{
      ContentValues v=new ContentValues();v.put("pending_id",UUID.randomUUID().toString());v.put("name",name);v.put("snapshot",snapshot.toString());v.put("created_at",now());d.insertOrThrow("pending",null,v);
      d.execSQL("DELETE FROM cart");d.setTransactionSuccessful();
    }finally{d.endTransaction();}
  }
  JSONArray pending(){return list("SELECT pending_id,name,created_at FROM pending ORDER BY created_at DESC",null);}
  void resumePending(String id)throws Exception{
    if(count("cart")!=0)throw new Exception("Kosongkan keranjang aktif sebelum melanjutkan pending.");
    JSONObject p=first("SELECT * FROM pending WHERE pending_id=?",id);if(p==null)throw new Exception("Pending tidak ditemukan");
    JSONObject snap=new JSONObject(p.optString("snapshot","{}"));JSONArray lines=snap.optJSONArray("lines");
    SQLiteDatabase d=getWritableDatabase();d.beginTransaction();
    try{
      if(lines!=null)for(int i=0;i<lines.length();i++){
        JSONObject l=lines.getJSONObject(i);ContentValues c=new ContentValues();c.put("pid",l.getString("pid"));c.put("uid",l.getString("uid"));c.put("qty_centi",l.getLong("qty_centi"));d.insertOrThrow("cart",null,c);
      }
      put(d,"sale_kind",snap.optString("kind","eceran"));put(d,"selected_customer",snap.optString("customer",""));
      put(d,"note_discount",snap.optString("discount","0"));put(d,"shipping",snap.optString("shipping","0"));put(d,"dp",snap.optString("dp","0"));
      verifyStock(d);
      d.execSQL("DELETE FROM pending WHERE pending_id=?",new Object[]{id});d.setTransactionSuccessful();
    }finally{d.endTransaction();}
  }
  void deletePending(String id){getWritableDatabase().execSQL("DELETE FROM pending WHERE pending_id=?",new Object[]{id});}
  static class Quote {JSONArray lines=new JSONArray();long subtotal,discount,memberDiscount,noteDiscount,shipping,dp,grand,due;String customerName=""; }
  Quote quote()throws Exception{
    JSONArray rows=cart();if(rows.length()==0)throw new Exception("Keranjang kosong");
    Quote q=new Quote();String kind=get("sale_kind","eceran");
    String cid=get("selected_customer","");JSONObject customer=cid.isEmpty()?null:first("SELECT * FROM customers WHERE cid=?",cid);
    long memberBp=customer==null?0:asLong(customer,"discount_bp",0);
    if(customer!=null)q.customerName=customer.optString("name","");
    for(int i=0;i<rows.length();i++){
      JSONObject r=rows.getJSONObject(i);long qty=r.getLong("qty_centi");boolean isBase=r.getInt("is_base")==1;
      long retail=isBase?r.getLong("p_retail"):r.getLong("u_retail");
      long bulk=isBase?r.getLong("p_bulk"):r.getLong("u_bulk");
      if(retail<=0)retail=r.getLong("p_retail");
      if(bulk<=0)bulk=retail;
      long price=(customer!=null||"grosir".equals(kind))?bulk:retail;
      long discBp=customer!=null?memberBp:("eceran".equals(kind)?asLong(r,"item_discount_bp",0):0);
      long gross=price*qty/100;
      long disc=(gross*discBp+5000)/10000;
      JSONObject line=new JSONObject();line.put("pid",r.getString("pid"));line.put("uid",r.getString("uid"));
      line.put("name",r.getString("name"));line.put("code",r.getString("code"));line.put("unit",r.getString("unit_name"));
      line.put("qty_centi",qty);line.put("factor_centi",r.getLong("factor_centi"));
      line.put("price_sen",price);line.put("gross_sen",gross);line.put("discount_sen",disc);line.put("total_sen",gross-disc);
      q.lines.put(line);q.subtotal+=gross;q.discount+=disc;if(customer!=null)q.memberDiscount+=disc;
    }
    long bp=Long.parseLong(get("note_discount","0"));if(bp<0||bp>500)throw new Exception("Diskon nota offline maksimal 5% untuk keamanan. Lebih besar memerlukan persetujuan admin online.");
    long before=q.subtotal-q.discount;
    q.noteDiscount=(before*bp+5000)/10000;
    q.shipping=sen(get("shipping","0"));q.dp=sen(get("dp","0"));
    if(q.shipping<0||q.dp<0)throw new Exception("Ongkir/DP tidak valid.");
    q.grand=Math.max(0,before-q.noteDiscount)+q.shipping;
    if(q.dp>q.grand)throw new Exception("DP tidak boleh melebihi total.");
    q.due=q.grand-q.dp;return q;
  }
  static class Sale {String uuid,note,receipt;long change;}
  Sale checkout(String method,long paidSen)throws Exception{
    if(!Arrays.asList("cash","debit","transfer","qris","tiktok","shopee").contains(method))throw new Exception("Jenis pembayaran tidak valid");
    SQLiteDatabase d=getWritableDatabase();d.beginTransaction();
    try{
      verifyStock(d);Quote q=quote();if(paidSen<q.due)throw new Exception("Nominal bayar kurang dari total tagihan");
      String uuid=UUID.randomUUID().toString();String kind=get("sale_kind","eceran");
      String prefix="grosir".equals(kind)?"GSR":"ECR";
      String device=get("device_code","T01").replaceAll("[^A-Za-z0-9]","");
      if(device.isEmpty())device="T01";
      String today=date();String key="counter_"+prefix+today;
      long seq=Long.parseLong(get(key,"0"))+1;put(d,key,String.valueOf(seq));
      String note=prefix+today+"-"+device+"-"+String.format(Locale.US,"%05d",seq);
      long change=paidSen-q.due;String customerId=get("selected_customer","");
      StringBuilder sb=new StringBuilder();
      sb.append(get("receipt_header","TECHTONA POS")).append("\n");
      sb.append("-------------------------------\n").append(note).append("\n").append(now()).append("\n");
      for(int i=0;i<q.lines.length();i++){
        JSONObject l=q.lines.getJSONObject(i);
        sb.append(l.optString("name")).append("\n").append(l.getLong("qty_centi")/100.0).append(" ").append(l.optString("unit")).append(" x ").append(rupiah(l.getLong("price_sen"))).append("\n");
        if(l.getLong("discount_sen")>0)sb.append("Diskon: -").append(rupiah(l.getLong("discount_sen"))).append("\n");
        sb.append("  ").append(rupiah(l.getLong("total_sen"))).append("\n");
      }
      sb.append("-------------------------------\n").append("Subtotal: ").append(rupiah(q.subtotal)).append("\n");
      sb.append("Diskon item: ").append(rupiah(q.discount)).append("\nDiskon nota: ").append(rupiah(q.noteDiscount)).append("\n");
      if(q.shipping>0)sb.append("Ongkir: ").append(rupiah(q.shipping)).append("\n");
      sb.append("TOTAL: ").append(rupiah(q.grand)).append("\nDP: ").append(rupiah(q.dp)).append("\nTagihan: ").append(rupiah(q.due)).append("\n");
      sb.append("Bayar (").append(method).append("): ").append(rupiah(paidSen)).append("\nKembali: ").append(rupiah(change)).append("\n");
      sb.append("STATUS: DISIMPAN LOKAL / BELUM SINKRON\n").append(get("receipt_footer","Terima kasih")).append("\n\n");
      ContentValues sale=new ContentValues();sale.put("sale_id",uuid);sale.put("code",note);sale.put("local_date",now());sale.put("kind",kind);sale.put("customer_id",customerId);
      sale.put("subtotal_sen",q.subtotal);sale.put("item_discount_sen",q.discount);sale.put("note_discount_sen",q.noteDiscount);sale.put("shipping_sen",q.shipping);
      sale.put("dp_sen",q.dp);sale.put("grand_sen",q.grand);sale.put("due_sen",q.due);sale.put("paid_sen",paidSen);sale.put("change_sen",change);sale.put("payment",method);sale.put("receipt",sb.toString());
      d.insertOrThrow("sales",null,sale);
      JSONArray eventLines=new JSONArray();
      for(int i=0;i<q.lines.length();i++){
        JSONObject line=q.lines.getJSONObject(i);
        ContentValues v=new ContentValues();String id=UUID.randomUUID().toString();v.put("line_id",id);v.put("sale_id",uuid);
        v.put("pid",line.getString("pid"));v.put("uid",line.getString("uid"));v.put("code",line.getString("code"));v.put("name",line.getString("name"));
        v.put("unit",line.getString("unit"));v.put("factor_centi",line.getLong("factor_centi"));v.put("qty_centi",line.getLong("qty_centi"));v.put("price_sen",line.getLong("price_sen"));
        v.put("discount_sen",line.getLong("discount_sen"));v.put("total_sen",line.getLong("total_sen"));d.insertOrThrow("sale_lines",null,v);
        JSONObject p=first("SELECT manage_stock FROM products WHERE pid=?",line.getString("pid"));
        if(p!=null&&p.optInt("manage_stock",1)==1){
          long delta=-line.getLong("qty_centi")*line.getLong("factor_centi")/100;
          d.execSQL("UPDATE products SET stock_centi=stock_centi+? WHERE pid=?",new Object[]{delta,line.getString("pid")});
          ContentValues mov=new ContentValues();mov.put("move_id",UUID.randomUUID().toString());mov.put("sale_id",uuid);mov.put("pid",line.getString("pid"));mov.put("delta_centi",delta);d.insertOrThrow("movements",null,mov);
        }
        line.put("line_uuid",id);eventLines.put(line);
      }
      JSONObject payload=new JSONObject();payload.put("client_tx_id",uuid);payload.put("kode_penjualan",note);payload.put("tipe_penjualan",kind);
      payload.put("customer_uuid",customerId);payload.put("subtotal_sen",q.subtotal);payload.put("diskon_barang_total_sen",q.discount);
      payload.put("diskon_nota_sen",q.noteDiscount);payload.put("member_diskon_sen",q.memberDiscount);
      payload.put("ongkir_sen",q.shipping);payload.put("dp_sen",q.dp);payload.put("grand_total_sen",q.grand);payload.put("total_bayar_sen",q.due);
      payload.put("bayar_sen",paidSen);payload.put("kembali_sen",change);payload.put("jenis_bayar",method);payload.put("details",eventLines);
      String eventId=UUID.randomUUID().toString();JSONObject env=new JSONObject();env.put("device_uuid",get("device_uuid",""));
      JSONObject event=new JSONObject();event.put("event_uuid",eventId);event.put("entity_type","sale");event.put("entity_uuid",uuid);event.put("op_type","create");event.put("created_utc",new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'",Locale.US){{setTimeZone(TimeZone.getTimeZone("UTC"));}}.format(new Date()));event.put("payload",payload);
      JSONArray events=new JSONArray();events.put(event);env.put("events",events);
      ContentValues out=new ContentValues();out.put("event_id",eventId);out.put("sale_id",uuid);out.put("payload",env.toString());d.insertOrThrow("outbox",null,out);
      ContentValues print=new ContentValues();print.put("id",UUID.randomUUID().toString());print.put("sale_id",uuid);print.put("receipt",sb.toString());d.insertOrThrow("print_jobs",null,print);
      d.execSQL("DELETE FROM cart");put(d,"note_discount","0");put(d,"shipping","0");put(d,"dp","0");d.setTransactionSuccessful();
      Sale done=new Sale();done.uuid=uuid;done.note=note;done.receipt=sb.toString();done.change=change;return done;
    }finally{d.endTransaction();}
  }
  JSONArray sales(){return list("SELECT sale_id,code,local_date,grand_sen,payment,sync_state FROM sales ORDER BY local_date DESC LIMIT 200",null);}
  JSONObject sale(String id){return first("SELECT * FROM sales WHERE sale_id=?",id);}
  JSONArray outbox(){return list("SELECT * FROM outbox WHERE state IN ('pending','retry') ORDER BY rowid LIMIT 20",null);}
  void markSynced(String eventId){SQLiteDatabase d=getWritableDatabase();d.beginTransaction();try{d.execSQL("UPDATE outbox SET state='synced',last_error=NULL WHERE event_id=?",new Object[]{eventId});d.execSQL("UPDATE sales SET sync_state='synced' WHERE sale_id=(SELECT sale_id FROM outbox WHERE event_id=?)",new Object[]{eventId});d.setTransactionSuccessful();}finally{d.endTransaction();}}
  void markError(String eventId,String error){getWritableDatabase().execSQL("UPDATE outbox SET attempts=attempts+1,state='retry',last_error=? WHERE event_id=?",new Object[]{error,eventId});}
  void markConflict(String eventId,String reason){SQLiteDatabase d=getWritableDatabase();d.beginTransaction();try{d.execSQL("UPDATE outbox SET state='conflict',last_error=? WHERE event_id=?",new Object[]{reason,eventId});d.execSQL("UPDATE sales SET sync_state='conflict' WHERE sale_id=(SELECT sale_id FROM outbox WHERE event_id=?)",new Object[]{eventId});d.setTransactionSuccessful();}finally{d.endTransaction();}}
  void importMaster(JSONObject root)throws Exception{
    if(unsynced()>0)throw new Exception("Ada transaksi belum sinkron. Impor ulang master ditahan untuk mencegah stok lokal tertimpa.");
    if(count("cart")>0||count("pending")>0)throw new Exception("Keranjang dan pending harus kosong sebelum mengimpor master.");
    JSONObject data=root.optJSONObject("data");if(data==null)data=root;JSONObject items=data.optJSONObject("items");if(items==null)items=data;
    JSONArray ps=items.optJSONArray("products");if(ps==null)ps=items.optJSONArray("barang");if(ps==null)throw new Exception("JSON harus memuat array products");
    JSONArray us=items.optJSONArray("units");JSONArray cs=items.optJSONArray("customers");
    SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
    try{
      for(int i=0;i<ps.length();i++){
        JSONObject p=ps.getJSONObject(i);String pid=val(p,"uuid","server:barang:"+val(p,"server_id",val(p,"id",String.valueOf(i+1))));
        String code=val(p,"kode_barang",val(p,"code",pid));String name=val(p,"nama_barang",val(p,"name",code));
        ContentValues cv=new ContentValues();cv.put("pid",pid);cv.put("server_id",asLong(p,"server_id",asLong(p,"id",i+1)));cv.put("code",code);cv.put("barcode",p.optString("barcode",""));
        cv.put("name",name);cv.put("category",p.optString("kategori",""));
        cv.put("stock_centi",asLong(p,"stok_dasar_centi",p.has("stok")?centi(p.opt("stok")):0));
        cv.put("manage_stock",asLong(p,"kelola_stok",1));cv.put("allow_negative",asLong(p,"boleh_stok_minus",0));
        cv.put("retail_sen",asLong(p,"harga_jual_sen",p.has("harga_jual")?sen(p.opt("harga_jual")):0));
        cv.put("bulk_sen",asLong(p,"harga_grosir_sen",p.has("harga_grosir")?sen(p.opt("harga_grosir")):0));
        cv.put("item_discount_bp",asLong(p,"diskon_persen_bp",p.has("diskon")?centi(p.opt("diskon")):0));
        cv.put("active",asLong(p,"active",asLong(p,"status",1)));
        db.insertWithOnConflict("products",null,cv,SQLiteDatabase.CONFLICT_REPLACE);
        ContentValues base=new ContentValues();base.put("uid","base:"+pid);base.put("pid",pid);base.put("name",val(p,"satuan_dasar",val(p,"satuan","PCS")));
        base.put("factor_centi",100);base.put("is_base",1);base.put("barcode",p.optString("barcode",""));base.put("retail_sen",cv.getAsLong("retail_sen"));base.put("bulk_sen",cv.getAsLong("bulk_sen"));db.insertWithOnConflict("units",null,base,SQLiteDatabase.CONFLICT_REPLACE);
      }
      if(us!=null)for(int i=0;i<us.length();i++){
        JSONObject u=us.getJSONObject(i);String pid=val(u,"product_uuid","server:barang:"+val(u,"id_barang","0"));
        JSONObject p=first("SELECT pid FROM products WHERE pid=?",pid);if(p==null)continue;
        boolean base=u.optInt("is_dasar",0)==1;
        ContentValues uv=new ContentValues();uv.put("uid",base?"base:"+pid:val(u,"uuid","server:satuan:"+val(u,"server_id",val(u,"id",String.valueOf(i)))));
        uv.put("pid",pid);uv.put("name",val(u,"nama_satuan",val(u,"name","PCS")));
        uv.put("factor_centi",asLong(u,"faktor_konversi_centi",u.has("faktor_konversi")?centi(u.opt("faktor_konversi")):100));
        uv.put("barcode",u.optString("barcode",""));uv.put("is_base",base?1:0);
        uv.put("retail_sen",asLong(u,"harga_jual_sen",u.has("harga_jual")?sen(u.opt("harga_jual")):0));
        uv.put("bulk_sen",asLong(u,"harga_grosir_sen",u.has("harga_grosir")?sen(u.opt("harga_grosir")):0));
        db.insertWithOnConflict("units",null,uv,SQLiteDatabase.CONFLICT_REPLACE);
      }
      if(cs!=null)for(int i=0;i<cs.length();i++){
        JSONObject c=cs.getJSONObject(i);ContentValues v=new ContentValues();v.put("cid",val(c,"uuid","server:pelanggan:"+val(c,"server_id",val(c,"id",String.valueOf(i)))));
        v.put("name",val(c,"nama_pelanggan",val(c,"name","Member")));v.put("number",val(c,"no_kartu",""));
        v.put("kind",val(c,"jenis_kartu","member"));v.put("discount_bp",asLong(c,"diskon_persen_bp",c.has("diskon_persen")?centi(c.opt("diskon_persen")):0));db.insertWithOnConflict("customers",null,v,SQLiteDatabase.CONFLICT_REPLACE);
      }
      db.setTransactionSuccessful();
    }finally{db.endTransaction();}
  }
}
