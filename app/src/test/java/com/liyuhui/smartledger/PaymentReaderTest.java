package com.liyuhui.smartledger;

public class PaymentReaderTest {
    static int count;
    static String wx="com.tencent.mm";
    static PaymentReader.Receipt read(String s){return PaymentReader.parse(wx,s,false);}
    static void check(boolean pass,String info){
        if(!pass)throw new AssertionError(info);
        count++;
    }
    static void money(String s,long cents){
        PaymentReader.Receipt r=read(s);
        check(r!=null&&r.cents==cents,s+" -> "+(r==null?"null":r.cents));
    }
    public static void main(String[] args){
        String intro="支付成功\n待示例商家确认收款\n";
        String suffix="\n开启指纹支付，支付时可通过验证指纹快速完成付款。\n稍后再说\n开启指纹支付\n完成";
        for(String n:new String[]{"￥0.01","¥ 0.01","¥\n0\n.01","¥\n0\n.\n01","0 . 0 1","0.01元","０．０１","¥\u200b 0.01"})
            money(intro+n+suffix,1);
        PaymentReader.Receipt r=read(intro+"¥ 0.01"+suffix);
        check(r.type.equals("支出")&&r.account.equals("微信")&&r.merchant.equals("示例商家")&&r.category.equals("人情")&&r.sub.equals("转账"),"recipient");
        money("支付成功 订单号 202612150000101  2026-12-15 01:31:32",0);
        money("支付成功 01:31   51%  100mm  12月5日",0);
        money("支付成功\n¥ 1,208.36\n优惠 ¥5.00\n余额 ¥ 518.09",120836);
        money("支付成功 订单金额 ¥90.00 实际支付 ￥75.80",7580);
        money("转账成功 ¥9.30 ¥6.70",0);
        money("支付成功 优惠 2.00元 余额 ¥200.00",0);
        money("支付成功 付款金额 89.00",8900);
        money("支付成功 ￥0.00",0);
        money("支付成功 ¥0.019",0);
        money("支付成功 ¥88",8800);
        money("支付成功 12.00元 交易时间 2026-12-15 22:00",1200);
        money("红包金额 1.20 元 等待对方领取",120);
        check("收入".equals(read("退款成功 ¥21.10").type),"refund");
        check("收入".equals(read("收款成功 10.99元").type),"receipt");
        check("支付宝".equals(PaymentReader.parse("com.eg.android.AlipayGphone","支付成功 ¥0.01",false).account),"Alipay");
        check(PaymentReader.parse(wx,"微信支付 消费人民币9.99元",true).cents==999,"notification");
        for(String bad:new String[]{"支付失败 ¥10.01","等待付款 ¥21","支付密码 999999","未支付成功 12.99元","订单 88.00","转账给某人 转账金额 10","确认支付 12.00","支付成功后完成订单 1.00","[转账] 请收款 22.00","支付成功 验证码 123456","支付成功 交易关闭","聊天记录 支付成功 ¥31.02","微信支付 转账过期退还通知 ¥ 17.03"})
            check(read(bad)==null,bad);
        check(PaymentReader.parse("com.example.chat","支付成功 ¥ 12",false)==null,"other apps");
        ReviewGate g=new ReviewGate();
        check(g.accept(read("支付成功"),0),"empty");
        check(g.accept(r,500),"late amount");
        check(!g.accept(r,1000)&&!g.accept(read("支付成功"),2100),"repeat");
        check(!g.accept(read("支付成功 ¥0.01"),3500),"same notification");
        check(g.accept(read("支付成功 ¥5"),3900),"new payment");
        check(g.accept(r,30000),"next transaction");
        System.out.println(count+" receipt and duplicate checks passed");
    }
}
