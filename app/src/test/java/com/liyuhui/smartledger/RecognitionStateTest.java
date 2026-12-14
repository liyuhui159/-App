package com.liyuhui.smartledger;

import static com.liyuhui.smartledger.RecognitionState.Mode.*;

/** Uses a synthetic monotonic clock. No Android service or user data required. */
public final class RecognitionStateTest {
    private static int count;
    private static final RecognitionState tracker=new RecognitionState();
    private static void check(long time,int enabled,boolean live,boolean listener,RecognitionState.Mode expected){
        RecognitionState.State s=tracker.sample(enabled,live,listener,time);
        if(s.mode!=expected || (s.mode==ACTIVE)!=s.live || s.description().length()==0
            || ((expected==CHECKING || expected==WAITING)!=(s.retry>0)))
            throw new AssertionError(time+" "+s.mode+" expected "+expected);
        count++;
    }
    public static void main(String[] args){
        check(0,0,false,false,CHECKING);
        check(2200,0,false,false,OFF);
        check(2400,1,false,false,CHECKING);
        check(4600,1,false,false,WAITING);
        check(4900,1,true,false,CHECKING);
        check(5800,1,true,false,ACTIVE);
        check(6000,1,true,true,ACTIVE);
        check(6100,0,true,true,CHECKING);
        check(6200,1,true,true,CHECKING);
        check(7200,1,true,true,ACTIVE);
        for(int i=0;i<20;i++)check(8000+i*400,i%2,i%2==1,false,CHECKING);
        check(17000,1,true,false,ACTIVE);
        check(18000,1,false,false,CHECKING);
        check(20300,1,false,false,WAITING);
        check(26000,1,false,false,DETACHED);
        check(26200,1,false,true,CHECKING);
        check(34500,1,false,true,NOTICES);
        check(35000,0,false,true,CHECKING);
        check(37300,0,false,true,NOTICES);
        check(38000,0,false,false,CHECKING);
        check(41000,0,false,false,OFF);
        check(42000,-1,false,false,CHECKING);
        check(44500,-1,false,false,UNKNOWN);
        check(45000,-1,true,false,CHECKING);
        check(46000,-1,true,false,ACTIVE);
        check(47000,0,true,false,CHECKING);
        check(50000,0,true,false,UNKNOWN);
        for(boolean live:new boolean[]{false,true})for(boolean listener:new boolean[]{false,true}){
            RecognitionState.State s=RecognitionState.snapshot(live,listener);
            if(s.enabled!=-1 || s.retry!=0 || s.live!=live || s.listener!=listener
                || s.mode!=(live?ACTIVE:listener?NOTICES:DETACHED)
                || s.description().contains("开关已开") || s.description().contains("已关闭"))
                throw new AssertionError("Unexpected passive state "+s.mode);
            count++;
        }
        System.out.println(count+" recognition state checks passed");
    }
}
