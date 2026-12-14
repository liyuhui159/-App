package com.liyuhui.smartledger;

import android.Manifest;
import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.database.Cursor;
import android.database.sqlite.*;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.webkit.*;
import android.widget.Toast;

import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MainActivity extends Activity {
    private WebView web;
    private AccessHealth health;
    protected JSONObject reviewInfo() throws JSONException {return null;}
    private boolean quick(){return this instanceof QuickEntryActivity;}
    private boolean submitted;
    private void exitQuick(boolean saved){
        runOnUiThread(()->{
            if(saved)Toast.makeText(this,"已保存到账本",Toast.LENGTH_SHORT).show();
            finish();
        });
    }
    private LedgerDb db;
    private SharedPreferences prefs;
    private String export;
    private boolean ready;
    private static final String[] GROUPS = {"信用账户","现金","网络账户","银行账户","其他账户"};
    static final String[] CATEGORIES = {"餐饮", "交通", "购物", "住房", "学习", "医疗", "娱乐", "通讯", "人情", "工资", "退款", "其他"};

    public static final String PREFS = "ledger_settings";
    public static final String KEY_REVIEW_MODE = "review_mode";
    public static final String KEY_CHART_PERIOD = "chart_period";
    public static final String MODE_OVERLAY = "overlay";
    public static final String MODE_NOTIFICATION = "notification";

    public static String reviewMode(Context c) { return c.getSharedPreferences(PREFS, MODE_PRIVATE).getString(KEY_REVIEW_MODE, MODE_OVERLAY); }
    public static boolean useBottomOverlay(Context c) { return MODE_OVERLAY.equals(reviewMode(c)); }
    public static void setReviewMode(Context c, String mode) { c.getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(KEY_REVIEW_MODE, mode).apply(); }
    static boolean night(Context c) {
        String theme = c.getSharedPreferences(PREFS, MODE_PRIVATE).getString("theme","auto");
        return "dark".equals(theme) || ("auto".equals(theme) &&
            (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES);
    }
    private void bars() {
        boolean dark = night(this);
        int bg = quick()?0x00000000:dark ? 0xff10141b : 0xfff1f4f8;
        web.setBackgroundColor(bg);
        ((View)web.getParent()).setBackgroundColor(bg);
        getWindow().setStatusBarColor(bg);
        getWindow().setNavigationBarColor(dark || Build.VERSION.SDK_INT < 26 ? 0xff202228 : 0xffffffff);
        int flags = dark ? 0 : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        if (!dark && Build.VERSION.SDK_INT >= 26) flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        getWindow().getDecorView().setSystemUiVisibility(flags);
    }

    private String asset(String name) throws IOException {
        try (InputStream in = getAssets().open(name); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            for (int n; (n=in.read(buf))!=-1;) out.write(buf,0,n);
            return out.toString("UTF-8");
        }
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        if(!quick()){
            health=AccessHealth.get(this);
            health.attach(this);
        }
        db = new LedgerDb(this);
        web = new WebView(this);
        android.widget.FrameLayout frame = new android.widget.FrameLayout(this);
        frame.addView(web);
        frame.setBackgroundColor(night(this) ? 0xff10141b : 0xfff1f4f8);
        if (Build.VERSION.SDK_INT >= 35) {
            frame.setOnApplyWindowInsetsListener((v,i) -> {
                android.graphics.Insets pad = i.getInsets(android.view.WindowInsets.Type.systemBars()
                    | android.view.WindowInsets.Type.displayCutout() | android.view.WindowInsets.Type.ime());
                v.setPadding(pad.left,pad.top,pad.right,pad.bottom);
                return android.view.WindowInsets.CONSUMED;
            });
        }
        setContentView(frame);
        bars();
        WebSettings s = web.getSettings();
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setBlockNetworkLoads(true);
        s.setJavaScriptEnabled(true);
        if (Build.VERSION.SDK_INT >= 33) s.setAlgorithmicDarkeningAllowed(false);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, String url) { return true; }
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { return true; }
            @Override public void onPageFinished(WebView v, String url) { ready = true; openStatus(); }
        });
        web.addJavascriptInterface(new Bridge(),"Ledger");
        try {
            String html = asset("index.html").replace("/*STYLE*/",asset("ledger.css"))
                .replace("/*LOGIC*/",asset("ledger.js"));
            web.loadDataWithBaseURL("https://ledger.invalid/",html,"text/html","UTF-8",null);
        } catch(IOException e) { throw new IllegalStateException(e); }
        if (!quick() && Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},33);
    }
    @Override public void onRequestPermissionsResult(int request,String[] names,int[] result){
        super.onRequestPermissionsResult(request,names,result);
        if(request==33 && result.length>0 && result[0]==PackageManager.PERMISSION_GRANTED)
            QuickNotificationHelper.show(this);
    }
    void refreshHealth(){
        if(ready && !quick())web.evaluateJavascript("window.updateHealth && updateHealth()",null);
    }
    @Override protected void onResume() {
        super.onResume();
        if (!quick() && web != null && ready) web.evaluateJavascript("window.refreshLedger && refreshLedger()",null);
        if(!quick())QuickNotificationHelper.show(this);
    }
    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);
        setIntent(intent);
        if(ready)openStatus();
    }
    private void openStatus(){
        if(!quick() && getIntent().getBooleanExtra("open_status",false)){
            getIntent().removeExtra("open_status");
            web.evaluateJavascript("if(window.go && layer.hidden)go('settings')",null);
        }
    }
    @Override public void onBackPressed() {
        if (!ready) { finish(); return; }
        web.evaluateJavascript("window.goBack && goBack()", result -> {
            if (!"true".equals(result)) finish();
        });
    }
    @Override protected void onDestroy() {
        if(health!=null)health.detach(this);
        ready = false;
        web.removeJavascriptInterface("Ledger");
        web.destroy();
        db.close();
        super.onDestroy();
    }

    // Only read the one URI chosen by the user. Store an app-private, downsampled copy.
    private volatile String draftPhoto, savedPhoto;
    private static final int PICK_BACKGROUND = 53;
    private android.util.AtomicFile coverFile() {
        return new android.util.AtomicFile(new File(getNoBackupFilesDir(),"ledger-cover.jpg"));
    }
    private synchronized String coverData() {
        if (savedPhoto == null) {
            try {
                savedPhoto=android.util.Base64.encodeToString(coverFile().readFully(),android.util.Base64.NO_WRAP);
            } catch (IOException absent) { savedPhoto=""; }
        }
        return savedPhoto;
    }
    private synchronized void commitCover(JSONObject o) throws Exception {
        if (o.optBoolean("reset")) {
            coverFile().delete();
            savedPhoto="";
        } else if (o.optBoolean("draft")) {
            String current=draftPhoto;
            if(current==null) throw new IOException("missing image");
            android.util.AtomicFile file=coverFile();
            FileOutputStream out=file.startWrite();
            try {
                out.write(android.util.Base64.decode(current,android.util.Base64.DEFAULT));
                file.finishWrite(out);
            } catch (IOException failure) {
                file.failWrite(out);
                throw failure;
            }
            savedPhoto=current;
        }
        draftPhoto=null;
        prefs.edit().putInt("focus",Math.max(0,Math.min(100,o.optInt("focus",50))))
            .putInt("shade",Math.max(15,Math.min(80,o.optInt("shade",40)))).apply();
    }
    private android.graphics.Bitmap decodeCover(android.net.Uri uri) throws IOException {
        if (Build.VERSION.SDK_INT>=28) {
            return android.graphics.ImageDecoder.decodeBitmap(
                android.graphics.ImageDecoder.createSource(getContentResolver(),uri),
                (decoder,info,source)->{
                    int w=info.getSize().getWidth(),h=info.getSize().getHeight();
                    double ratio=Math.min(1,1600.0/Math.max(w,h));
                    decoder.setTargetSize(Math.max(1,(int)(w*ratio)),Math.max(1,(int)(h*ratio)));
                    decoder.setAllocator(android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE);
                });
        }
        android.graphics.BitmapFactory.Options opts=new android.graphics.BitmapFactory.Options();
        opts.inJustDecodeBounds=true;
        try(InputStream in=getContentResolver().openInputStream(uri)){
            android.graphics.BitmapFactory.decodeStream(in,null,opts);
        }
        if(opts.outWidth<=0||opts.outHeight<=0)throw new IOException();
        opts.inJustDecodeBounds=false;
        opts.inSampleSize=1;
        while(Math.max(opts.outWidth,opts.outHeight)/opts.inSampleSize>1800)opts.inSampleSize*=2;
        android.graphics.Bitmap bitmap;
        try(InputStream in=getContentResolver().openInputStream(uri)){
            bitmap=android.graphics.BitmapFactory.decodeStream(in,null,opts);
        }
        if (bitmap==null)throw new IOException();
        if(Build.VERSION.SDK_INT>=24) {
            int rotation=0;
            try(InputStream in=getContentResolver().openInputStream(uri)) {
                int orientation=new android.media.ExifInterface(in).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION,1);
                rotation=orientation==6?90:orientation==3?180:orientation==8?270:0;
            } catch(IOException ignored) {}
            if(rotation!=0) {
                android.graphics.Matrix m=new android.graphics.Matrix();
                m.postRotate(rotation);
                android.graphics.Bitmap rotated=android.graphics.Bitmap.createBitmap(bitmap,0,0,bitmap.getWidth(),bitmap.getHeight(),m,true);
                if(rotated!=bitmap) bitmap.recycle();
                bitmap=rotated;
            }
        }
        return bitmap;
    }
    private void prepareCover(android.net.Uri uri) {
        if(!"content".equals(uri.getScheme()))return;
        new Thread(()->{
            try {
                android.graphics.Bitmap bitmap=decodeCover(uri);
                ByteArrayOutputStream bytes=new ByteArrayOutputStream();
                try {
                    if(!bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG,88,bytes))throw new IOException();
                } finally { bitmap.recycle(); }
                draftPhoto=android.util.Base64.encodeToString(bytes.toByteArray(),android.util.Base64.NO_WRAP);
                runOnUiThread(()->{
                    if(!isFinishing()&&!isDestroyed())web.evaluateJavascript("window.previewCover && previewCover()",null);
                });
            } catch(Exception | OutOfMemoryError badImage) {
                runOnUiThread(()->Toast.makeText(this,"无法读取照片，请换一张试试",Toast.LENGTH_SHORT).show());
            }
        },"ledger-photo").start();
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request,result,data);
        if (request == PICK_BACKGROUND) {
            if(result==RESULT_OK && data!=null && data.getData()!=null)prepareCover(data.getData());
            return;
        }
        if (request == 52 && result == RESULT_OK && data != null && data.getData()!=null) {
            try (InputStream in = getContentResolver().openInputStream(data.getData());
                 ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
                if (in == null) throw new IOException();
                byte[] chunk = new byte[8192];
                for (int n; (n=in.read(chunk))!=-1;) {
                    if (bytes.size()+n>8*1024*1024) throw new IOException();
                    bytes.write(chunk,0,n);
                }
                String file = bytes.toString("UTF-8");
                web.evaluateJavascript("readCsv("+JSONObject.quote(file)+")",null);
            } catch(IOException | SecurityException e) {
                Toast.makeText(this,"请选取 8 MB 以内的 UTF-8 账单",Toast.LENGTH_LONG).show();
            }
            return;
        }
        if (request != 51) return;
        if (result == RESULT_OK && data != null && data.getData()!=null) {
            try (OutputStream out = getContentResolver().openOutputStream(data.getData())) {
                if (out == null || export == null) throw new IOException();
                out.write(export.getBytes(StandardCharsets.UTF_8));
                Toast.makeText(this,"已保存 CSV",Toast.LENGTH_SHORT).show();
            } catch(IOException | SecurityException e) {
                Toast.makeText(this,"保存失败，请重新导出",Toast.LENGTH_SHORT).show();
            }
        }
        export = null;
    }

    private void systemAction(String op, String value) {
        try {
            if ("theme".equals(op)) bars();
            if ("demo".equals(op)) BillAssistService.demo(this);
            if ("access".equals(op)) {
                if(health!=null)health.begin();
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            }
            if ("listener".equals(op)) startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
            if ("notify".equals(op)) {
                Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.parse("package:"+getPackageName()));
                startActivity(i);
            }
            if ("choosePhoto".equals(op)) {
                Intent i = Build.VERSION.SDK_INT>=33 ?
                    new Intent(android.provider.MediaStore.ACTION_PICK_IMAGES) :
                    new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("image/*");
                try { startActivityForResult(i,PICK_BACKGROUND); }
                catch(ActivityNotFoundException noPicker) {
                    startActivityForResult(new Intent(Intent.ACTION_GET_CONTENT).setType("image/*"),PICK_BACKGROUND);
                }
            }
            if ("pick".equals(op)) {
                startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),52);
            }
            if ("csv".equals(op)) {
                export = value;
                Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("text/csv")
                    .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,"灵犀记账.csv");
                startActivityForResult(i,51);
            }
            if ("refresh".equals(op)) QuickNotificationHelper.show(this);
        } catch (ActivityNotFoundException ex) {
            Toast.makeText(this,"系统没有可用的处理程序",Toast.LENGTH_SHORT).show();
        }
    }

    private static JSONArray rows(SQLiteDatabase sql, String query) throws JSONException {
        JSONArray arr = new JSONArray();
        try (Cursor c = sql.rawQuery(query,null)) {
            String[] keys = c.getColumnNames();
            while (c.moveToNext()) {
                JSONObject o = new JSONObject();
                for (int i=0;i<keys.length;i++) {
                    if (c.getType(i)==Cursor.FIELD_TYPE_INTEGER) o.put(keys[i],c.getLong(i));
                    else if (c.getType(i)==Cursor.FIELD_TYPE_FLOAT) o.put(keys[i],c.getDouble(i));
                    else o.put(keys[i],c.isNull(i) ? "" : c.getString(i));
                }
                arr.put(o);
            }
        }
        return arr;
    }

    private JSONObject snapshot() throws JSONException {
        SQLiteDatabase sql = db.getReadableDatabase();
        return new JSONObject()
            .put("entries",rows(sql,"SELECT *, CAST(ROUND(amount*100) AS INTEGER) cents FROM entries ORDER BY time DESC,id DESC"))
            .put("accounts",rows(sql,"SELECT * FROM wallets ORDER BY rowid"))
            .put("transfers",rows(sql,"SELECT * FROM transfers ORDER BY time DESC,id DESC"))
            .put("budgets",rows(sql,"SELECT *, CAST(ROUND(amount*100) AS INTEGER) cents FROM budgets"))
            .put("quick",reviewInfo()).put("connected",BillAssistService.connected())
            .put("charts",new JSONObject(prefs.getString("charts","{}")))
            .put("theme",prefs.getString("theme","auto")).put("dark",night(this))
            .put("hidden",prefs.getBoolean("hidden",false)).put("review",reviewMode(this))
            .put("period",prefs.getString(KEY_CHART_PERIOD,"日"));
    }

    private long amount(JSONObject o, String key, boolean signed) throws JSONException {
        long n = o.getLong(key);
        if (n > 99999999999999L || n < (signed ? -99999999999999L : 0L)) throw new JSONException("amount");
        return n;
    }
    private void writeEntry(SQLiteDatabase sql, JSONObject o) throws JSONException {
        long cents = amount(o,"cents",false), id = o.optLong("id");
        String type = o.getString("type");
        if (cents==0 || !("支出".equals(type)||"收入".equals(type))) throw new JSONException("entry");
        ContentValues v = new ContentValues();
        for (String k : new String[]{"type","category","account","note","source","sub","tag","role","merchant"})
            v.put(k,o.optString(k,""));
        v.put("pending","支出".equals(type) && o.optInt("pending")==1 ? 1 : 0);
        v.put("time",o.getLong("time"));
        v.put("amount",cents/100.0);
        sql.execSQL("INSERT OR IGNORE INTO wallets(name,kind) VALUES (?,?)",new Object[]{o.getString("account"),"其他账户"});
        if (id==0) sql.insertOrThrow("entries",null,v);
        else if (sql.update("entries",v,"id=?",new String[]{""+id})!=1) throw new JSONException("missing");
    }
    private void writeTransfer(SQLiteDatabase sql,JSONObject o) throws JSONException {
        String src=o.getString("src"),dest=o.getString("dest");
        long cents=amount(o,"cents",false);
        if(src.isEmpty()||dest.isEmpty()||src.equals(dest)||cents==0)throw new JSONException("transfer");
        for(String account:new String[]{src,dest})
            sql.execSQL("INSERT OR IGNORE INTO wallets(name,kind) VALUES (?,?)",new Object[]{account,"其他账户"});
        ContentValues v=new ContentValues();
        v.put("src",src); v.put("dest",dest); v.put("cents",cents); v.put("time",o.getLong("time"));
        sql.insertOrThrow("transfers",null,v);
    }
    private void mutate(String op, JSONObject o) throws JSONException {
        SQLiteDatabase sql = db.getWritableDatabase();
        ContentValues v = new ContentValues();
        sql.beginTransaction();
        try {
            switch(op) {
                case "save":
                    writeEntry(sql,o);
                    break;
                case "batch":
                    JSONArray list = o.getJSONArray("list");
                    for(int i=0;i<list.length();i++){
                        JSONObject item=list.getJSONObject(i);
                        if("转账".equals(item.optString("type")))writeTransfer(sql,item);
                        else writeEntry(sql,item);
                    }
                    break;
                case "delete": case "undoTransfer":
                    sql.delete("delete".equals(op) ? "entries":"transfers","id=?",new String[]{""+o.getLong("id")});
                    break;
                case "account":
                    String name = o.getString("name").trim(), group = o.getString("kind");
                    if (name.isEmpty() || !Arrays.asList(GROUPS).contains(group)) throw new JSONException("wallet");
                    v.put("name",name); v.put("kind",group);
                    v.put("opening",amount(o,"opening",true));
                    v.put("ceiling",amount(o,"ceiling",false));
                    v.put("due",o.optString("due",""));
                    if (o.optBoolean("editing")) {
                        if (sql.update("wallets",v,"name=?",new String[]{name})!=1) sql.insertOrThrow("wallets",null,v);
                    } else sql.insertOrThrow("wallets",null,v);
                    break;
                case "transfer":
                    writeTransfer(sql,o);
                    break;
                case "budget":
                    long budget=amount(o,"cents",false);
                    String month=o.getString("month"), cat=o.getString("category");
                    if (budget==0) sql.delete("budgets","month=? AND category=?",new String[]{month,cat});
                    else db.setBudget(month,cat,budget/100.0);
                    break;
                
                default: throw new JSONException("command");
            }
            sql.setTransactionSuccessful();
        } finally { sql.endTransaction(); }
        runOnUiThread(() -> systemAction("refresh",""));
    }

    public final class Bridge {
        @JavascriptInterface public String call(String op,String json) {
            try {
                JSONObject o = new JSONObject(json);
                String val = o.optString("value","");
                switch (op) {
                    case "load": return snapshot().toString();
                    case "monitor":
                        if(health!=null)health.setMonitoring(o.getBoolean("value"));
                        break;
                    case "health": return AccessHealth.read(MainActivity.this,o.optBoolean("details")).toString();
                    case "catalog": return asset("categories.json");
                    case "cover":
                        return new JSONObject().put("photo",o.optBoolean("draft")?draftPhoto:coverData())
                            .put("focus",prefs.getInt("focus",50)).put("shade",prefs.getInt("shade",40)).toString();
                    case "applyCover": commitCover(o); break;
                    case "charts": prefs.edit().putString("charts",o.getJSONObject("styles").toString()).apply(); break;
                    case "parse":
                        JSONArray result = new JSONArray();
                        for (Entry e : SmartParser.parse(val)) {
                            result.put(new JSONObject().put("type",e.type).put("cents",Math.round(e.amount*100))
                                .put("account",e.account).put("category",e.category).put("source",e.source)
                                .put("note",e.note).put("time",e.time));
                        }
                        return result.toString();
                    case "theme": case "hidden": case "review": case "period":
                        if ("hidden".equals(op)) prefs.edit().putBoolean("hidden",o.optBoolean("value")).apply();
                        else if ("review".equals(op)) setReviewMode(MainActivity.this,val);
                        else prefs.edit().putString("period".equals(op) ? KEY_CHART_PERIOD : "theme",val).apply();
                        if ("hidden".equals(op)) QuickNotificationHelper.show(MainActivity.this);
                        if ("theme".equals(op)) runOnUiThread(() -> systemAction(op,val));
                        break;
                    case "exitQuick":
                        if(quick()) exitQuick(false);
                        break;
                    case "save":
                        if(!quick()){mutate(op,o);break;}
                        if(submitted)break;
                        if(getIntent().getBooleanExtra("sample",false)){
                            submitted=true;
                            runOnUiThread(()->{
                                Toast.makeText(MainActivity.this,"测试完成，未写入账本",Toast.LENGTH_SHORT).show();
                                finish();
                            });
                        }else{
                            mutate(op,o);submitted=true;exitQuick(true);
                        }
                        break;
                    case "demo": case "choosePhoto": case "access": case "listener": case "notify": case "refresh": case "csv": case "pick":
                        runOnUiThread(() -> systemAction(op,val)); break;
                    default: mutate(op,o);
                }
                return "{}";
            } catch (Exception e) { return "{\"error\":\"操作失败，请检查金额、账户或可用空间\"}"; }
        }
    }
    public static String iconForCategory(String c) { if ("餐饮".equals(c)) return "🍜"; if ("交通".equals(c)) return "🚗"; if ("购物".equals(c)) return "🛍️"; if ("住房".equals(c)) return "🏠"; if ("学习".equals(c)) return "📚"; if ("医疗".equals(c)) return "💊"; if ("娱乐".equals(c)) return "🎮"; if ("通讯".equals(c)) return "📱"; if ("人情".equals(c)) return "🧧"; if ("工资".equals(c)) return "💼"; if ("退款".equals(c)) return "↩️"; return "📌"; }
    public static class Entry { public long id; public double amount; public String type = "支出"; public String merchant = ""; public String sub = ""; public String category = "其他"; public String account = "其他"; public String note = ""; public String source = "手动记账"; public long time = System.currentTimeMillis(); }
    public static class SmartParser {
        public static List<Entry> parse(String raw) { List<Entry> result = new ArrayList<>(); if (raw == null) return result; for (String line : raw.split("\\n|；|;。")) { Entry e = parseOne(line.trim()); if (e != null) result.add(e); } return result; }
        public static Entry parseOne(String line) { if (line == null || line.trim().isEmpty()) return null; double chosen = 0; Matcher money = Pattern.compile("[¥￥]?\\s*([-+]?\\d+(?:\\.\\d{1,2})?)\\s*(?:元)?").matcher(line.replace(",", "").replaceAll("20[0-9]{2}[-/年][0-9]{1,2}[-/月][0-9]{1,2}日?|[0-9]{1,2}:[0-9]{2}(:[0-9]{2})?", " ")); while (money.find()) { double v = Math.abs(toDouble(money.group(1))); if (v > 0 && v < 100000000) { chosen = v; break; } } if (chosen <= 0) return null; Entry e = new Entry(); e.amount = chosen; e.type = inferType(line); e.category = inferCategory(line, e.type); e.account = inferAccount(line); e.note = cleanNote(line); e.source = "智能解析"; e.time = inferDate(line); return e; }
        private static String inferType(String s) { String t = s.toLowerCase(Locale.ROOT); if (s.contains("收入") || s.contains("工资") || s.contains("到账") || s.contains("收款") || s.contains("退款") || s.contains("奖金") || t.contains("income") || s.contains("+")) return "收入"; return "支出"; }
        public static String inferCategory(String s, String type) { if (s == null) return "其他"; String lower = s.toLowerCase(Locale.ROOT); if ("收入".equals(type)) { if (has(s, "工资", "薪", "奖金")) return "工资"; if (has(s, "退款", "退回")) return "退款"; return "其他"; } if (has(s, "红包", "转账", "礼物", "请客", "份子", "恭喜发财", "大吉大利")) return "人情"; if (has(s, "腾讯天游", "腾讯", "游戏", "手游", "和平精英", "王者荣耀", "点券", "充值", "会员", "电影", "KTV", "旅游")) return "娱乐"; if (has(s, "超市", "便利店", "华联", "永辉", "沃尔玛", "盒马", "店内购物", "淘宝", "天猫", "京东", "拼多多", "购物", "衣服", "鞋", "数码", "抖音商城")) return "购物"; if (has(s, "兰州拉面", "拉面", "面馆", "清真", "肯德基", "麦当劳", "必胜客", "汉堡王", "瑞幸", "星巴克", "蜜雪", "喜茶", "奈雪", "茶百道", "古茗", "美团", "饿了么", "外卖", "饭", "餐", "食堂", "咖啡", "奶茶", "火锅", "烧烤", "小吃") || lower.contains("kfc") || lower.contains("mcdonald")) return "餐饮"; if (has(s, "滴滴", "打车", "公交", "地铁", "高铁", "火车", "机票", "油费", "停车", "加油", "高速")) return "交通"; if (has(s, "房租", "水电", "物业", "燃气", "宽带", "租金")) return "住房"; if (has(s, "书", "课程", "学费", "考试", "培训", "文具")) return "学习"; if (has(s, "医院", "药", "挂号", "医保", "体检")) return "医疗"; if (has(s, "话费", "流量", "通讯")) return "通讯"; return "其他"; }
        private static boolean has(String s, String... keys) { for (String k : keys) if (s.contains(k)) return true; return false; }
        private static String inferAccount(String s) { if (s.contains("微信")) return "微信"; if (s.contains("花呗")) return "花呗"; if (s.contains("支付宝")) return "支付宝"; if (s.contains("信用卡")) return "信用卡"; if (s.contains("银行") || s.contains("招商") || s.contains("工商") || s.contains("建设") || s.contains("农业")) return "银行卡"; if (s.contains("现金")) return "现金"; return "其他"; }
        private static String cleanNote(String s) { return s.replaceAll("[-+]?\\d+(?:\\.\\d{1,2})?", "").replace("¥", "").replace("￥", "").replace("元", "").replaceAll("\\s+", " ").trim(); }
        public static double toDouble(String s) { try { return Double.parseDouble(s); } catch (Exception e) { return 0; } }
        private static long inferDate(String s) { Calendar c = Calendar.getInstance(); if (s.contains("昨天")) c.add(Calendar.DATE, -1); if (s.contains("前天")) c.add(Calendar.DATE, -2); Matcher m = Pattern.compile("(20\\d{2})[-/年](\\d{1,2})[-/月](\\d{1,2})").matcher(s); if (m.find()) { c.set(Calendar.YEAR, Integer.parseInt(m.group(1))); c.set(Calendar.MONTH, Integer.parseInt(m.group(2)) - 1); c.set(Calendar.DAY_OF_MONTH, Integer.parseInt(m.group(3))); } return c.getTimeInMillis(); }
    }

    public static class LedgerDb extends SQLiteOpenHelper {
        public LedgerDb(Context c) { super(c,"smart_ledger.db",null,2); }
        @Override public void onCreate(SQLiteDatabase db) {
            db.execSQL("CREATE TABLE entries(id INTEGER PRIMARY KEY AUTOINCREMENT, amount REAL, type TEXT, category TEXT, account TEXT, note TEXT, source TEXT, time INTEGER)");
            db.execSQL("CREATE TABLE budgets(id INTEGER PRIMARY KEY AUTOINCREMENT, month TEXT, category TEXT, amount REAL, UNIQUE(month, category))");
            db.execSQL("CREATE TABLE recurring(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT, amount REAL, type TEXT, category TEXT, account TEXT, day INTEGER, last_month TEXT)");
            onUpgrade(db,1,2);
        }
        @Override public void onUpgrade(SQLiteDatabase db, int from, int to) {
            if (from < 2) {
                for (String k : new String[]{"sub","tag","role","merchant"})
                    db.execSQL("ALTER TABLE entries ADD COLUMN "+k+" TEXT NOT NULL DEFAULT ''");
                db.execSQL("ALTER TABLE entries ADD COLUMN pending INTEGER NOT NULL DEFAULT 0");
                db.execSQL("CREATE TABLE wallets(name TEXT PRIMARY KEY, kind TEXT NOT NULL, opening INTEGER DEFAULT 0, ceiling INTEGER DEFAULT 0, due TEXT DEFAULT '')");
                db.execSQL("CREATE TABLE transfers(id INTEGER PRIMARY KEY AUTOINCREMENT, src TEXT, dest TEXT, cents INTEGER, time INTEGER)");
                String[] names={"花呗","信用卡","现金","微信","支付宝","银行卡","其他"};
                int[] kinds={0,0,1,2,2,3,4};
                for(int i=0;i<names.length;i++)
                    db.execSQL("INSERT INTO wallets(name,kind) VALUES (?,?)",new Object[]{names[i],GROUPS[kinds[i]]});
                db.execSQL("INSERT OR IGNORE INTO wallets(name,kind) SELECT DISTINCT account,'其他账户' FROM entries WHERE account IS NOT NULL AND account<>''");
                db.execSQL("CREATE INDEX IF NOT EXISTS entries_time ON entries(time)");
            }
        }
        public String[] names() {
            ArrayList<String> list=new ArrayList<>();
            try(Cursor c=getReadableDatabase().rawQuery("SELECT name FROM wallets ORDER BY name='其他',rowid",null)) {
                while(c.moveToNext()) list.add(c.getString(0));
            }
            return list.toArray(new String[0]);
        }
        public long insert(Entry e) { ContentValues v = new ContentValues(); v.put("sub",e.sub); v.put("merchant",e.merchant); v.put("amount", e.amount); v.put("type", e.type); v.put("category", e.category); v.put("account", e.account); v.put("note", e.note); v.put("source", e.source); v.put("time", e.time); return getWritableDatabase().insert("entries", null, v); }
        public List<Entry> listEntries(int limit, String query, String type) { List<Entry> list = new ArrayList<>(); StringBuilder where = new StringBuilder("1=1"); List<String> args = new ArrayList<>(); if (query != null && !query.isEmpty()) { where.append(" AND (note LIKE ? OR category LIKE ? OR account LIKE ?)"); String q = "%" + query + "%"; args.add(q); args.add(q); args.add(q); } if (type != null && !"全部".equals(type)) { where.append(" AND type=?"); args.add(type); } Cursor c = getReadableDatabase().query("entries", null, where.toString(), args.toArray(new String[0]), null, null, "time DESC, id DESC", String.valueOf(limit)); while (c.moveToNext()) list.add(readEntry(c)); c.close(); return list; }
        private Entry readEntry(Cursor c) { Entry e = new Entry(); e.id = c.getLong(c.getColumnIndexOrThrow("id")); e.amount = c.getDouble(c.getColumnIndexOrThrow("amount")); e.type = c.getString(c.getColumnIndexOrThrow("type")); e.category = c.getString(c.getColumnIndexOrThrow("category")); e.account = c.getString(c.getColumnIndexOrThrow("account")); e.note = c.getString(c.getColumnIndexOrThrow("note")); e.source = c.getString(c.getColumnIndexOrThrow("source")); e.time = c.getLong(c.getColumnIndexOrThrow("time")); return e; }
        public void setBudget(String month, String category, double amount) { ContentValues v = new ContentValues(); v.put("month", month); v.put("category", category); v.put("amount", amount); getWritableDatabase().insertWithOnConflict("budgets", null, v, SQLiteDatabase.CONFLICT_REPLACE); }
    }
    public static class AutoLedgerNotificationService extends android.service.notification.NotificationListenerService {
        private static volatile AutoLedgerNotificationService listener;
        static boolean connected(){return listener!=null;}
        @Override public void onListenerConnected(){
            super.onListenerConnected();listener=this;AccessHealth.changed(this);
        }
        private void disconnected(){
            if(listener==this){listener=null;AccessHealth.changed(this);}
        }
        @Override public void onListenerDisconnected(){disconnected();}
        @Override public boolean onUnbind(Intent i){disconnected();return super.onUnbind(i);}
        @Override public void onDestroy(){disconnected();super.onDestroy();}
        @Override public void onNotificationPosted(android.service.notification.StatusBarNotification sbn){
            try { readNotification(sbn); }
            catch(RuntimeException|LinkageError ex){AccessHealth.problem(this,"支付通知",ex);}
        }
        private void readNotification(android.service.notification.StatusBarNotification sbn){
            if(sbn==null||!PaymentReader.allowed(sbn.getPackageName()))return;
            android.app.Notification n=sbn.getNotification();
            if(n==null||n.extras==null||(n.flags & android.app.Notification.FLAG_GROUP_SUMMARY)!=0)return;
            CharSequence caption=n.extras.getCharSequence(android.app.Notification.EXTRA_TITLE);
            String title=caption==null?"":caption.toString();
            CharSequence body=n.extras.getCharSequence(android.app.Notification.EXTRA_BIG_TEXT);
            if(body==null||body.length()==0)body=n.extras.getCharSequence(android.app.Notification.EXTRA_TEXT);
            if(body==null)return;
            if("com.tencent.mm".equals(sbn.getPackageName()) && !title.contains("微信支付")
                    && !title.contains("微信收款") && !title.contains("微信转账")
                    && !body.toString().startsWith("微信支付"))return;
            PaymentReader.Receipt receipt=PaymentReader.parse(sbn.getPackageName(),title+"\n"+body,true);
            if(receipt!=null)BillAssistService.review(this,receipt);
        }
    }
}
