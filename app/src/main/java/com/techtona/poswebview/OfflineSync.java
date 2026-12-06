package com.techtona.poswebview;

import android.app.*;
import android.app.job.*;
import android.content.*;
import android.os.*;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;

public final class OfflineSync {
  private final Context app;
  interface Complete { void done(String message); }
  OfflineSync(Context c){app=c.getApplicationContext();}
  static final int PERIODIC_JOB=12471,ONESHOT_JOB=12472;
  void schedule(){
    OfflineStore db=new OfflineStore(app);
    boolean enabled="1".equals(db.get("sync_enabled","0"));db.close();
    if(!enabled)return;
    JobScheduler scheduler=(JobScheduler)app.getSystemService(Context.JOB_SCHEDULER_SERVICE);
    if(scheduler==null)return;
    JobInfo job=new JobInfo.Builder(PERIODIC_JOB,new ComponentName(app,SyncJob.class))
      .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPeriodic(15*60*1000L)
      .setPersisted(true).build();
    scheduler.schedule(job);
  }
  void scheduleSoon(){
    OfflineStore db=new OfflineStore(app);
    boolean enabled="1".equals(db.get("sync_enabled","0"));db.close();
    if(!enabled)return;
    JobScheduler sch=(JobScheduler)app.getSystemService(Context.JOB_SCHEDULER_SERVICE);
    if(sch==null)return;
    sch.schedule(new JobInfo.Builder(ONESHOT_JOB,new ComponentName(app,SyncJob.class))
      .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setMinimumLatency(1000).setOverrideDeadline(25000).build());
  }
  void runNow(Complete done){new Thread(()->done.done(runSync(app))).start();}
  public static class SyncJob extends JobService {
    @Override public boolean onStartJob(JobParameters params){
      new Thread(()->{
        runSync(getApplicationContext());
        jobFinished(params,false);
      },"techtona-sync").start();return true;
    }
    @Override public boolean onStopJob(JobParameters params){return true;}
  }
  static String runSync(Context context){
    OfflineStore db=new OfflineStore(context);
    try{
      String url=db.get("server_url",OfflineStore.DEFAULT_URL)+"/api/mobile/v1/sync/push";
      String token=loadToken(context);
      if(!"1".equals(db.get("sync_enabled","0")))return "Sinkron otomatis belum diaktifkan. API server harus dipasang lebih dulu.";
      if(token.isEmpty())return "Token API perangkat belum ditetapkan.";
      if(!url.startsWith("https://"))return "Sinkronisasi hanya melalui HTTPS.";
      JSONArray events=db.outbox();if(events.length()==0)return "Seluruh transaksi yang berhasil disinkron sudah dikonfirmasi.";
      int ok=0,conflict=0;
      for(int i=0;i<events.length();i++){
        JSONObject event=events.getJSONObject(i);
        String eventId=event.getString("event_id");
        JSONObject payload=new JSONObject(event.getString("payload"));
        try{
          String response=post(url,token,payload.toString());
          JSONObject answer=new JSONObject(response);
          if(answer.optBoolean("success",false)==false)throw new IOException(answer.optString("message","Server menolak sinkronisasi"));
          JSONArray results=answer.optJSONArray("results");
          if(results==null)throw new IOException("Server tidak mengirim ACK terstruktur.");
          boolean matched=false;
          for(int k=0;k<results.length();k++){
            JSONObject r=results.getJSONObject(k);
            if(!eventId.equals(r.optString("event_uuid")))continue;
            matched=true;String status=r.optString("status");
            if("accepted".equals(status)||"duplicate".equals(status)){db.markSynced(eventId);ok++;}
            else if("needs_review".equals(status)||"rejected".equals(status)){
              db.markConflict(eventId,r.optString("message",status));conflict++;
            }else db.markError(eventId,"Server status "+status);
          }
          if(!matched)throw new IOException("ACK tidak cocok dengan event_uuid transaksi");
        }catch(Exception e){
          db.markError(eventId,e.getMessage()==null?"Gagal terhubung":e.getMessage());return "Tersinkron "+ok+", konflik "+conflict+". Sisa "+db.unsynced()+". Error: "+e.getMessage();
        }
      }
      db.set("last_sync",OfflineStore.now());
      return "Sinkron sukses "+ok+" nota; konflik "+conflict+"; sisa "+db.unsynced()+".";
    }catch(Exception e){return "Sinkron gagal: "+e.getMessage();}
    finally{db.close();}
  }
  private static String post(String url,String token,String data)throws Exception{
    URL u=new URL(url);
    if(!"https".equalsIgnoreCase(u.getProtocol()))throw new IOException("HTTPS diperlukan");
    HttpURLConnection conn=(HttpURLConnection)u.openConnection();conn.setRequestMethod("POST");
    conn.setConnectTimeout(12000);conn.setReadTimeout(20000);conn.setDoOutput(true);
    conn.setRequestProperty("Authorization","Bearer "+token);
    conn.setRequestProperty("Content-Type","application/json; charset=utf-8");
    conn.setRequestProperty("Accept","application/json");
    try(OutputStream out=conn.getOutputStream()){out.write(data.getBytes(StandardCharsets.UTF_8));}
    int status=conn.getResponseCode();
    InputStream stream=status>=400?conn.getErrorStream():conn.getInputStream();
    if(stream==null)throw new IOException("Server HTTP "+status);
    ByteArrayOutputStream buf=new ByteArrayOutputStream();byte[] b=new byte[4096];int n;
    try(InputStream input=stream){while((n=input.read(b))>0){buf.write(b,0,n);if(buf.size()>1024*1024)throw new IOException("Response terlalu besar");}}
    String body=buf.toString("UTF-8");if(status>=400)throw new IOException("HTTP "+status+" "+body.substring(0,Math.min(200,body.length())));
    return body;
  }
  private static final String PREF="techtona_offline_v2_secret",ALIAS="techtona-offline-api";
  static void saveToken(Context c,String token)throws Exception {
    KeyStore keystore=KeyStore.getInstance("AndroidKeyStore");keystore.load(null);
    if(!keystore.containsAlias(ALIAS)){
      KeyGenerator kg=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
      kg.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build());
      kg.generateKey();
    }
    SecretKey key=((KeyStore.SecretKeyEntry)keystore.getEntry(ALIAS,null)).getSecretKey();
    Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key);
    byte[] encrypted=cipher.doFinal(token.getBytes(StandardCharsets.UTF_8));
    c.getSharedPreferences(PREF,0).edit().putString("ct",Base64.encodeToString(encrypted,Base64.NO_WRAP))
      .putString("iv",Base64.encodeToString(cipher.getIV(),Base64.NO_WRAP)).apply();
  }
  private static String loadToken(Context c){
    try{
      android.content.SharedPreferences p=c.getSharedPreferences(PREF,0);
      String ct=p.getString("ct",""),iv=p.getString("iv","");
      if(ct.isEmpty()||iv.isEmpty())return "";
      KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
      SecretKey key=((KeyStore.SecretKeyEntry)ks.getEntry(ALIAS,null)).getSecretKey();
      Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.DECRYPT_MODE,key,new GCMParameterSpec(128,Base64.decode(iv,Base64.DEFAULT)));
      return new String(cipher.doFinal(Base64.decode(ct,Base64.DEFAULT)),StandardCharsets.UTF_8);
    }catch(Exception e){return "";}
  }
}
