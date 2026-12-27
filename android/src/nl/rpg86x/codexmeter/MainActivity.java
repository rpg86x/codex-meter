package nl.rpg86x.codexmeter;

import android.app.Activity;
import android.content.*;
import android.graphics.Color;
import android.os.*;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.text.*;
import java.util.*;
import java.util.concurrent.*;

public class MainActivity extends Activity {
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private LinearLayout root,cards,pairPanel;
    private TextView status,updated,balance;
    private EditText code;
    private Button pair,refresh;
    private JSONObject config,state;
    private String language,error;
    private boolean visible,busy;
    private int generation;
    private final java.util.List<TextView> resetViews=new ArrayList<>();
    private String t(String nl,String en){return "en".equals(language)?en:nl;}
    private Locale locale(){return "en".equals(language)?Locale.UK:Locale.forLanguageTag("nl-NL");}
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private TextView label(String text,int size,LinearLayout parent){
        TextView v=new TextView(this);v.setText(text);v.setTextSize(size);v.setTextColor(Color.rgb(226,239,234));v.setPadding(0,dp(8),0,dp(8));parent.addView(v);return v;
    }
    private Button button(String text,LinearLayout parent,View.OnClickListener action){Button b=new Button(this);b.setText(text);b.setOnClickListener(action);parent.addView(b);return b;}
    @Override public void onCreate(Bundle b){
        super.onCreate(b);getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        language=getPreferences(0).getString("language","nl");
        try{config=ConnectionStore.load(this);}catch(Exception e){error="storage";}
        build();
    }
    private void build(){
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);
        root=new LinearLayout(this);root.setOrientation(1);root.setPadding(dp(20),dp(20),dp(20),dp(32));root.setBackgroundColor(Color.rgb(15,29,26));scroll.addView(root);setContentView(scroll);
        LinearLayout languages=new LinearLayout(this);root.addView(languages);
        for(String lang:new String[]{"nl","en"}){Button b=button(lang.toUpperCase(Locale.ROOT),languages,v->{language=lang;getPreferences(0).edit().putString("language",lang).apply();build();});b.setEnabled(!lang.equals(language));}
        label("Codex Meter Sync",30,root);label(t("Jouw ruimte om te bouwen","Your room to build"),17,root);
        status=label("",16,root);updated=label("",13,root);
        refresh=button(t("Nu vernieuwen","Refresh now"),root,v->fetch(null));
        balance=label("",22,root);cards=new LinearLayout(this);cards.setOrientation(1);root.addView(cards);
        label(t("Abonnementsruimte is een percentage, geen vast aantal berichten of geldbedrag. Extra credits staan los van je abonnement.","Plan allowance is a percentage, not a fixed message count or monetary amount. Extra credits are separate."),14,root);
        button(t("Koppeling met Windows-pc","Windows PC connection"),root,v->pairPanel.setVisibility(pairPanel.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE));
        pairPanel=new LinearLayout(this);pairPanel.setOrientation(1);root.addView(pairPanel);pairPanel.setVisibility(config==null?View.VISIBLE:View.GONE);
        label(t("Open Codex Meter op je pc → Codex Meter Sync → Delen vanaf deze pc. Kopieer de koppelcode en plak hem hieronder. Beide apparaten moeten hetzelfde netwerk of een bestaand VPN kunnen bereiken. De pc en Codex Meter moeten aan blijven.","On your PC open Codex Meter → Codex Meter Sync → Share from this PC. Copy the pairing code and paste it below. Both devices must be reachable over the same network or existing VPN. Keep the PC and Codex Meter running."),15,pairPanel);
        code=new EditText(this);code.setTextColor(Color.WHITE);code.setSingleLine(true);code.setHint("CM1.…");code.setHintTextColor(Color.LTGRAY);
        code.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);code.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);code.setSaveEnabled(false);pairPanel.addView(code);
        pair=button(t("Koppelen","Pair"),pairPanel,v->{try{fetch(SyncClient.parseCode(code.getText().toString()));}catch(Exception e){error="invalid";render();}});
        button(t("Verbinding vergeten","Forget connection"),pairPanel,v->{generation++;try{ConnectionStore.clear(this);config=null;state=null;code.setText("");error=null;}catch(Exception e){error="storage";}render();});
        label(t("De Android-app ontvangt alleen verbruiksgegevens via de bestaande versleutelde Sync-verbinding. Geen Codex-aanmelding op je telefoon nodig. Vernieuwt elke 30 seconden zolang deze app zichtbaar is.","The Android app receives usage snapshots over the existing encrypted Sync connection. No Codex sign-in on your phone is needed. Refreshes every 30 seconds while this app is visible."),13,pairPanel);
        label(t("Persoonlijk project · geen officiële OpenAI-app","Personal project · not an official OpenAI app"),12,root);render();
    }
    private void fetch(JSONObject candidate){
        if(busy || (candidate==null && config==null))return;
        busy=true;render();int token=generation;JSONObject connection=candidate==null?config:candidate;
        worker.execute(()->{
            JSONObject response=null;String problem=null;
            try{response=SyncClient.read(connection);}catch(Exception e){problem="network";}
            final JSONObject result=response;final String failure=problem;
            ui.post(()->{
                busy=false;if(isDestroyed())return;if(token!=generation){render();return;}
                error=failure;
                if(result!=null){
                    if(candidate!=null){try{ConnectionStore.save(this,candidate);config=candidate;generation++;state=result;code.setText("");pairPanel.setVisibility(View.GONE);}catch(Exception e){error="storage";}}
                    else state=result;
                }
                render();
            });
        });
    }
    private String num(double n){return NumberFormat.getNumberInstance(locale()).format(n);}
    private String duration(double minutes){if(minutes==10080)return t("Week","Week");if(minutes>=1440)return num(minutes/1440)+t(" dagen"," days");if(minutes>=60)return num(minutes/60)+t(" uur"," hours");return num(minutes)+t(" minuten"," minutes");}
    private void render(){
        if(status==null)return;
        pair.setEnabled(!busy);refresh.setEnabled(!busy&&config!=null);
        String message=config==null?t("Nog niet gekoppeld","Not paired"):busy?t("Vernieuwen…","Refreshing…"):t("Verbonden met Windows-pc","Connected to Windows PC");
        if(error!=null)message="invalid".equals(error)?t("Ongeldige koppelcode. Plak de volledige CM1-code.","Invalid pairing code. Paste the complete CM1 code."):
            "storage".equals(error)?t("Koppeling kon niet veilig worden opgeslagen of geopend. Koppel opnieuw.","Could not securely save or load the connection. Please pair again."):
            t("Geen verbinding. Controleer pc, Sync, netwerk, firewall en de klok op beide apparaten. Laatste meting blijft zichtbaar.","Cannot connect. Check the PC, Sync, network, firewall and both device clocks. The last reading remains visible.");
        else if(state!=null&&!state.isNull("error"))message=t("Bron meldt een fout; laatste gegevens kunnen verouderd zijn.","Source reports an error; readings may be out of date.");
        status.setText(message);cards.removeAllViews();resetViews.clear();balance.setText(t("Extra credittegoed: —","Extra credit balance: —"));
        JSONObject data=state==null?null:state.optJSONObject("data");
        if(data==null){label(t("Nog geen verbruiksgegevens.","No usage data yet."),18,cards);tickLabels();return;}
        JSONObject all=data.optJSONObject("rateLimitsByLimitId");JSONObject main=all==null?null:all.optJSONObject("codex");if(main==null)main=data.optJSONObject("rateLimits");
        if(main!=null){JSONObject credits=main.optJSONObject("credits");String credit="—";if(credits!=null){if(credits.optBoolean("unlimited"))credit="∞";else if(!credits.isNull("balance")){Object raw=credits.opt("balance");try{credit=num(Double.parseDouble(raw.toString()));}catch(Exception e){credit=String.valueOf(raw);}}}balance.setText(t("Extra credittegoed: ","Extra credit balance: ")+credit);}
        if(all!=null&&all.length()>0){List<String> ids=new ArrayList<>();for(Iterator<String> it=all.keys();it.hasNext();)ids.add(it.next());Collections.sort(ids);if(ids.remove("codex"))ids.add(0,"codex");for(String id:ids)bucket(id,all.optJSONObject(id));}
        else bucket("codex",main);
        if(cards.getChildCount()==0)label(t("Geen limieten beschikbaar.","No limits available."),18,cards);tickLabels();
    }
    private void bucket(String id,JSONObject bucket){
        if(bucket==null)return;
        boolean reserve=(id.equals("base_model_inference")||"gpt-reserve".equals(bucket.optString("limitName")))&&(bucket.isNull("normalModelSlug")||bucket.optString("normalModelSlug").contains("luna"));
        for(String name:new String[]{"primary","secondary"}){
            JSONObject quota=bucket.optJSONObject(name);if(quota==null)continue;
            LinearLayout card=new LinearLayout(this);card.setOrientation(1);card.setPadding(dp(14),dp(8),dp(14),dp(12));card.setBackgroundColor(Color.rgb(27,46,40));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(12);cards.addView(card,lp);
            label((reserve?"Luna Reserve":id.equals("codex")?"Codex":bucket.optString("limitName",id))+" · "+duration(quota.optDouble("windowDurationMins",0)),18,card);
            Object raw=quota.opt("usedPercent");boolean known=raw instanceof Number&&Double.isFinite(((Number)raw).doubleValue());double used=known?((Number)raw).doubleValue():0;double left=Math.max(0,Math.min(100,100-used));
            label(known?num(Math.round(left))+t("% over","% left"):t("Verbruik onbekend","Usage unknown"),28,card);
            ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(100);bar.setProgress(known?(int)Math.round(left):0);card.addView(bar);
            label(known?num(used)+t("% verbruikt","% used"):"—",14,card);
            TextView reset=label("",14,card);reset.setTag(quota.optLong("resetsAt",0));resetViews.add(reset);
            if(reserve)label(t("Afzonderlijke gebruiksruimte voor Luna.","Separate Luna allowance."),13,card);
        }
    }
    private void tickLabels(){
        long at=state==null?0:state.optLong("updated",0),now=System.currentTimeMillis();
        updated.setText(at==0?t("Nog geen meting","No reading yet"):t("Laatste meting: ","Last updated: ")+DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.MEDIUM,locale()).format(new Date(at))+(now-at>65000?t(" · verouderd"," · out of date"):""));
        for(TextView view:resetViews){long reset=(Long)view.getTag();if(reset<=0){view.setText(t("Resetmoment onbekend","Reset time unknown"));continue;}
            long seconds=Math.max(0,(reset*1000-now+999)/1000);String countdown=(seconds/86400>0?seconds/86400+"d ":"")+String.format(Locale.ROOT,"%02d:%02d:%02d",seconds/3600%24,seconds/60%60,seconds%60);
            view.setText(t("Reset: ","Resets: ")+DateFormat.getDateTimeInstance(DateFormat.MEDIUM,DateFormat.SHORT,locale()).format(new Date(reset*1000))+"\n"+(seconds>0?t("Nog ","Remaining: ")+countdown:t("Resetmoment bereikt · nieuwe meting afwachten","Reset time reached · waiting for a new reading")));
        }
    }
    private final Runnable tick=new Runnable(){public void run(){if(!visible)return;tickLabels();ui.postDelayed(this,1000);}};
    private final Runnable poll=new Runnable(){public void run(){if(!visible)return;fetch(null);ui.postDelayed(this,30000);}};
    @Override public void onStart(){super.onStart();visible=true;ui.post(tick);ui.post(poll);}
    @Override public void onStop(){visible=false;ui.removeCallbacks(tick);ui.removeCallbacks(poll);super.onStop();}
    @Override public void onDestroy(){generation++;worker.shutdownNow();super.onDestroy();}
}
