package com.liyuhui.smartledger;

/** Collapse overlapping screen events and payment notifications before presenting a receipt. */
final class ReviewGate {
    private PaymentReader.Receipt previous;
    private long last;
    synchronized boolean accept(PaymentReader.Receipt next,long now) {
        if(previous!=null && now-last<24000 && previous.account.equals(next.account)
                && previous.type.equals(next.type)) {
            if(next.cents==0)return false;
            if(previous.cents==next.cents) {
                boolean distinct=!previous.merchant.isEmpty()&&!next.merchant.isEmpty()
                    &&!previous.merchant.equals(next.merchant);
                
                if(!distinct)return false;
            }
        }
        previous=next;last=now;return true;
    }
}
