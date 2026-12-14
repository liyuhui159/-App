package com.liyuhui.smartledger;

import android.content.Intent;
import android.os.Bundle;
import android.view.WindowManager;
import org.json.JSONException;
import org.json.JSONObject;

/** The review sheet uses the ledger's existing local form, icons and SQLite transaction. */
public class QuickEntryActivity extends MainActivity {
    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        if("支付识别".equals(getIntent().getStringExtra("source")))
            QuickNotificationHelper.clearReview(this);
    }
    private String extra(String key,String fallback){
        String value=getIntent().getStringExtra(key);
        return value==null||value.trim().isEmpty()?fallback:value.trim();
    }
    @Override protected JSONObject reviewInfo() throws JSONException {
        Intent i=getIntent();
        String type=extra("forced_type","支出");
        String source=extra("source","快捷记账");
        JSONObject o=new JSONObject().put("source",source)
            .put("type",type).put("account",extra("forced_account","微信"))
            .put("category",extra("forced_category","收入".equals(type)?"工资":"其他"))
            .put("sub",extra("sub","")).put("note",extra("forced_note",""))
            .put("merchant",extra("merchant","")).put("sample",i.getBooleanExtra("sample",false))
            .put("id",Math.max(0,i.getLongExtra("entry_id",0)))
            .put("time",i.getLongExtra("forced_time",System.currentTimeMillis()));
        long amount=Math.round(i.getDoubleExtra("forced_amount",0)*100);
        if(amount>0)o.put("cents",amount);
        return o;
    }
}
