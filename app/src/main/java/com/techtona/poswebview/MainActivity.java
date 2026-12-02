package com.techtona.poswebview;

import android.Manifest;
import android.app.*;
import android.os.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.net.*;
import android.print.PrintManager;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import android.text.InputType;

public class MainActivity extends Activity {
    private static final String DEFAULT_URL = "https://techtonabalideveloped.com/pos_fashion/public/";
    private static final int PICK_FILE = 42, CAMERA_PERMISSION = 43;
    private WebView web;
    private FrameLayout frame;
    private View errorView;
    private ProgressBar progress;
    private android.content.SharedPreferences settings;
    private ValueCallback<Uri[]> fileCallback;
    private PermissionRequest cameraRequest;
    private long backPressedAt;
    private BluetoothPrinter btPrinter;

    private int dp(int n) { return (int)(getResources().getDisplayMetrics().density*n+0.5f); }
    private boolean validUrl(String url) {
        try {
            Uri u = Uri.parse(url);
            return "https".equalsIgnoreCase(u.getScheme()) && u.getHost()!=null
                && u.getHost().length()>0 && u.getEncodedUserInfo()==null;
        } catch(Exception e) { return false; }
    }
    private String home() { return settings.getString("url", DEFAULT_URL); }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        settings = getSharedPreferences("techtona", MODE_PRIVATE);
        btPrinter = new BluetoothPrinter(this,settings);
        if(settings.getBoolean("landscape", true))
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setBackgroundColor(Color.rgb(15,31,56));
        setContentView(layout);
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(8),dp(2),dp(8),dp(2));
        bar.setBackgroundColor(Color.rgb(15,31,56));
        layout.addView(bar,new LinearLayout.LayoutParams(-1,dp(43)));
        TextView title = new TextView(this);
        title.setText("TECHTONA POS");
        title.setTextColor(Color.WHITE);
        title.setTextSize(14);
        title.setTypeface(null,1);
        bar.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        addAction(bar,"Home",()->web.loadUrl(home()));
        addAction(bar,"Refresh",()->web.reload());
        addAction(bar,"Menu",()->showMenu());
        frame = new FrameLayout(this);
        layout.addView(frame,new LinearLayout.LayoutParams(-1,0,1));
        web = new WebView(this);
        configure(web,false);
        frame.addView(web,new FrameLayout.LayoutParams(-1,-1));
        progress = new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        frame.addView(progress,new FrameLayout.LayoutParams(-1,dp(3),Gravity.TOP));
        progress.setVisibility(View.GONE);
        LinearLayout offline = new LinearLayout(this);
        offline.setGravity(Gravity.CENTER);
        offline.setOrientation(LinearLayout.VERTICAL);
        offline.setBackgroundColor(Color.WHITE);
        TextView msg = new TextView(this);
        msg.setText("Tidak dapat membuka POS. Periksa koneksi internet.");
        msg.setGravity(Gravity.CENTER);
        offline.addView(msg);
        Button retry = new Button(this);
        retry.setText("Coba Lagi");
        offline.addView(retry);
        retry.setOnClickListener(v->{errorView.setVisibility(View.GONE);web.reload();});
        errorView=offline;
        frame.addView(errorView,new FrameLayout.LayoutParams(-1,-1));
        errorView.setVisibility(View.GONE);
        String target=home();
        web.loadUrl(validUrl(target)?target:DEFAULT_URL);
    }
    private void addAction(LinearLayout bar,String name,Runnable action) {
        TextView b = new TextView(this);
        b.setText(name);
        b.setTextColor(Color.WHITE);
        b.setGravity(Gravity.CENTER);
        b.setTextSize(12);
        b.setPadding(dp(8),0,dp(8),0);
        bar.addView(b,new LinearLayout.LayoutParams(-2,dp(42)));
        b.setOnClickListener(v->action.run());
    }
    private void configure(WebView view,boolean popup) {
        WebSettings w=view.getSettings();
        w.setJavaScriptEnabled(true);
        w.setDomStorageEnabled(true);
        w.setUseWideViewPort(true);
        w.setLoadWithOverviewMode(false);
        w.setTextZoom(100);
        w.setAllowFileAccess(false);
        w.setAllowContentAccess(true);
        w.setAllowFileAccessFromFileURLs(false);
        w.setAllowUniversalAccessFromFileURLs(false);
        w.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        w.setJavaScriptCanOpenWindowsAutomatically(true);
        w.setSupportMultipleWindows(true);
        if(Build.VERSION.SDK_INT>=26) w.setSafeBrowsingEnabled(true);
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(view,false);
        view.addJavascriptInterface(new NativePrinterApi(view),"TechtonaAndroid");
        view.setWebViewClient(new WebViewClient(){
            @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest req) {
                Uri u=req.getUrl();
                String trusted=Uri.parse(home()).getHost();
                if ("https".equalsIgnoreCase(u.getScheme())
                    && trusted!=null && trusted.equalsIgnoreCase(u.getHost())
                    && u.getPath()!=null && u.getPath().endsWith("/assets/js/printer_bridge_client.js")) {
                    try {
                        java.io.InputStream script=getAssets().open("native_printer_bridge.js");
                        return new WebResourceResponse("application/javascript","UTF-8",200,"OK",
                            java.util.Collections.singletonMap("Cache-Control","no-store"),script);
                    }catch(Exception ex){ android.util.Log.e("Techtona","Native print script unavailable",ex); }
                }
                return super.shouldInterceptRequest(v,req);
            }
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest req) {
                Uri uri=req.getUrl();
                String scheme=uri.getScheme();
                if("https".equalsIgnoreCase(scheme)) return false;
                if("tel".equalsIgnoreCase(scheme)||"mailto".equalsIgnoreCase(scheme)){
                    try{startActivity(new Intent(Intent.ACTION_VIEW,uri));}catch(Exception e){}
                }
                return true;
            }
            @Override public void onReceivedSslError(WebView v,android.webkit.SslErrorHandler h,android.net.http.SslError e) {
                h.cancel();
                Toast.makeText(MainActivity.this,"SSL tidak valid",Toast.LENGTH_LONG).show();
            }
            @Override public void onPageStarted(WebView v,String u,Bitmap icon) {
                if(!popup && errorView!=null)errorView.setVisibility(View.GONE);
            }
            @Override public void onReceivedError(WebView v,WebResourceRequest req,WebResourceError err) {
                if(!popup && req.isForMainFrame() && errorView!=null) errorView.setVisibility(View.VISIBLE);
            }
        });
        view.setWebChromeClient(new WebChromeClient(){
            @Override public void onProgressChanged(WebView v,int p) {
                if(!popup && progress!=null) {
                    progress.setProgress(p);
                    progress.setVisibility(p>=100?View.GONE:View.VISIBLE);
                }
            }
            @Override public boolean onShowFileChooser(WebView v,ValueCallback<Uri[]> cb,FileChooserParams params) {
                if(fileCallback!=null)fileCallback.onReceiveValue(null);
                fileCallback=cb;
                try {
                    startActivityForResult(params.createIntent(),PICK_FILE);
                    return true;
                }catch(Exception e){
                    fileCallback.onReceiveValue(null);
                    fileCallback=null;
                    return false;
                }
            }
            @Override public void onPermissionRequest(PermissionRequest req) {
                runOnUiThread(()->cameraPermission(req));
            }
            @Override public boolean onCreateWindow(WebView v,boolean dialog,boolean gesture,Message result) {
                openWindow(result);
                return true;
            }
        });
        view.setDownloadListener((url,agent,disposition,mime,length)->download(url,agent,disposition,mime));
    }
    private class NativePrinterApi {
        private final WebView target;
        NativePrinterApi(WebView target){this.target=target;}
        @JavascriptInterface public String getPrinterName(){return btPrinter.printerName();}
        @JavascriptInterface public boolean isAutoPrint(){return btPrinter.autoPrint();}
        @JavascriptInterface public int getPaperWidth(){return btPrinter.paperWidth();}
        @JavascriptInterface public int getCopies(){return btPrinter.copies();}
        @JavascriptInterface public void printText(String id,String text,int copies) {
            runOnUiThread(() -> {
                final Uri page=Uri.parse(target.getUrl()==null?"":target.getUrl());
                final Uri configured=Uri.parse(home());
                if (!"https".equalsIgnoreCase(page.getScheme())
                    || configured.getHost()==null
                    || !configured.getHost().equalsIgnoreCase(page.getHost())) {
                    resolve(id,false,"Sumber print tidak diizinkan.",target);
                    return;
                }
                btPrinter.send(text,copies,(ok,msg)->resolve(id,ok,msg,target));
            });
        }
    }
    private void resolve(String id,boolean ok,String msg,WebView target) {
        runOnUiThread(()->{
            try {
                String script="window.__TechtonaBTResolved("
                    + org.json.JSONObject.quote(id==null?"":id)+","
                    +(ok?"true":"false")+","
                    +org.json.JSONObject.quote(msg==null?"":msg)+");";
                target.evaluateJavascript(script,null);
            }catch(Exception ignored){}
        });
    }
    private void cameraPermission(PermissionRequest req) {
        String requested=req.getOrigin()==null?null:req.getOrigin().getHost();
        String allowed=Uri.parse(home()).getHost();
        if(allowed==null || !allowed.equalsIgnoreCase(requested)) { req.deny(); return; }
        boolean camera=false;
        for(String resource:req.getResources()) if(PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(resource))camera=true;
        if(!camera){req.deny();return;}
        if(checkSelfPermission(Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED)
            req.grant(new String[]{PermissionRequest.RESOURCE_VIDEO_CAPTURE});
        else{
            cameraRequest=req;
            requestPermissions(new String[]{Manifest.permission.CAMERA},CAMERA_PERMISSION);
        }
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){
        super.onRequestPermissionsResult(code,permissions,results);
        if(code==BluetoothPrinter.BLUETOOTH_PERMISSION_REQUEST) {
            if(results.length>0 && results[0]==PackageManager.PERMISSION_GRANTED)
                new AlertDialog.Builder(this).setMessage("Izin Bluetooth diberikan. Pilih printer dari Menu APK → Printer Bluetooth.").setPositiveButton("OK",null).show();
            else Toast.makeText(this,"Izin Nearby devices diperlukan untuk mencetak.",Toast.LENGTH_LONG).show();
        }
        if(code==CAMERA_PERMISSION && cameraRequest!=null){
            if(results.length>0 && results[0]==PackageManager.PERMISSION_GRANTED)
                cameraRequest.grant(new String[]{PermissionRequest.RESOURCE_VIDEO_CAPTURE});
            else cameraRequest.deny();
            cameraRequest=null;
        }
    }
    private void openWindow(Message msg){
        Dialog dialog=new Dialog(this,android.R.style.Theme_Material_Light_NoActionBar_Fullscreen);
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        Button close=new Button(this);
        close.setText("Tutup nota");
        root.addView(close);
        WebView popup=new WebView(this);
        configure(popup,true);
        root.addView(popup,new LinearLayout.LayoutParams(-1,0,1));
        dialog.setContentView(root);
        close.setOnClickListener(v->dialog.dismiss());
        dialog.setOnDismissListener(d->popup.destroy());
        dialog.show();
        ((WebView.WebViewTransport)msg.obj).setWebView(popup);
        msg.sendToTarget();
    }
    private void download(String url,String agent,String disposition,String mime){
        if(!validUrl(url))return;
        try{
            String filename=URLUtil.guessFileName(url,disposition,mime);
            DownloadManager.Request request=new DownloadManager.Request(Uri.parse(url));
            request.setTitle(filename);
            request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            request.setDestinationInExternalFilesDir(this,Environment.DIRECTORY_DOWNLOADS,filename);
            String cookie=CookieManager.getInstance().getCookie(url);
            if(cookie!=null)request.addRequestHeader("Cookie",cookie);
            if(agent!=null)request.addRequestHeader("User-Agent",agent);
            ((DownloadManager)getSystemService(DOWNLOAD_SERVICE)).enqueue(request);
            Toast.makeText(this,"Mengunduh "+filename,Toast.LENGTH_SHORT).show();
        }catch(Exception e){ Toast.makeText(this,"Unduhan gagal",Toast.LENGTH_SHORT).show();}
    }
    @Override protected void onActivityResult(int code,int result,Intent data) {
        super.onActivityResult(code,result,data);
        if(code==PICK_FILE && fileCallback!=null) {
            fileCallback.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result,data));
            fileCallback=null;
        }
    }
    private void showMenu() {
        String[] opts={"Buka POS","Printer Bluetooth","Ganti URL","Cetak ke PDF","Rotasi layar"};
        new AlertDialog.Builder(this).setTitle("Techtona POS")
            .setItems(opts,(d,n)->{
                if(n==0)web.loadUrl(home());
                if(n==1)btPrinter.showSettings();
                if(n==2)editUrl();
                if(n==3)((PrintManager)getSystemService(PRINT_SERVICE)).print("Techtona POS",web.createPrintDocumentAdapter("Techtona POS"),null);
                if(n==4) {
                    boolean landscape=!settings.getBoolean("landscape",true);
                    settings.edit().putBoolean("landscape",landscape).apply();
                    setRequestedOrientation(landscape?ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE:ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
                }
            }).show();
    }
    private void editUrl() {
        EditText field=new EditText(this);
        field.setText(home());
        field.setSingleLine();
        field.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);
        AlertDialog box=new AlertDialog.Builder(this).setTitle("Alamat POS (HTTPS)")
            .setView(field).setNegativeButton("Batal",null)
            .setPositiveButton("Simpan",null).create();
        box.setOnShowListener(v->box.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(t->{
            String url=field.getText().toString().trim();
            if(!validUrl(url)){field.setError("Gunakan URL HTTPS yang valid");return;}
            settings.edit().putString("url",url).apply();
            web.loadUrl(url);
            box.dismiss();
        }));
        box.show();
    }
    @Override public void onBackPressed(){
        if(web.canGoBack()){web.goBack();return;}
        if(SystemClock.elapsedRealtime()-backPressedAt<2000)super.onBackPressed();
        else {backPressedAt=SystemClock.elapsedRealtime();Toast.makeText(this,"Tekan sekali lagi untuk keluar",Toast.LENGTH_SHORT).show();}
    }
    @Override protected void onDestroy(){
        if(fileCallback!=null)fileCallback.onReceiveValue(null);
        if(cameraRequest!=null)cameraRequest.deny();
        if(web!=null){frame.removeView(web);web.destroy();}
        if(btPrinter!=null)btPrinter.close();
        super.onDestroy();
    }
}
