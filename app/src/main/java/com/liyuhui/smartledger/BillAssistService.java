package com.liyuhui.smartledger;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityWindowInfo;
import android.content.Context;
import android.content.Intent;
import java.util.List;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.lang.ref.WeakReference;
import java.util.Locale;

public class BillAssistService extends AccessibilityService {
    private static volatile WeakReference<BillAssistService> active=new WeakReference<>(null);
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Handler scans=new Handler(Looper.getMainLooper());
    private WindowManager windows;
    private View card;
    private long lastScan, started;
    private String scanning="";
    private int scanWindow=-1;
    private PaymentReader.Receipt best;
    private boolean dark,preview;
    private int ink,muted,accent,fill;
    private static final ReviewGate gate=new ReviewGate();

    @Override public void onCreate(){
        super.onCreate();
        AccessHealth.mark(this,"created");
    }
    @Override protected void onServiceConnected(){
        super.onServiceConnected();
        active=new WeakReference<>(this);
        AccessHealth.mark(this,"bound");
        AccessHealth.changed(this);
    }
    static boolean connected(){return active.get()!=null;}
    @Override public void onInterrupt(){stopScanning();dismiss();}
    @Override public boolean onUnbind(Intent intent){
        if(active.get()==this)active.clear();
        stopScanning();dismiss();main.removeCallbacksAndMessages(null);
        windows=null;
        AccessHealth.mark(this,"unbound");
        AccessHealth.changed(this);
        return super.onUnbind(intent);
    }
    @Override public void onDestroy(){
        AccessHealth.mark(this,"destroyed");
        AccessHealth.changed(this);
        if(active.get()==this)active.clear();
        stopScanning();dismiss();main.removeCallbacksAndMessages(null);super.onDestroy();
    }

    // This sample uses the same parser and overlay without writing a transaction.
    static void demo(Context c){
        BillAssistService s=active.get();
        if(s==null){Toast.makeText(c,"支付识别尚未连接，请查看本机诊断",Toast.LENGTH_LONG).show();return;}
        if(s.card!=null&&!s.preview){s.toast("请先处理当前账单");return;}
        try {
            if(!s.present(PaymentReader.parse("com.tencent.mm","支付成功\n待示例商家确认收款\n¥\n0\n.01\n完成",false),true))s.toast("弹窗未显示，请检查无障碍权限");
        } catch(RuntimeException|LinkageError ex) {
            AccessHealth.problem(c,"识别自测",ex);
            s.toast("自测未完成，请查看本机诊断");
        }
    }
    private void stopScanning(){
        scans.removeCallbacksAndMessages(null);
        scanning="";best=null;started=0;scanWindow=-1;
    }
    @Override public void onAccessibilityEvent(AccessibilityEvent e){
        if(active.get()!=this)return;
        try { readPayment(e); }
        catch(RuntimeException|LinkageError ex){stopScanning();AccessHealth.problem(this,"支付页面",ex);}
    }
    private void readPayment(AccessibilityEvent e){
        if(e==null||e.getPackageName()==null||e.isPassword())return;
        String pkg=e.getPackageName().toString();
        if(!PaymentReader.allowed(pkg))return;
        final int kind=e.getEventType();
        if(kind!=AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && kind!=AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
                && kind!=AccessibilityEvent.TYPE_WINDOWS_CHANGED && kind!=AccessibilityEvent.TYPE_VIEW_CLICKED)return;
        StringBuilder detail=new StringBuilder();
        for(CharSequence line:e.getText())append(detail,line);
        append(detail,e.getContentDescription());
        String event=detail.toString();
        long now=SystemClock.elapsedRealtime();
        boolean signal=PaymentReader.status(event);
        boolean retry=scanning.equals(pkg)&&now-started<2900&&scanWindow==e.getWindowId();
        if(!signal&&!retry&&kind==AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED&&now-lastScan<170)return;
        lastScan=now;
        String surface=visibleReceipt(pkg,signal||retry);
        PaymentReader.Receipt current=PaymentReader.parse(pkg,surface,false);
        PaymentReader.Receipt hint=signal?PaymentReader.parse(pkg,event,false):null;
        PaymentReader.Receipt r=prefer(current,hint);
        if(r==null&&retry&&best!=null&&best.cents==0&&event.matches("(?s)\\s*[¥￥]?\\s*\\d{1,8}[.．]\\d{1,2}\\s*元?\\s*")){
            PaymentReader.Receipt amount=PaymentReader.parse(pkg,"支付成功\n"+event,false);
            if(amount!=null)r=withAmount(best,amount);
        }
        if(r==null)return;
        if(!retry||best==null||(best.cents>0&&r.cents>0&&r.cents!=best.cents)){
            stopScanning();scanning=pkg;started=now;scanWindow=e.getWindowId();best=r;
            for(int delay:new int[]{180,490,980,1750,2650}){
                scans.postDelayed(()->{
                    try { rescan(pkg,delay); }
                    catch(RuntimeException|LinkageError ex){stopScanning();AccessHealth.problem(this,"复核",ex);}
                },delay);
            }
        }else best=prefer(best,r);
        if(best.cents>0&&now-started>=170)review(this,best);
    }
    private static PaymentReader.Receipt withAmount(PaymentReader.Receipt base,PaymentReader.Receipt amount){
        return new PaymentReader.Receipt(amount.cents,base.account,base.type,base.note,base.category,base.sub,base.merchant,amount.strength);
    }
    private static PaymentReader.Receipt prefer(PaymentReader.Receipt a,PaymentReader.Receipt b){
        if(a==null)return b;if(b==null)return a;
        if(a.cents!=0&&b.cents!=0&&a.cents!=b.cents)return a.strength>=b.strength?a:b;
        if(!a.account.equals(b.account)||!a.type.equals(b.type))return b.strength>a.strength?b:a;
        PaymentReader.Receipt rich=(!b.merchant.isEmpty()||a.merchant.isEmpty()&&!b.sub.isEmpty())?b:a;
        return withAmount(rich,b.strength>a.strength?b:a);
    }
    private void rescan(String pkg,int delay){
        if(!scanning.equals(pkg))return;
        best=prefer(best,PaymentReader.parse(pkg,visibleReceipt(pkg,true),false));
        if(best!=null&&(best.cents>0||delay>=1750))review(this,best);
        if(delay>=2650)stopScanning();
    }
    private static void append(StringBuilder b,CharSequence cs){
        if(cs==null||cs.length()>700||b.length()>=5600)return;
        String text=cs.toString().trim();
        if(!text.isEmpty())b.append(text).append('\n');
    }
    // Dialogs may take focus while the completed transaction stays visible in a second pane.
    private String visibleReceipt(String pkg,boolean retry){
        AccessibilityNodeInfo root=null;
        try{
            root=getRootInActiveWindow();
            if(root==null||!samePackage(root,pkg))return "";
            String text=receiptPane(root);
            if(!retry||!text.isEmpty())return text;
            int activeId=root.getWindowId();
            List<AccessibilityWindowInfo> list=getWindows();
            if(list==null)return "";
            try{
                for(AccessibilityWindowInfo window:list){
                    if(window.getType()!=AccessibilityWindowInfo.TYPE_APPLICATION||window.getId()==activeId)continue;
                    AccessibilityNodeInfo pane=window.getRoot();
                    if(pane==null)continue;
                    try{
                        if(!samePackage(pane,pkg))continue;
                        String receipt=receiptPane(pane);
                        if(!receipt.isEmpty())return receipt;
                    }finally{pane.recycle();}
                }
            }finally{for(AccessibilityWindowInfo w:list)w.recycle();}
            return "";
        }catch(RuntimeException unavailable){return "";}
        finally{if(root!=null)root.recycle();}
    }
    private boolean samePackage(AccessibilityNodeInfo node,String pkg){
        CharSequence name=node.getPackageName();
        return name!=null&&pkg.contentEquals(name);
    }
    private String receiptPane(AccessibilityNodeInfo root){
        StringBuilder text=new StringBuilder();
        collect(root,text,0,new int[]{0});
        String all=text.toString();
        int start=all.lastIndexOf("\n支付成功\n");
        if(start>0 && (all.contains("确认收款")||all.contains("通讯录")||all.contains("服务号")))
            all=all.substring(start+1);
        return PaymentReader.status(all)?all:"";
    }
    private void collect(AccessibilityNodeInfo n,StringBuilder b,int depth,int[] count){
        if(n==null||depth>24||++count[0]>350||b.length()>=5600||n.isPassword()||n.isEditable())return;
        if(n.isVisibleToUser()){
            CharSequence t=n.getText(),desc=n.getContentDescription();
            append(b,t);
            if(desc!=null&&!desc.toString().contentEquals(t==null?"":t))append(b,desc);
        }
        for(int i=0;i<n.getChildCount()&&count[0]<350&&b.length()<5600;i++){
            AccessibilityNodeInfo child=n.getChild(i);
            if(child==null)continue;
            try{collect(child,b,depth+1,count);}finally{child.recycle();}
        }
    }
    static String category(PaymentReader.Receipt r){
        return "其他".equals(r.category)?MainActivity.SmartParser.inferCategory(r.note,r.type):r.category;
    }
    static void review(Context context,PaymentReader.Receipt r){
        if(r==null)return;
        if(Looper.myLooper()!=Looper.getMainLooper()){
            new Handler(Looper.getMainLooper()).post(()->review(context,r));return;
        }
        BillAssistService s=active.get();
        if(!gate.accept(r,SystemClock.elapsedRealtime()))return;
        if(s!=null && MainActivity.useBottomOverlay(context)){
            if(s.present(r,false))return;
        }
        QuickNotificationHelper.showBillReview(context,"",r.account,r.type,"支付识别",r.cents/100.0,r.note,category(r),r.sub,r.merchant);
    }
    private void dismiss(){
        if(card!=null&&windows!=null)try{windows.removeViewImmediate(card);}catch(RuntimeException ignored){}
        card=null;preview=false;
    }
    private void toast(String msg){Toast.makeText(this,msg,Toast.LENGTH_SHORT).show();}
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private GradientDrawable round(int color,int r){
        GradientDrawable shape=new GradientDrawable();shape.setColor(color);shape.setCornerRadius(dp(r));return shape;
    }
    private TextView label(String value,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color);
        if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        t.setMaxLines(2);t.setEllipsize(android.text.TextUtils.TruncateAt.END);return t;
    }
    private LinearLayout row(){
        LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;
    }
    private Button action(String title,boolean primary){
        Button b=new Button(this);b.setText(title);b.setTextSize(15);b.setPadding(dp(4),0,dp(4),0);
        b.setAllCaps(false);b.setMinWidth(0);b.setMinimumWidth(0);b.setStateListAnimator(null);
        b.setTextColor(primary?(dark?0xff164778:Color.WHITE):ink);
        b.setBackground(round(primary?(dark?0xffd6e9fc:0xff215d99):fill,15));
        return b;
    }
    private boolean present(PaymentReader.Receipt r,boolean sample){
        if(r==null)return false;
        try { if(windows==null)windows=(WindowManager)getSystemService(WINDOW_SERVICE); }
        catch(RuntimeException ex){AccessHealth.problem(this,"窗口",ex);return false;}
        if(windows==null)return false;
        dismiss();preview=sample;
        dark=MainActivity.night(this);
        ink=dark?0xffe4e5ea:0xff202937;muted=dark?0xffb1b5bf:0xff627081;
        accent=dark?0xffacd3f6:0xff2366a5;fill=dark?0xff2a3039:0xffedf1f6;
        LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(17),dp(15),dp(17),dp(16));body.setElevation(dp(6));
        GradientDrawable bg=round(dark?0xff1b1e23:Color.WHITE,23);
        bg.setStroke(dp(1),dark?0xff363c44:0xffe5ebf1);body.setBackground(bg);
        LinearLayout head=row();
        TextView badge=label(sample?"模拟账单":"灵犀记账",12,accent,true);
        badge.setBackground(round(dark?0xff304055:0xffe3effe,10));badge.setPadding(dp(9),dp(4),dp(9),dp(4));head.addView(badge);
        TextView source=label(r.account+" · "+r.type,13,muted,false);
        source.setGravity(Gravity.END);head.addView(source,new LinearLayout.LayoutParams(0,-2,1));
        body.addView(head);
        String amount=r.cents>0?String.format(Locale.CHINA,"¥ %,.2f",r.cents/100.0):"金额待补充";
        TextView money=label(amount,r.cents>0?30:22,ink,true);money.setPadding(0,dp(7),0,dp(1));body.addView(money);
        String cat=category(r);
        TextView summary=label(MainActivity.iconForCategory(cat)+"  "+cat+"   ·   "+r.note,14,muted,false);
        summary.setPadding(0,0,0,dp(13));body.addView(summary);
        LinearLayout actions=row();
        Button cancel=action("忽略",false),edit=action("编辑",false),ok=action("确定",true);
        for(Button b:new Button[]{cancel,edit,ok}){
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(46),b==ok?1.35f:1f);
            if(b!=cancel)lp.leftMargin=dp(9);
            actions.addView(b,lp);
        }
        body.addView(actions);
        cancel.setOnClickListener(v->{if(card==body){stopScanning();dismiss();}});
        edit.setOnClickListener(v->{if(card==body)openEditor(r,sample);});
        body.setOnClickListener(v->{if(card==body)openEditor(r,sample);});
        ok.setContentDescription(r.cents>0?"确定记入灵犀账本":"确定并补充金额");
        ok.setOnClickListener(v->{
            if(card!=body||!v.isEnabled())return;
            if(r.cents==0){openEditor(r,sample);return;}
            if(sample){dismiss();toast("识别测试通过，未写入账本");return;}
            v.setEnabled(false);
            MainActivity.Entry e=new MainActivity.Entry();
            e.account=r.account;e.type=r.type;e.amount=r.cents/100.0;e.category=cat;e.sub=r.sub;e.note=r.note;
            e.source="支付识别";e.merchant=r.merchant;
            try(MainActivity.LedgerDb db=new MainActivity.LedgerDb(this)){
                if(db.insert(e)<0)throw new IllegalStateException();
            }catch(RuntimeException ex){v.setEnabled(true);toast("保存失败，请重试");return;}
            stopScanning();dismiss();toast("已记账  "+amount);
            QuickNotificationHelper.show(this);
        });
        int width=Math.min(dp(384),getResources().getDisplayMetrics().widthPixels-dp(24));
        WindowManager.LayoutParams lp=new WindowManager.LayoutParams(width,WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                android.graphics.PixelFormat.TRANSLUCENT);
        lp.gravity=Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL;lp.y=dp(18);
        card=body;
        try{windows.addView(body,lp);}catch(RuntimeException ex){AccessHealth.problem(this,"弹窗",ex);dismiss();return false;}
        main.postDelayed(()->{if(card==body)dismiss();},30000L);
        return true;
    }
    private void openEditor(PaymentReader.Receipt r,boolean sample){
        Intent i=new Intent(this,QuickEntryActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
        i.putExtra("forced_type",r.type).putExtra("forced_note",r.note).putExtra("forced_category",category(r))
            .putExtra("forced_amount",r.cents/100.0).putExtra("forced_account",r.account).putExtra("sub",r.sub)
            .putExtra("merchant",r.merchant).putExtra("source","支付识别").putExtra("sample",sample);
        try{startActivity(i);stopScanning();dismiss();}
        catch(RuntimeException failed){toast("无法打开编辑，请检查后台弹窗权限");}
    }
}
