package com.liyuhui.smartledger;

/** Debounce the UI only. AccessHealth retains the original OS observations for diagnosis. */
final class RecognitionState {
    enum Mode {
        CHECKING("检测中"), ACTIVE("已开启"), NOTICES("仅通知"), OFF("已关闭"),
        WAITING("连接中"), DETACHED("未连接"), UNKNOWN("待核对");
        final String label;
        Mode(String label){this.label=label;}
    }
    static final class State {
        final int enabled;
        final boolean live, listener;
        final Mode mode;
        final long retry;
        State(int value,boolean bound,boolean notify,Mode m,long delay){
            enabled=value;live=bound;listener=notify;mode=m;retry=delay;
        }
        boolean same(State s){
            return s!=null && mode==s.mode && enabled==s.enabled && live==s.live && listener==s.listener;
        }
        String description(){
            switch(mode){
                case ACTIVE: return listener?"支付页面与支付通知均已连接":"支付页面识别已连接";
                case NOTICES: return enabled==0?"无障碍已关闭，仅识别支持的支付通知":
                    enabled==1?"无障碍未连接，支付通知可用":"仅支付通知已连接";
                case WAITING: return listener?"等待无障碍连接，支付通知可用":"等待系统连接支付识别服务";
                case DETACHED: return enabled==1?"系统开关已开，服务尚未连接":"页面识别和支付通知均未连接";
                case OFF: return "无障碍已关闭，支付通知未连接";
                case UNKNOWN: return "请到自动记账设置核对系统状态";
                default: return "正在核对服务状态";
            }
        }
    }
    // No settings query or delayed retry in callback-only mode.
    static State snapshot(boolean live,boolean listener){
        return new State(-1,live,listener,live?Mode.ACTIVE:listener?Mode.NOTICES:Mode.DETACHED,0);
    }
    private int previous=-2;
    private boolean wasLive, wasListener;
    private long since;
    State sample(int enabled,boolean live,boolean listener,long now){
        if(previous!=enabled || wasLive!=live || (!live && wasListener!=listener)){
            previous=enabled;wasLive=live;wasListener=listener;since=now;
        }
        long elapsed=now-since;
        // Give Settings and the two independent service callbacks time to converge.
        long settle=live && enabled!=0?900:2200;
        if(elapsed<settle)
            return new State(-2,false,listener,Mode.CHECKING,settle-elapsed);
        if(live && enabled==0)return new State(0,false,listener,Mode.UNKNOWN,0);
        if(live)return new State(enabled,true,listener,Mode.ACTIVE,0);
        if(enabled==1 && elapsed<8000)
            return new State(1,false,listener,Mode.WAITING,8000-elapsed);
        Mode mode=listener?Mode.NOTICES:enabled==1?Mode.DETACHED:enabled==0?Mode.OFF:Mode.UNKNOWN;
        return new State(enabled,false,listener,mode,0);
    }
}
