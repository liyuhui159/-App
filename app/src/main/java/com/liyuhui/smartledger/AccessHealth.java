package com.liyuhui.smartledger;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.database.ContentObserver;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.accessibility.AccessibilityManager;
import org.json.JSONException;
import org.json.JSONObject;

/** Local diagnostic markers only. Never persist an event, receipt or other service names. */
final class AccessHealth extends ContentObserver {
    private static final String KEY=Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES;
    private final Context app;
    // One process-wide observer so the notification keeps working without an open Activity.
    private static volatile AccessHealth shared;
    private static final String MONITOR="monitor_settings_223";
    private volatile boolean monitoring;
    private boolean registered;
    // Passive mode retains callback timestamps in memory only. No observer, I/O
    // or notification redraw on service transitions when the Activity is open.
    private static final java.util.Map<String,Long> times=new java.util.concurrent.ConcurrentHashMap<>();
    private final Handler handler=new Handler(Looper.getMainLooper());
    private RecognitionState tracker=new RecognitionState();
    private final java.util.Set<MainActivity> screens=java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
    private final Runnable update=()->sample();
    private final Runnable signal=()->sample();
    private volatile RecognitionState.State last;
    private AccessHealth(Context c) {
        super(new Handler(Looper.getMainLooper()));
        app=c.getApplicationContext();
        monitoring=prefs(app).getBoolean(MONITOR,false);
        if(monitoring)registerObserver();
        android.content.IntentFilter dates=new android.content.IntentFilter();
        dates.addAction(android.content.Intent.ACTION_DATE_CHANGED);
        dates.addAction(android.content.Intent.ACTION_TIME_CHANGED);
        dates.addAction(android.content.Intent.ACTION_TIMEZONE_CHANGED);
        android.content.BroadcastReceiver clock=new android.content.BroadcastReceiver(){
            @Override public void onReceive(Context c,android.content.Intent intent){QuickNotificationHelper.show(c);}
        };
        try {
            if(Build.VERSION.SDK_INT>=33)app.registerReceiver(clock,dates,Context.RECEIVER_NOT_EXPORTED);
            else app.registerReceiver(clock,dates);
        } catch(RuntimeException ignored){}
    }
    static synchronized AccessHealth get(Context c){
        if(shared==null)shared=new AccessHealth(c);
        return shared;
    }
    private void registerObserver(){
        if(registered)return;
        try {
            app.getContentResolver().registerContentObserver(Settings.Secure.getUriFor(KEY),false,this);
            registered=true;
        } catch(RuntimeException ignored) {}
    }
    synchronized void setMonitoring(boolean on){
        if(on==monitoring)return;
        monitoring=on;
        handler.removeCallbacks(signal);
        handler.removeCallbacks(update);
        tracker=new RecognitionState();
        last=null;
        synchronized(AccessHealth.class){
            observed=false;
            changes.clear();
        }
        SharedPreferences.Editor edit=prefs(app).edit().putBoolean(MONITOR,on);
        for(String key:new String[]{"attempt","on","off","created","bound","unbound","destroyed","last"})
            edit.remove(key);
        edit.apply();
        times.clear();
        if(on)registerObserver();
        else if(registered)try{
            app.getContentResolver().unregisterContentObserver(this);
            registered=false;
        }catch(RuntimeException ignored){}
        QuickNotificationHelper.show(app);
    }
    private static boolean monitoring(Context c){
        AccessHealth h=shared;
        if(h!=null)return h.monitoring;
        try{return prefs(c).getBoolean(MONITOR,false);}
        catch(RuntimeException ignored){return false;}
    }
    void attach(MainActivity a){screens.add(a);}
    void detach(MainActivity a){screens.remove(a);}
    static void changed(Context c){
        if(!monitoring(c))return;
        AccessHealth h=get(c);
        h.handler.removeCallbacks(h.signal);
        h.handler.postDelayed(h.signal,180);
    }
    RecognitionState.State sample(){return sample(true);}
    synchronized RecognitionState.State sample(boolean postNotification){
        if(!monitoring)return RecognitionState.snapshot(BillAssistService.connected(),
            MainActivity.AutoLedgerNotificationService.connected());
        RecognitionState.State s=tracker.sample(observe(app),BillAssistService.connected(),
            MainActivity.AutoLedgerNotificationService.connected(),android.os.SystemClock.elapsedRealtime());
        handler.removeCallbacks(update);
        if(s.retry>0)handler.postDelayed(update,s.retry);
        if(!s.same(last)){
            last=s;
            handler.post(()->{
                if(!monitoring || last!=s)return;
                for(MainActivity a:screens)if(a!=null)a.refreshHealth();
                if(postNotification)QuickNotificationHelper.show(app);
            });
        }
        return s;
    }
    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("access_health_221",Context.MODE_PRIVATE);
    }
    static void mark(Context c,String key) {
        long now=System.currentTimeMillis();
        times.put(key,now);
        if(!monitoring(c))return;
        try { prefs(c).edit().putLong(key,now).apply(); }
        catch(RuntimeException ignored) {}
    }
    static void problem(Context c,String stage,Throwable error) {
        try {
            SharedPreferences p=prefs(c);
            long now=System.currentTimeMillis();
            if(now-p.getLong("fault",0)<3000)return;
            p.edit().putLong("fault",now).putString("detail",stage+" · "+error.getClass().getSimpleName()).apply();
        } catch(RuntimeException ignored) {}
    }
    synchronized void begin() {
        mark(app,"attempt");
        if(monitoring)observe(app);
    }
    @Override public synchronized void onChange(boolean selfChange) {
        if(!monitoring)return;
        observe(app);
        changed(app);
    }

    // The installed application ID can differ from the service's Java package.
    private static int enabled(Context c) {
        ComponentName own=new ComponentName(c,BillAssistService.class);
        try {
            String raw=Settings.Secure.getString(c.getContentResolver(),KEY);
            if(raw!=null) {
                for(String item:raw.split(":"))
                    if(own.equals(ComponentName.unflattenFromString(item)))return 1;
                return 0;
            }
        } catch(RuntimeException ignored) {}
        // A missing manager entry can also mean that binding has not finished.
        try {
            AccessibilityManager m=(AccessibilityManager)c.getSystemService(Context.ACCESSIBILITY_SERVICE);
            if(!m.isEnabled())return 0;
            for(AccessibilityServiceInfo i:m.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)) {
                ServiceInfo s=i.getResolveInfo().serviceInfo;
                if(own.equals(new ComponentName(s.packageName,s.name)))return 1;
            }
        } catch(RuntimeException ignored) {}
        return -1;
    }
    private static final java.util.ArrayDeque<Long> changes=new java.util.ArrayDeque<>();
    private static synchronized int flipCount(){
        long threshold=android.os.SystemClock.elapsedRealtime()-60000;
        while(!changes.isEmpty()&&changes.peekFirst()<threshold)changes.removeFirst();
        return changes.size();
    }
    private static boolean observed;
    private static synchronized int observe(Context c) {
        int value=enabled(c);
        if(value>=0)try {
            SharedPreferences p=prefs(c);
            int previous=p.getInt("last",-1);
            if(value!=previous){
                if(observed && previous!=-1){
                    flipCount();
                    if(changes.size()>=120)changes.removeFirst();
                    changes.addLast(android.os.SystemClock.elapsedRealtime());
                }
                p.edit().putInt("last",value).putLong(value==1?"on":"off",System.currentTimeMillis()).apply();
            }
            observed=true;
        }catch(RuntimeException ignored){}
        return value;
    }
    static JSONObject read(Context c,boolean details)throws JSONException {
        return get(c).report(c,details);
    }
    private synchronized JSONObject report(Context c,boolean details)throws JSONException {
        RecognitionState.State state=sample();
        SharedPreferences p=prefs(c);
        JSONObject j=new JSONObject().put("enabled",state.enabled).put("live",state.live)
            .put("listener",state.listener).put("mode",state.mode.name()).put("label",state.mode.label)
            .put("description",state.description()).put("flips",flipCount())
            .put("boundNow",BillAssistService.connected()).put("monitoring",monitoring);
        for(String k:new String[]{"attempt","on","off","created","bound","unbound","destroyed","fault"})
            j.put(k,monitoring || "fault".equals(k)?p.getLong(k,0):times.containsKey(k)?times.get(k):0L);
        j.put("detail",p.getString("detail",""));
        if(details && Build.VERSION.SDK_INT>=30)ExitReport.add(c,j);
        return j;
    }
    private static class ExitReport {
        static void add(Context c,JSONObject j)throws JSONException {
            try {
                ActivityManager m=(ActivityManager)c.getSystemService(Context.ACTIVITY_SERVICE);
                for(ApplicationExitInfo e:m.getHistoricalProcessExitReasons(c.getPackageName(),0,8)) {
                    if(!c.getPackageName().equals(e.getProcessName()))continue;
                    String label;
                    switch(e.getReason()) {
                        case ApplicationExitInfo.REASON_CRASH: label="应用崩溃"; break;
                        case ApplicationExitInfo.REASON_CRASH_NATIVE: label="原生崩溃"; break;
                        case ApplicationExitInfo.REASON_ANR: label="应用无响应"; break;
                        case ApplicationExitInfo.REASON_LOW_MEMORY: label="内存不足"; break;
                        case ApplicationExitInfo.REASON_INITIALIZATION_FAILURE: label="启动失败"; break;
                        default:continue;
                    }
                    j.put("exit",e.getTimestamp()).put("reason",label);
                    break;
                }
            } catch(RuntimeException ignored) {}
        }
    }
}
