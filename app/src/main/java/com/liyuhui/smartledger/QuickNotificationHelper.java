package com.liyuhui.smartledger;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;

import android.widget.RemoteViews;
import java.util.Locale;

public class QuickNotificationHelper {
    private static final String CHANNEL_ID = "quick_ledger_channel";
    private static final String REVIEW_CHANNEL_ID = "bill_review_channel";
    private static final int NOTIFICATION_ID = 10086;
    private static final int REVIEW_NOTIFICATION_ID = 10087;
    private static final int GREEN = 0xff00c2a8;
    private static final int RED = 0xfff55b5b;

    private static final java.util.concurrent.ExecutorService worker=java.util.concurrent.Executors.newSingleThreadExecutor();
    public static void show(Context context) { show(context,null); }
    static void show(Context context,Runnable done) {
        Context app=context.getApplicationContext();
        worker.execute(()->{
            try { publish(app); }
            catch(RuntimeException | LinkageError ex){AccessHealth.problem(app,"今日收支",ex);}
            finally { if(done!=null)done.run(); }
        });
    }
    private static void publish(Context c) {
        RecognitionState.State state=AccessHealth.get(c).sample(false);
        NotificationManager manager=(NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);
        if(manager==null || Build.VERSION.SDK_INT>=24 && !manager.areNotificationsEnabled())return;
        ensureChannels(manager);
        boolean hidden=c.getSharedPreferences(MainActivity.PREFS,Context.MODE_PRIVATE).getBoolean("hidden",false);
        long[] amounts=hidden?new long[3]:todayTotals(c);
        String[] labels={"收入","支出","结余"};
        String[] exact=new String[3];
        String[] shortText=new String[3];
        StringBuilder summary=new StringBuilder();
        StringBuilder large=new StringBuilder();
        for(int i=0;i<3;i++){
            exact[i]=hidden?"••••":formatCents(amounts[i]);
            shortText[i]=hidden?exact[i]:compact(amounts[i]);
            String entry=labels[i]+" "+exact[i];
            if(i>0)summary.append("  ");
            summary.append(entry);
            if(!shortText[i].equals(exact[i])){
                if(large.length()>0)large.append('\n');
                large.append(entry);
            }
        }
        PendingIntent app=PendingIntent.getActivity(c,1,mainIntent(c),flags());
        PendingIntent expense=PendingIntent.getActivity(c,2,quickIntent(c,"支出"),flags());
        PendingIntent income=PendingIntent.getActivity(c,3,quickIntent(c,"收入"),flags());
        Intent settings=mainIntent(c).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("open_status",true);
        PendingIntent status=PendingIntent.getActivity(c,4,settings,flags());
        String title="今日收支 · 自动记账"+state.mode.label;
        Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(c,CHANNEL_ID):new Notification.Builder(c);
        b.setSmallIcon(R.drawable.ic_status_ledger).setContentTitle(title).setContentText(summary.toString())
            .setContentIntent(app).setOnlyAlertOnce(true).setShowWhen(false).setAutoCancel(false)
            .setVisibility(Notification.VISIBILITY_PRIVATE).setOngoing(false)
            .addAction(R.drawable.ic_status_ledger,"记支出",expense)
            .addAction(R.drawable.ic_status_ledger,"记收入",income);
        int tint=R.color.today_quiet;
        switch(state.mode){
            case ACTIVE:tint=R.color.today_in;break;
            case NOTICES:tint=R.color.today_net;break;
            case DETACHED:case UNKNOWN:case WAITING:tint=R.color.today_check;break;
            default:break;
        }
        int[] ids={R.id.total_in,R.id.total_out,R.id.total_net};
        RemoteViews small=new RemoteViews(c.getPackageName(),R.layout.today_compact);
        RemoteViews big=new RemoteViews(c.getPackageName(),R.layout.today_expanded);
        for(RemoteViews v:new RemoteViews[]{small,big}){
            v.setTextViewText(R.id.auto_status,"●  自动记账 · "+state.mode.label);
            v.setTextColor(R.id.auto_status,c.getColor(tint));
            v.setContentDescription(R.id.auto_status,"自动记账"+state.mode.label+"，点击查看设置");
            v.setOnClickPendingIntent(R.id.auto_status,status);
            for(int i=0;i<3;i++){
                v.setTextViewText(ids[i],v==big?shortText[i]:labels[i]+" "+shortText[i]);
                v.setContentDescription(ids[i],labels[i]+(hidden?"金额已隐藏":exact[i]+"元"));
            }
        }
        big.setTextViewText(R.id.status_note,state.description()+"   ›");
        big.setOnClickPendingIntent(R.id.status_note,status);
        if(large.length()>0){
            big.setViewVisibility(R.id.exact_amounts,android.view.View.VISIBLE);
            big.setTextViewText(R.id.exact_amounts,large.toString());
        }
        if(Build.VERSION.SDK_INT>=24){
            b.setStyle(new Notification.DecoratedCustomViewStyle()).setCustomContentView(small).setCustomBigContentView(big);
            manager.notify(NOTIFICATION_ID,b.build());
        }else{
            Notification n=b.build();n.contentView=small;n.bigContentView=big;
            manager.notify(NOTIFICATION_ID,n);
        }
    }
    static String formatCents(long cents){
        return java.math.BigDecimal.valueOf(cents,2).toPlainString();
    }
    static String compact(long cents){
        String exact=formatCents(cents);
        if(exact.length()<=8)return exact;
        java.math.BigDecimal n=java.math.BigDecimal.valueOf(cents,2);
        boolean yi=n.abs().compareTo(java.math.BigDecimal.valueOf(100000000))>=0;
        return "≈"+n.movePointLeft(yi?8:4).setScale(1,java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()+(yi?"亿":"万");
    }

    public static void clearReview(Context context) {
        NotificationManager manager=(NotificationManager)context.getSystemService(Context.NOTIFICATION_SERVICE);
        if(manager!=null)manager.cancel(REVIEW_NOTIFICATION_ID);
    }

    public static void showBillReview(Context context, String raw, String account, String type, String source, double amount, String note, String category, String sub, String merchant) {
        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return;
        ensureChannels(manager);

        Intent editIntent = new Intent(context, QuickEntryActivity.class);
        editIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        editIntent.putExtra("sub",sub); editIntent.putExtra("merchant",merchant);
        editIntent.putExtra("forced_account", account == null ? "微信" : account);
        editIntent.putExtra("forced_type", type == null ? "支出" : type);
        editIntent.putExtra("source", source == null ? "识别到账单" : source);
        if (amount > 0) editIntent.putExtra("forced_amount", amount);
        if (note != null && note.trim().length() > 0) editIntent.putExtra("forced_note", note.trim());
        if (category != null && category.trim().length() > 0) editIntent.putExtra("forced_category", category.trim());


        PendingIntent edit = PendingIntent.getActivity(context, 100, editIntent, flags());
        String amountText = amount > 0 ? money(amount) : "待确认";
        String safeType = type == null ? "支出" : type;
        String typeMark = "收入".equals(safeType) ? "🟢 收入" : "🔴 支出";
        String title = "识别到账单 · " + typeMark;
        String text = amountText + (note == null || note.trim().isEmpty() ? "" : " · " + note.trim());

        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(context, REVIEW_CHANNEL_ID)
                : new Notification.Builder(context);

        Notification.BigTextStyle style = new Notification.BigTextStyle()
                .setBigContentTitle(title)
                .bigText(coloredLine(typeMark
                        + "\n金额：" + amountText
                        + "\n账户：" + (account == null ? "微信" : account)
                        + "\n分类：" + (category == null ? "人情" : category)
                        + "\n备注：" + (note == null || note.trim().isEmpty() ? "自动识别记账" : note.trim())
                        + "\n点通知核对并记账。"));

        builder.setSmallIcon(com.liyuhui.smartledger.R.drawable.ic_launcher_foreground)
                .setContentTitle(title)
                .setContentText(coloredLine(typeMark + " " + text))
                .setStyle(style)
                .setContentIntent(edit)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setAutoCancel(true)
                .setOngoing(false)
                .addAction(com.liyuhui.smartledger.R.drawable.ic_launcher_foreground, "编辑确认", edit);

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) builder.setPriority(Notification.PRIORITY_HIGH);
        try { manager.notify(REVIEW_NOTIFICATION_ID, builder.build()); } catch(SecurityException ignored){}
    }

    private static SpannableString coloredLine(String s) {
        SpannableString sp = new SpannableString(s);
        applyColor(sp, s, "收入", GREEN);
        applyColor(sp, s, "今日收入", GREEN);
        applyColor(sp, s, "支出", RED);
        applyColor(sp, s, "今日支出", RED);
        return sp;
    }

    private static void applyColor(SpannableString sp, String s, String key, int color) {
        int start = s.indexOf(key);
        while (start >= 0) {
            int end = Math.min(s.length(), start + key.length() + 12);
            sp.setSpan(new ForegroundColorSpan(color), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            start = s.indexOf(key, end);
        }
    }

    private static void ensureChannels(NotificationManager manager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID, "灵犀快捷记账", NotificationManager.IMPORTANCE_DEFAULT);
            channel.setDescription("今日收支与快捷记账入口");
            manager.createNotificationChannel(channel);
            NotificationChannel reviewChannel = new NotificationChannel(REVIEW_CHANNEL_ID, "账单识别确认", NotificationManager.IMPORTANCE_HIGH);
            reviewChannel.setDescription("识别到账单后提醒确认记账");
            manager.createNotificationChannel(reviewChannel);
        }
    }

    private static long[] todayTotals(Context c) {
        java.util.Calendar day=java.util.Calendar.getInstance();
        day.set(java.util.Calendar.HOUR_OF_DAY,0);day.set(java.util.Calendar.MINUTE,0);
        day.set(java.util.Calendar.SECOND,0);day.set(java.util.Calendar.MILLISECOND,0);
        String start=Long.toString(day.getTimeInMillis());
        day.add(java.util.Calendar.DAY_OF_MONTH,1);
        String end=Long.toString(day.getTimeInMillis());
        long[] totals=new long[3];
        String sql="SELECT type,SUM(CAST(ROUND(amount*100) AS INTEGER)) FROM entries WHERE time>=? AND time<? GROUP BY type";
        try(MainActivity.LedgerDb db=new MainActivity.LedgerDb(c);
            android.database.Cursor rows=db.getReadableDatabase().rawQuery(sql,new String[]{start,end})){
            while(rows.moveToNext()){
                if("收入".equals(rows.getString(0)))totals[0]=rows.getLong(1);
                if("支出".equals(rows.getString(0)))totals[1]=rows.getLong(1);
            }
        }
        totals[2]=totals[0]-totals[1];
        return totals;
    }

    private static String money(double v) {
        return "¥" + String.format(Locale.CHINA, "%.2f", v);
    }


    private static Intent mainIntent(Context context) {
        Intent intent = new Intent(context, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return intent;
    }

    private static Intent quickIntent(Context context, String type) {
        Intent intent = new Intent(context, QuickEntryActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        intent.putExtra("source", "通知栏快捷记账");
        if (type != null) intent.putExtra("forced_type", type);
        return intent;
    }

    private static int flags() {
        int f = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) f |= PendingIntent.FLAG_IMMUTABLE;
        return f;
    }
}
