package nl.rpg86x.codexmeter.tests;
import android.app.*;
import android.content.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.util.Base64;
import java.nio.charset.StandardCharsets;
import nl.rpg86x.codexmeter.SyncClient;

public class MeterTest extends Instrumentation {
    private boolean inspect;
    private boolean reload;
    private Activity activity;
    private TextView find(View v,String text){
        if(v instanceof TextView&&text.equals(((TextView)v).getText().toString()))return (TextView)v;
        if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++){TextView found=find(((ViewGroup)v).getChildAt(i),text);if(found!=null)return found;}return null;
    }
    private EditText input(View v){if(v instanceof EditText)return (EditText)v;if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++){EditText found=input(((ViewGroup)v).getChildAt(i));if(found!=null)return found;}return null;}
    private void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    private void click(String text){runOnMainSync(()->{TextView v=find(activity.getWindow().getDecorView(),text);check(v!=null,"Missing button: "+text);check(v.isEnabled(),"Disabled button: "+text);v.performClick();});waitForIdleSync();}
    private void expect(String text){
        long end=SystemClock.elapsedRealtime()+10000;boolean[] found={false};
        do{runOnMainSync(()->found[0]=find(activity.getWindow().getDecorView(),text)!=null);if(found[0])return;SystemClock.sleep(200);}while(SystemClock.elapsedRealtime()<end);
        throw new AssertionError("Missing text: "+text);
    }
    private void note(String text){Bundle b=new Bundle();b.putString("stream",text+"\n");sendStatus(0,b);}
    @Override public void onCreate(Bundle b){super.onCreate(b);inspect=b!=null&&"inspect".equals(b.getString("mode"));reload=b!=null&&"reload".equals(b.getString("mode"));start();}
    @Override public void onStart(){Bundle result=new Bundle();try{
        Context context=getTargetContext();
        if(inspect){
            Class<?> store=context.getClassLoader().loadClass("nl.rpg86x.codexmeter.ConnectionStore");
            java.lang.reflect.Method load=store.getDeclaredMethod("load",Context.class);load.setAccessible(true);
            JSONObject saved=(JSONObject)load.invoke(null,context);byte[] fixture=new byte[32];java.util.Arrays.fill(fixture,(byte)7);
            boolean match=saved!=null&&"127.0.0.1".equals(saved.optString("host"))&&saved.optInt("port")==43127&&Base64.getUrlEncoder().withoutPadding().encodeToString(fixture).equals(saved.optString("key"));
            result.putString("stream","Stored pairing matches synthetic loopback fixture: "+match+"\n");finish(Activity.RESULT_OK,result);return;
        }
        if(reload){
            activity=startActivitySync(new Intent().setClassName(context,"nl.rpg86x.codexmeter.MainActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));waitForIdleSync();
            try{expect("83% left");}catch(AssertionError e){
                final StringBuilder output=new StringBuilder();runOnMainSync(()->describe(activity.getWindow().getDecorView(),output));note(output.toString());throw e;
            }
            result.putString("stream","PASS: Stored connection reload and English preference\n");finish(Activity.RESULT_OK,result);return;
        }
        check(context.getSharedPreferences("connection",0).getString("sealed",null)==null,"Existing pairing found; refusing to overwrite");
        byte[] key=new byte[32];java.util.Arrays.fill(key,(byte)7);
        JSONObject config=new JSONObject().put("host","127.0.0.1").put("port",43127).put("key",Base64.getUrlEncoder().withoutPadding().encodeToString(key));
        String code="CM1."+Base64.getUrlEncoder().withoutPadding().encodeToString(config.toString().getBytes(StandardCharsets.UTF_8));
        JSONObject read=SyncClient.read(SyncClient.parseCode(code));
        check(read.getJSONObject("data").getJSONObject("rateLimits").getJSONObject("primary").getInt("usedPercent")==17,"Incorrect snapshot");
        note("PASS: Android/Node Sync interoperability using synthetic data");
        activity=startActivitySync(new Intent().setClassName(context,"nl.rpg86x.codexmeter.MainActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));waitForIdleSync();SystemClock.sleep(1000);
        getUiAutomation().executeShellCommand("input keyevent KEYCODE_WAKEUP").close();
        runOnMainSync(()->input(activity.getWindow().getDecorView()).setText(code));click("Koppelen");SystemClock.sleep(2000);waitForIdleSync();
        expect("83% over");expect("72% over");expect("Verbruik onbekend");expect("Luna Reserve · 5 uur");expect("Extra credittegoed: 12,5");
        String sealed=context.getSharedPreferences("connection",0).getString("sealed",null);check(sealed!=null&&!sealed.contains(config.getString("key")),"Connection was not stored in sealed form");
        note("PASS: Pairing, quotas, Luna unknown usage, credits and sealed storage");
        click("EN");expect("83% left");expect("Extra credit balance: 12.5");expect("Usage unknown");
        click("Refresh now");SystemClock.sleep(1500);expect("83% left");
        note("PASS: English UI and manual refresh");
        runOnMainSync(()->activity.finish());waitForIdleSync();
        activity=startActivitySync(new Intent().setClassName(context,"nl.rpg86x.codexmeter.MainActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));waitForIdleSync();expect("83% left");
        click("Windows PC connection");click("Forget connection");
        check(context.getSharedPreferences("connection",0).getString("sealed",null)==null,"Forget did not clear storage");
        expect("Not paired");click("NL");
        note("PASS: Saved connection reload, language persistence and forget");
        result.putString("stream","All Codex Meter device checks passed\n");finish(Activity.RESULT_OK,result);
    }catch(Throwable e){result.putString("stream","FAIL: "+e+"\n");finish(Activity.RESULT_CANCELED,result);}}
    private void describe(View v,StringBuilder out){if(v instanceof TextView&&!(v instanceof EditText))out.append(((TextView)v).getText()).append("\n");if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++)describe(((ViewGroup)v).getChildAt(i),out);}
}
