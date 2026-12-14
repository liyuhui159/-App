package com.liyuhui.smartledger;

import java.math.BigDecimal;
import java.text.Normalizer;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Receipt text only. No Android dependencies, so the production rules can run in JVM tests. */
final class PaymentReader {
    private static class Rules {
        private static final String NUM = "([0-9]{1,9}(?:\\.[0-9]{1,2})?)(?![0-9.,:年月日%])";
        private static final String SEP = "\\s*[:：]?\\s*[+\\-−]?\\s*";
        private static final Pattern MONEY = Pattern.compile("(?:¥|人民币|CNY|RMB)"+SEP+NUM,Pattern.CASE_INSENSITIVE);
        private static final Pattern YUAN = Pattern.compile("(?<![\\d.:])"+NUM+"\\s*元");
        private static final Pattern LABEL = Pattern.compile("(?:实际支付|实付金额|实付|实际付款|支付金额|付款金额|转账金额|红包金额|到账金额|收款金额|消费金额|退款金额|交易金额|付款|消费|扣款|支出|到账|收款成功)"+SEP+"(?:¥\\s*)?"+NUM);
        private static final Pattern DECIMAL = Pattern.compile("(?<![\\d.:a-zA-Z])([0-9]{1,8}\\.[0-9]{2})(?![\\d.:a-zA-Z%])");
        private static final Pattern TARGET = Pattern.compile("待\\s*([^¥\\n，,。]{1,26}?)\\s*确认收款");
        private static final Pattern SUCCESS = Pattern.compile("支付成功|付款成功|转账成功|交易成功|已支付|已付款|扣款成功|收款成功|已收款|收款到账|款项已到账|退款成功|退款到账|红包退款|红包已发出|等待对方领取|已领取红包");
        private static final Pattern REJECT = Pattern.compile("支付失败|支付未成功|未支付成功|付款失败|转账失败|交易失败|支付中|待支付|等待支付|取消支付|已取消|请输入.{0,6}密码|输入验证码|支付密码|未付款|交易关闭|已撤销|验证码|短信口令|并未支付|是否支付成功|支付成功后|支付成功了吗|支付成功吗|付款成功后|转账成功后|是否付款成功");
        private static final Pattern SKIP = Pattern.compile("(优惠券?|立减|红包抵扣|抵扣|手续费|原价|折扣|剩余|余额|已省|节省|积分|返现|满减|可用额度|订单号|交易号|单号|尾号|银行卡号|订单编号|手机号|支付时间|付款时间|交易时间|时间|日期|版本|编号|费率|运费|找零)\\s*[:：]?\\s*[+-]?\\s*$");
        private static final Pattern MERCHANT = Pattern.compile("(?:商户名称|商户全称|商家名称|收款方|付款给|转账给|商户|收款商户)\\s*:?\\s*([^¥,。\\n:]{1,32}?)(?=\\s*(?:支付方式|交易时间|商品说明|转账金额|实付|订单|金额|支付成功|完成|¥|\\n|$))");
        private static final Pattern CHAT = Pattern.compile("按住说话|按住 说话|聊天记录|通讯录|聊天信息|朋友圈|\\[转账\\]|\\[微信红包\\]");
    }
    static final class Receipt {
        final long cents;
        final String type,account,note,category,sub,merchant;
        final int strength;
        Receipt(long n,String a,String t,String title,String cat,String s,String m,int rank) {
            cents=n;account=a;type=t;note=title;category=cat;sub=s;merchant=m;strength=rank;
        }
        
    }

    static boolean allowed(String pkg) {
        if(pkg==null)return false;
        switch(pkg){
            case "com.tencent.mm": case "com.eg.android.AlipayGphone":
            case "com.unionpay": case "com.chinamworld.bocmbci":
            case "com.chinamworld.main": case "com.icbc":
            case "com.android.bankabc": case "cmb.pb":
            case "com.bankcomm.Bankcomm": case "com.pingan.bank":
            case "com.cib.cibmb": case "com.spdbccc.app": case "com.cmbchina.ccd.pluto.cmbActivity":
            case "com.psbc.mbank": return true;
            default:return false;
        }
    }

    static String normalize(String raw) {
        if(raw==null)return "";
        return Normalizer.normalize(raw,Normalizer.Form.NFKC)
            .replaceAll("[\\u200B-\\u200F\\u202A-\\u202E\\u2060\\uFEFF]","")
            .replaceAll("[\\t\\r ]+"," ")
            .replaceAll("(?<=\\d),(?=\\d{3}(?:,|\\.|\\D|$))","")
            .replaceAll("(?<=\\d)\\s*[.．]\\s*(?=\\d)",".")
            .replaceAll("(?<=\\.)([0-9])\\s+([0-9])(?=\\s|元|$)","$1$2")
            .trim();
    }
    static boolean status(String text){
        return text!=null&&(Rules.SUCCESS.matcher(text).find()||Rules.TARGET.matcher(text).find()
            ||text.contains("账单详情")||text.contains("交易详情")||text.contains("红包金额"));
    }
    private static boolean has(String s,String... words){
        for(String w:words)if(s.contains(w))return true;
        return false;
    }
    private static class Amount {
        long cents;
        int rank;
        boolean ambiguous;
        void scan(Pattern p,String text,int weight) {
            Matcher m=p.matcher(text);
            while(m.find()){
                String before=text.substring(Math.max(0,m.start()-18),m.start());
                if(Rules.SKIP.matcher(before).find())continue;
                if(before.matches("(?s).*(?:余额|优惠|手续费|立减|原价|已省|返现|订单号|交易号|单号|尾号|编号|时间|日期|版本|费率)\\s*:?\\s*[¥+\\-]?\\s*$"))continue;
                if(p==Rules.DECIMAL && before.matches("(?s).*¥\\s*$"))continue;
                if(p==Rules.YUAN && before.matches("(?s).*¥\\s*$"))continue;
                if(p==Rules.DECIMAL && text.substring(m.end()).matches("(?s)^\\s*(?:折|%|元|MB|KB|GB|公里|积分|倍).*"))continue;
                long n;
                try { n=new BigDecimal(m.group(1)).movePointRight(2).longValueExact(); }
                catch(RuntimeException ignore){continue;}
                if(n<=0 || n>99999999999L)continue;
                int score=weight;
                if(p==Rules.LABEL && has(m.group(),"实付","实际","支付金额","付款金额","转账金额","到账金额","红包金额","消费金额"))score=100;
                if(score>rank){rank=score;cents=n;ambiguous=false;}
                else if(score==rank&&n!=cents)ambiguous=true;
            }
        }
    }
    static Receipt parse(String pkg,String raw,boolean notification) {
        if(!allowed(pkg)||raw==null||raw.length()>12000)return null;
        String text=normalize(raw);
        if(text.isEmpty())return null;
        Matcher marker=Rules.SUCCESS.matcher(text);
        boolean confirmed=marker.find();
        if(confirmed&&marker.start()>0 && Rules.CHAT.matcher(text.substring(0,marker.start())).find()){
            if(!Rules.TARGET.matcher(text).find() && !has(text,"支付方式","收款方","实际支付","实付金额"))return null;
            text=text.substring(marker.start());
        }
        if(Rules.REJECT.matcher(text).find())return null;
        boolean detail=has(text,"账单详情","交易详情")&&has(text,"支付方式","交易状态","当前状态","交易时间");
        boolean notice=notification&&has(text,"消费","扣款","账户支出","付款","收入到账","入账","收到转账","收款到账","转账支出","支出人民币");
        Matcher target=Rules.TARGET.matcher(text);
        boolean waiting=target.find();
        if(!confirmed&&!waiting&&!detail&&!notice)return null;
        if(notification&&!confirmed&&!detail&&!notice)return null;
        if(!notification&&Rules.CHAT.matcher(text).find()&&!waiting&&!detail)return null;
        if(has(text,"待付款","支付取消","退款中","付款码","请输入金额"))return null;
        String account="com.tencent.mm".equals(pkg)?"微信":pkg.contains("Alipay")?"支付宝":"银行卡";
        if("支付宝".equals(account)&&text.contains("花呗"))account="花呗";
        boolean refund=has(text,"退款成功","退款到账","红包退款","退款已到账");
        boolean income=refund||(!waiting&&has(text,"收款成功","已收款","收款到账","款项已到账","已领取红包","收入到账","入账","收到转账"));
        boolean red=text.contains("红包")&&has(text,"红包金额","已领取红包","红包已发出","等待对方领取","红包退款");
        boolean transfer=waiting||has(text,"转账成功","转账金额","给对方转账","转账给","已转账","收到转账","转账支出");
        Amount a=new Amount();
        a.scan(Rules.LABEL,text,76);a.scan(Rules.MONEY,text,85);a.scan(Rules.YUAN,text,68);
        if(confirmed||waiting||detail)a.scan(Rules.DECIMAL,text,40);
        long cents=a.ambiguous?0:a.cents;
        if(notification&&cents==0)return null;
        if(!confirmed&&!waiting&&cents==0)return null;
        String who=waiting?target.group(1).trim():"";
        if(who.isEmpty()){
            Matcher merchant=Rules.MERCHANT.matcher(text);
            if(merchant.find())who=merchant.group(1).trim();
        }
        if(who.isEmpty())for(String known:new String[]{"肯德基","麦当劳","星巴克","瑞幸","美团","饿了么","滴滴","京东","淘宝","拼多多"}){
            if(text.contains(known)){who=known;break;}
        }
        if(who.matches(".*[0-9]{7,}.*")||has(who,"支付成功","验证码","指纹","收款方"))who="";
        String title=refund?"退款":red?"红包":transfer?account+"转账":income?"收款":"支付消费";
        String cat=refund?"退款":transfer||red?"人情":"其他";
        String sub=refund?"":red?"红包":transfer?"转账":"";
        String note=who.isEmpty()?title:transfer||red?title+" · "+who:who;
        return new Receipt(cents,account,income?"收入":"支出",note,cat,sub,who,cents==0?0:a.rank);
    }
}
