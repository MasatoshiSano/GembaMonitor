package jp.skydive.signaltower;

import android.app.*;
import android.os.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.hardware.Camera;
import android.view.*;
import android.widget.*;
import java.net.*;
import java.util.*;

public class MainActivity extends Activity {
    Store store;
    Camera camera;
    TextureView preview;
    Overlay overlay;
    FrameLayout image;
    TextView status, guidance, monitorEmpty, wizardHeading, wizardInstruction, wizardDetail, notificationTitle, notificationResult, url;
    Button monitorButton, homeNav, setupNav, notificationNav, wizardPrimary, wizardBack, wizardSecondary, wizardTertiary, voiceButton, voiceRepeat, notificationChoose;
    LinearLayout setupPanel, monitorPanel, notificationPanel, machineCards, wizardActions;
    int page=0, wizardStage=0, wizardLamp=0;
    static final int SETUP_HOME=0, AREA=1, REGION=2, COLOR=3, ON=4, OFF=5, DONE=6;
    String lastCardKey="", lastSpoken="";
    android.speech.tts.TextToSpeech voice;
    boolean voiceReady, voiceAvailable=true, voiceEnabled=true;
    private int voiceSequence;
    private volatile String activeUtterance="";
    private static final int INK=0xff253341, MUTED=0xff5b6b7b, TEAL=0xff087b72, BG=0xffedf2f6;
    Spinner machines;
    volatile boolean monitoring;
    volatile int generation;
    final java.util.concurrent.ExecutorService analyzer=java.util.concurrent.Executors.newSingleThreadExecutor();
    final java.util.concurrent.atomic.AtomicBoolean analyzing=new java.util.concurrent.atomic.AtomicBoolean();
    byte[] latest;
    int frameWidth,frameHeight,orientation;
    long lastFrame, lastHeartbeat;
    int drawMode=-2;
    Store.Machine selected;
    BrowserServer server;
    final Handler handler=new Handler();
    final Mailer mailer=new Mailer();
    boolean foreground;
    final Runnable tick=new Runnable(){public void run(){
        if(!foreground)return;
        refresh();
        if(monitoring && SystemClock.elapsedRealtime()-lastFrame>2000) stopMonitoring();
        handler.postDelayed(this,500);
    }};
    @Override public void onCreate(Bundle state){
        super.onCreate(state);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        store=new Store(this);store.recoverInterrupted();build();server=new BrowserServer(this,store);server.start();initVoice();
    }
    private int dp(int x){return (int)(getResources().getDisplayMetrics().density*x+.5f);}
    private void build(){
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(BG);setContentView(root);
        LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);header.setBackgroundColor(0xff183447);
        header.setPadding(dp(5),dp(2),dp(5),dp(2));root.addView(header,new LinearLayout.LayoutParams(-1,dp(47)));
        homeNav=nav(header,"監視",()->openPage(0));
        setupNav=nav(header,"設備設定",()->openPage(1));
        nav(header,"履歴",this::showHistory);
        notificationNav=nav(header,"通知",()->openPage(2));
        status=text("カメラ準備中",12,0xffe2eff7,true);status.setGravity(Gravity.CENTER);
        header.addView(status,new LinearLayout.LayoutParams(0,-1,1.4f));
        monitorButton=action("監視開始",TEAL,Color.WHITE,()->{if(monitoring)stopMonitoring();else startMonitoring();});
        header.addView(monitorButton,new LinearLayout.LayoutParams(dp(90),dp(40)));

        LinearLayout body=new LinearLayout(this);root.addView(body,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout cameraColumn=new LinearLayout(this);cameraColumn.setOrientation(1);cameraColumn.setBackgroundColor(0xff14242e);
        body.addView(cameraColumn,new LinearLayout.LayoutParams(0,-1,1.75f));
        image=new FrameLayout(this);image.setBackgroundColor(Color.BLACK);cameraColumn.addView(image,new LinearLayout.LayoutParams(-1,0,1));
        preview=new TextureView(this);image.addView(preview,new FrameLayout.LayoutParams(-1,-1));
        overlay=new Overlay();image.addView(overlay,new FrameLayout.LayoutParams(-1,-1));
        preview.setSurfaceTextureListener(new TextureView.SurfaceTextureListener(){
            public void onSurfaceTextureAvailable(SurfaceTexture texture,int w,int h){openCamera();}
            public void onSurfaceTextureSizeChanged(SurfaceTexture texture,int w,int h){fitPreview();}
            public boolean onSurfaceTextureDestroyed(SurfaceTexture texture){closeCamera();return true;}
            public void onSurfaceTextureUpdated(SurfaceTexture texture){}
        });
        guidance=text("設備を登録して監視を始めましょう。",12,0xffe7f0f5,true);
        guidance.setGravity(Gravity.CENTER_VERTICAL);guidance.setPadding(dp(8),0,dp(8),0);
        cameraColumn.addView(guidance,new LinearLayout.LayoutParams(-1,dp(33)));

        FrameLayout pages=new FrameLayout(this);pages.setBackgroundColor(Color.WHITE);body.addView(pages,new LinearLayout.LayoutParams(0,-1,1.1f));
        monitorPanel=scrollPage(pages);
        TextView monitorTitle=text("設備の状態",16,INK,true);monitorPanel.addView(monitorTitle);
        monitorEmpty=text("",13,MUTED,false);monitorEmpty.setPadding(0,dp(6),0,dp(8));monitorPanel.addView(monitorEmpty);
        machineCards=new LinearLayout(this);machineCards.setOrientation(1);monitorPanel.addView(machineCards);
        addAction(monitorPanel,action("＋ 設備を登録",TEAL,Color.WHITE,()->{openPage(1);configureMachine(null);}));
        url=text("",11,MUTED,false);url.setTextIsSelectable(true);monitorPanel.addView(url);

        setupPanel=scrollPage(pages);
        LinearLayout voiceRow=new LinearLayout(this);voiceRow.setGravity(Gravity.CENTER_VERTICAL);setupPanel.addView(voiceRow,new LinearLayout.LayoutParams(-1,dp(38)));
        wizardHeading=text("設備設定",16,INK,true);voiceRow.addView(wizardHeading,new LinearLayout.LayoutParams(0,-2,1));
        voiceButton=action("音声 ON",BG,INK,this::toggleVoice);voiceRow.addView(voiceButton,new LinearLayout.LayoutParams(dp(79),dp(34)));
        voiceRepeat=action("再生",BG,INK,()->{lastSpoken="";updateWizard(true);});
        LinearLayout.LayoutParams repeatLayout=new LinearLayout.LayoutParams(dp(48),dp(34));repeatLayout.leftMargin=dp(4);voiceRow.addView(voiceRepeat,repeatLayout);
        machines=new Spinner(this);machines.setContentDescription("設備を選択");
        setupPanel.addView(machines,new LinearLayout.LayoutParams(-1,dp(40)));
        machines.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?> p,View v,int pos,long id){
                Store.Machine next=pos<store.machines.size()?store.machines.get(pos):null;
                if(next!=selected){selected=next;drawMode=-2;wizardStage=SETUP_HOME;updateWizard(true);}
                refresh();
            }
            public void onNothingSelected(AdapterView<?> p){}
        });
        wizardInstruction=text("",17,INK,true);wizardInstruction.setPadding(0,dp(4),0,dp(3));setupPanel.addView(wizardInstruction);
        wizardDetail=text("",12,MUTED,false);wizardDetail.setPadding(0,0,0,dp(6));setupPanel.addView(wizardDetail);
        wizardPrimary=action("",TEAL,Color.WHITE,this::wizardPrimaryAction);addAction(setupPanel,wizardPrimary);
        wizardActions=new LinearLayout(this);wizardActions.setOrientation(1);setupPanel.addView(wizardActions);
        wizardSecondary=action("",BG,INK,this::wizardSecondaryAction);
        wizardTertiary=action("",BG,INK,this::wizardTertiaryAction);
        LinearLayout minorActions=new LinearLayout(this);wizardActions.addView(minorActions,new LinearLayout.LayoutParams(-1,dp(44)));
        minorActions.addView(wizardSecondary,new LinearLayout.LayoutParams(0,-1,1));
        LinearLayout.LayoutParams minor=new LinearLayout.LayoutParams(0,-1,1);minor.leftMargin=dp(4);minorActions.addView(wizardTertiary,minor);
        wizardBack=action("戻る",BG,MUTED,this::wizardBackAction);addAction(wizardActions,wizardBack);

        notificationPanel=scrollPage(pages);
        notificationTitle=text("メール通知",16,INK,true);notificationPanel.addView(notificationTitle);
        notificationChoose=action("設備を選択",BG,INK,this::chooseNotificationMachine);addAction(notificationPanel,notificationChoose);
        addAction(notificationPanel,action("通知条件・文面を設定",TEAL,Color.WHITE,this::rules));
        addAction(notificationPanel,action("Gmail 接続・送信設定",BG,INK,this::smtp));
        notificationResult=text("",12,MUTED,false);notificationPanel.addView(notificationResult);

        populate();
        openPage(0);
    }
    private Button nav(LinearLayout bar,String label,Runnable run){
        Button item=action(label,0xff284653,Color.WHITE,run);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(39),1);
        lp.rightMargin=dp(3);bar.addView(item,lp);return item;
    }
    private void chooseNotificationMachine(){
        String[] names=new String[store.machines.size()];
        if(names.length==0){toast("最初に設備を登録してください");return;}
        for(int i=0;i<names.length;i++)names[i]=store.machines.get(i).name;
        new AlertDialog.Builder(this).setTitle("通知する設備").setItems(names,(d,i)->{selected=store.machines.get(i);machines.setSelection(i);refresh();}).show();
    }
    private TextView text(String title,int size,int color,boolean bold){
        TextView value=new TextView(this);value.setText(title);value.setTextSize(size);value.setTextColor(color);
        if(bold)value.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        return value;
    }
    private android.graphics.drawable.GradientDrawable buttonBackground(int fill){
        android.graphics.drawable.GradientDrawable shape=new android.graphics.drawable.GradientDrawable();
        shape.setColor(fill);shape.setCornerRadius(dp(6));return shape;
    }
    private Button action(String title,int fill,int font,Runnable click){
        Button button=new Button(this);button.setText(title);button.setAllCaps(false);button.setTextSize(13);
        button.setTextColor(font);button.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        button.setMinHeight(0);button.setMinimumHeight(0);button.setMinWidth(0);button.setMinimumWidth(0);
        button.setPadding(dp(6),0,dp(6),0);button.setBackground(buttonBackground(fill));
        button.setOnClickListener(v->click.run());return button;
    }
    private void addAction(LinearLayout parent,Button button){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(40));lp.bottomMargin=dp(5);
        parent.addView(button,lp);
    }
    private LinearLayout scrollPage(FrameLayout pages){
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);pages.addView(scroll,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);content.setPadding(dp(8),dp(4),dp(8),dp(8));scroll.addView(content);
        return content;
    }
    private void section(LinearLayout parent,String title){
        TextView heading=text(title,13,INK,true);heading.setPadding(0,dp(8),0,dp(4));parent.addView(heading,new LinearLayout.LayoutParams(-1,-2));
    }
    private void pair(LinearLayout parent,String a,Runnable runA,String b,Runnable runB){
        LinearLayout row=new LinearLayout(this);LinearLayout.LayoutParams rowLayout=new LinearLayout.LayoutParams(-1,dp(40));rowLayout.bottomMargin=dp(5);parent.addView(row,rowLayout);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,1);lp.rightMargin=dp(4);
        row.addView(action(a,BG,INK,runA),lp);row.addView(action(b,BG,INK,runB),new LinearLayout.LayoutParams(0,-1,1));
    }
    private void openPage(int next){
        if(page==1&&next!=1&&drawMode!=-2)drawMode=-2;
        page=next;
        ((View)monitorPanel.getParent()).setVisibility(page==0?View.VISIBLE:View.GONE);
        ((View)setupPanel.getParent()).setVisibility(page==1?View.VISIBLE:View.GONE);
        ((View)notificationPanel.getParent()).setVisibility(page==2?View.VISIBLE:View.GONE);
        homeNav.setBackground(buttonBackground(page==0?TEAL:0xff284653));
        setupNav.setBackground(buttonBackground(page==1?TEAL:0xff284653));
        notificationNav.setBackground(buttonBackground(page==2?TEAL:0xff284653));
        if(page==1){if(wizardStage==AREA)drawMode=-1;else if(wizardStage==REGION)drawMode=wizardLamp;updateWizard(true);}
        else if(voiceReady)voice.stop();
        refresh();
    }
    private int missingRegion(Store.Machine machine){for(int i=0;i<machine.lampCount();i++)if(machine.lamps[i].isEmpty())return i;return -1;}
    private int missingReference(Store.Machine machine,boolean on){for(int i=0;i<machine.lampCount();i++)if((on?machine.on[i]:machine.off[i]).isEmpty())return i;return -1;}
    private boolean ready(Store.Machine machine){return !machine.area.isEmpty()&&missingRegion(machine)<0&&missingReference(machine,false)<0&&missingReference(machine,true)<0;}
    private void startWizard(){
        if(selected==null){configureMachine(null);return;}
        stopMonitoring();openPage(1);
        if(selected.area.isEmpty())setStage(AREA);
        else if(missingRegion(selected)>=0){wizardLamp=missingRegion(selected);setStage(REGION);}
        else if(missingReference(selected,true)>=0)setStage(COLOR);
        else if(missingReference(selected,false)>=0)setStage(OFF);
        else setStage(DONE);
    }
    private void setStage(int stage){
        wizardStage=stage;drawMode=stage==AREA?-1:stage==REGION?wizardLamp:-2;
        updateWizard(true);refresh();
    }
    private void updateWizard(boolean speak){
        if(wizardHeading==null||wizardPrimary==null)return;
        String stage="",instruction="",detail="",primary="",secondary="",tertiary="",back="";
        if(selected==null&&wizardStage!=SETUP_HOME)wizardStage=SETUP_HOME;
        switch(wizardStage){
            case AREA:
                stage="1 / 4　設備の範囲";instruction="まず、設備全体を囲んでください。";detail="画面の設備を左上から右下へ指でなぞります。";
                primary="枠を描き直す";back="設定一覧へ";break;
            case REGION:
                stage="2 / 4　"+(wizardLamp+1)+"灯目 / "+selected.lampCount()+"灯";
                instruction="次に、"+(wizardLamp+1)+"段目の光る部分を囲んでください。";
                detail="光るレンズの中央だけを指で囲みます。描くと次の段へ進みます。";
                primary="この段を描き直す";back=wizardLamp==0?"設備枠へ戻る":"前の段へ戻る";break;
            case COLOR:
                stage="3 / 4　点灯色";instruction="次に、灯を点灯してください。";
                detail="全て点灯したら、実際の色を確認して登録します。";
                primary="点灯したので色を確認";secondary="個別に色・校正を設定";tertiary="あとでまとめて校正";back="前の段へ戻る";break;
            case ON:
                stage="3 / 4　点灯見本";instruction="点灯した状態を登録しましょう。";detail="現在の点灯画像を基準として保存します。";
                primary="全灯点灯・登録";secondary="1灯ずつ点灯を登録";tertiary="あとでまとめて校正";back="色の確認へ戻る";break;
            case OFF:
                stage="4 / 4　消灯見本";instruction="最後に、灯を消灯してください。";detail="現在の消灯画像を基準として保存します。";
                primary="全灯消灯・登録";secondary="1灯ずつ消灯を登録";tertiary="あとでまとめて校正";back="点灯見本へ戻る";break;
            case DONE:
                stage="設定結果";instruction=ready(selected)?"設備の設定ができました。":"設備の範囲が登録できました。";
                detail=ready(selected)?"次の設備を登録するか、監視を始めましょう。":"監視の前に点灯と消灯の見本を登録してください。";
                primary="次の設備を登録";secondary=ready(selected)?"監視する":"校正を続ける";tertiary="全設備をまとめて校正";back="設備設定へ戻る";break;
            default:
                stage="設備設定";instruction=selected==null?"まず、設備を登録してください。":selected.name+" を設定できます。";
                detail=selected==null?"設備名と灯数を入力して、案内に沿って進めましょう。":(ready(selected)?"設定済みです。":"設定の続きから始められます。");
                primary=selected==null?"設備を登録":ready(selected)?"次の設備を登録":"設定を続ける";
                secondary=selected==null?"":"全設備をまとめて校正";tertiary=selected==null?"":"設備の詳細・変更";break;
        }
        wizardHeading.setText(stage);wizardInstruction.setText(instruction);wizardDetail.setText(detail);
        machines.setVisibility(wizardStage==SETUP_HOME?View.VISIBLE:View.GONE);
        setWizardButton(wizardPrimary,primary);setWizardButton(wizardSecondary,secondary);setWizardButton(wizardTertiary,tertiary);setWizardButton(wizardBack,back);
        if(wizardSecondary.getParent()!=wizardActions)((View)wizardSecondary.getParent()).setVisibility(secondary.isEmpty()&&tertiary.isEmpty()?View.GONE:View.VISIBLE);
        voiceButton.setText(!voiceAvailable?"音声なし":voiceEnabled?"音声 ON":"音声 OFF");
        voiceRepeat.setEnabled(voiceEnabled&&voiceReady);
        voiceRepeat.setAlpha(voiceEnabled&&voiceReady?1f:.45f);
        if(speak&&page==1)speakInstruction(instruction+" "+detail);
    }
    private void setWizardButton(Button button,String label){button.setText(label);button.setVisibility(label.isEmpty()?View.GONE:View.VISIBLE);}
    private void wizardPrimaryAction(){
        switch(wizardStage){
            case AREA:drawMode=-1;refresh();break;
            case REGION:drawMode=wizardLamp;refresh();break;
            case COLOR:wizardColorDialog();break;
            case ON:bulkCalibration(true,false,()->setStage(OFF));break;
            case OFF:bulkCalibration(false,false,()->setStage(DONE));break;
            case DONE:configureMachine(null);break;
            default:if(selected==null||ready(selected))configureMachine(null);else startWizard();
        }
    }
    private void wizardSecondaryAction(){
        switch(wizardStage){
            case COLOR:setStage(ON);individualWizardCalibration(true);break;
            case ON:individualWizardCalibration(true);break;
            case OFF:individualWizardCalibration(false);break;
            case DONE:if(ready(selected))startMonitoring();else startWizard();break;
            default:allCalibrationDialog();
        }
    }
    private void wizardTertiaryAction(){
        if(wizardStage==COLOR||wizardStage==ON||wizardStage==OFF)setStage(DONE);
        else if(wizardStage==DONE)allCalibrationDialog();
        else editEquipmentMenu();
    }
    private void wizardBackAction(){
        switch(wizardStage){
            case REGION:if(wizardLamp>0){wizardLamp--;setStage(REGION);}else setStage(AREA);break;
            case COLOR:wizardLamp=selected.lampCount()-1;setStage(REGION);break;
            case ON:setStage(COLOR);break;
            case OFF:setStage(ON);break;
            default:setStage(SETUP_HOME);
        }
    }
    private void afterDraw(){
        if(page==1&&wizardStage==AREA){wizardLamp=0;setStage(REGION);}
        else if(page==1&&wizardStage==REGION){if(wizardLamp+1<selected.lampCount()){wizardLamp++;setStage(REGION);}else setStage(COLOR);}
        else{drawMode=-2;refresh();}
    }
    private void allCalibrationDialog(){
        if(store.machines.isEmpty()){toast("先に設備と発光面を登録してください");return;}
        new AlertDialog.Builder(this).setTitle("全設備をまとめて校正")
            .setMessage("すべての登録済み発光面を、同じカメラ画像から一括登録できます。")
            .setPositiveButton("全灯 点灯", (d,w)->bulkCalibration(true,true,()->setStage(SETUP_HOME)))
            .setNegativeButton("全灯 消灯", (d,w)->bulkCalibration(false,true,()->setStage(SETUP_HOME)))
            .setNeutralButton("取消",null).show();
    }
    private void editEquipmentMenu(){
        if(selected==null){toast("設備を選択してください");return;}
        String[] options={"設備名・灯色を変更","設備範囲・発光面を設定し直す","発光面を個別に修正","点灯色を自動推定","点灯見本を追加","消灯見本を追加","個別の灯を校正","設備を削除"};
        new AlertDialog.Builder(this).setTitle(selected.name).setItems(options,(d,i)->{
            switch(i){
                case 0:configureMachine(selected);break;
                case 1:stopMonitoring();setStage(AREA);break;
                case 2:chooseLampRegion();break;
                case 3:suggestColors();break;
                case 4:bulkCalibration(true,false,null);break;
                case 5:bulkCalibration(false,false,null);break;
                case 6:calibration();break;
                case 7:deleteSelectedMachine();break;
            }
        }).show();
    }
    private void initVoice(){
        voice=new android.speech.tts.TextToSpeech(this,result->handler.post(()->{
            if(voice==null)return;
            voiceAvailable=result==android.speech.tts.TextToSpeech.SUCCESS;
            if(voiceAvailable){
                android.speech.tts.Voice japanese=null;
                Set<android.speech.tts.Voice> installed=voice.getVoices();
                if(installed!=null)for(android.speech.tts.Voice candidate:installed){
                    if(!"ja".equals(candidate.getLocale().getLanguage())||candidate.isNetworkConnectionRequired()||(candidate.getFeatures()!=null&&candidate.getFeatures().contains(android.speech.tts.TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)))continue;
                    if(japanese==null||candidate.getQuality()>japanese.getQuality())japanese=candidate;
                }
                voiceAvailable=japanese!=null&&voice.setVoice(japanese)==android.speech.tts.TextToSpeech.SUCCESS;
                voiceReady=voiceAvailable;
                if(voiceReady){
                    voice.setSpeechRate(.9f);
                    voice.setOnUtteranceProgressListener(new android.speech.tts.UtteranceProgressListener(){
                        @Override public void onStart(String id){ }
                        @Override public void onDone(String id){if(id.equals(activeUtterance))android.util.Log.i("SignalTowerVoice","Guidance playback completed");}
                        @Override public void onError(String id){handler.post(()->{
                            if(!id.equals(activeUtterance)||!foreground||page!=1||!voiceEnabled)return;
                            lastSpoken="";toast("音声案内を再生できません。再生を押すか、画面の案内をご覧ください。");
                        });}
                    });
                }
            }
            if(page==1)updateWizard(true);
        }));
    }
    private void toggleVoice(){
        if(!voiceAvailable){toast("日本語の読み上げ音声が利用できません。画面の案内をご覧ください");return;}
        voiceEnabled=!voiceEnabled;lastSpoken="";
        if(!voiceEnabled&&voiceReady)voice.stop();
        updateWizard(voiceEnabled);
    }
    private void speakInstruction(String instruction){
        if(!voiceEnabled||!voiceReady||instruction.equals(lastSpoken)||!foreground)return;
        lastSpoken=instruction;activeUtterance="wizard-"+(++voiceSequence);
        int result=voice.speak(instruction,android.speech.tts.TextToSpeech.QUEUE_FLUSH,null,activeUtterance);
        if(result==android.speech.tts.TextToSpeech.ERROR){lastSpoken="";toast("読み上げを開始できませんでした。再生するか、画面の案内をご覧ください。");}
    }

    private void populate(){ArrayList<String> names=new ArrayList<>();int index=0;synchronized(store){for(Store.Machine m:store.machines){if(m==selected)index=names.size();names.add(m.name);}}ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,names);machines.setAdapter(adapter);if(!names.isEmpty())machines.setSelection(index);}
    private void deleteSelectedMachine(){
        if(selected==null){toast("設備を選択してください");return;}
        Store.Machine target=selected;
        new AlertDialog.Builder(this).setTitle("設備を削除")
            .setMessage(target.name+" の設定・校正見本・通知ルール・履歴をすべて削除します。")
            .setPositiveButton("削除する",(dialog,which)->{
                stopMonitoring();store.delete(target);drawMode=-2;selected=null;populate();setStage(SETUP_HOME);
            }).setNegativeButton("取消",null).show();
    }
    private void configureMachine(Store.Machine existing){
        stopMonitoring();
        LinearLayout fields=form();
        EditText name=field(fields,"設備名",existing==null?"":existing.name);
        name.setSingleLine();
        TextView countLabel=new TextView(this);countLabel.setText("灯数（段数）");fields.addView(countLabel);
        Spinner count=new Spinner(this);count.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"1","2","3","4","5"}));fields.addView(count);
        count.setSelection(existing==null?2:existing.lampCount()-1);
        count.setEnabled(existing==null);
        boolean colorEditable; synchronized(store){colorEditable=existing==null||(store.history(existing.id,1).isEmpty()&&existing.rules.isEmpty());}
        Spinner[] color=new Spinner[5];
        LinearLayout[] rows=new LinearLayout[5];
        String[] defaults={"赤","黄","緑","青","白"};
        for(int i=0;i<5;i++){
            LinearLayout row=new LinearLayout(this);row.setOrientation(0);rows[i]=row;fields.addView(row);
            TextView title=new TextView(this);title.setText((i+1)+"段目の色");row.addView(title,new LinearLayout.LayoutParams(0,-2,1));
            color[i]=new Spinner(this);color[i].setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,Detector.PALETTE));
            color[i].setSelection(Detector.colorIndex(existing!=null&&i<existing.lampCount()?existing.colors[i]:defaults[i]));
            color[i].setEnabled(colorEditable);row.addView(color[i],new LinearLayout.LayoutParams(0,-2,1));
        }
        if(!colorEditable){TextView note=new TextView(this);note.setText("履歴または通知ルールがある設備では灯数と色を保持します。変更する場合は新しい設備を登録してください。");fields.addView(note);}
        count.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?> parent,View view,int position,long id){for(int i=0;i<5;i++)rows[i].setVisibility(i<=position?View.VISIBLE:View.GONE);}
            public void onNothingSelected(AdapterView<?> parent){}
        });
        ScrollView scroller=new ScrollView(this);scroller.addView(fields);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(existing==null?"設備の灯数と色を設定":"設備設定").setView(scroller).setPositiveButton(existing==null?"枠を描く":"保存",null).setNegativeButton("取消",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String value=name.getText().toString().trim();if(value.isEmpty()){name.setError("設備名を入力してください");return;}
            int n=count.getSelectedItemPosition()+1;
            String[] colors=new String[n];for(int i=0;i<n;i++)colors[i]=(String)color[i].getSelectedItem();stopMonitoring();
            synchronized(store){
                if(existing==null){selected=new Store.Machine(colors);store.machines.add(selected);}
                else{selected=existing;if(colorEditable)System.arraycopy(colors,0,existing.colors,0,n);}
                selected.name=value;store.save();
            }
            populate();dialog.dismiss();if(existing==null){openPage(1);setStage(AREA);}else setStage(SETUP_HOME);
        }));
        dialog.show();
    }
    private void suggestColors(){
        if(selected==null||latest==null){toast("設備・カメラ画像が必要です");return;}
        stopMonitoring();
        Store.Machine target=selected;
        String[] suggestions=new String[target.lampCount()];
        StringBuilder detail=new StringBuilder("点灯している発光面の色を推定します。消灯・判別困難な灯は現在の色を保持します。\n\n");
        boolean recognized=false;
        boolean editable;
        synchronized(store){
            editable=store.history(target.id,1).isEmpty()&&target.rules.isEmpty();
            byte[] frame=latest;
            for(int i=0;i<target.lampCount();i++){
                float[] f=feature(frame,target.lamps[i]);
                String guess=FrameFeatures.suggestColor(f);
                if(f!=null&&Detector.classify(f,target.off[i],target.on[i])==Detector.OFF)guess=null;
                suggestions[i]=guess;
                recognized|=guess!=null;
                detail.append(target.lampLabel(i)).append(" → ").append(guess==null?"判別困難（変更なし）":guess).append('\n');
            }
        }
        if(!editable)detail.append("\n履歴または通知ルールがある設備の色は保持されます。");
        AlertDialog.Builder dialog=new AlertDialog.Builder(this).setTitle(target.name+" / 自動色推定").setMessage(detail.toString());
        if(editable&&recognized){
            dialog.setPositiveButton("推定色を登録",(d,w)->{
                synchronized(store){
                    if(!store.history(target.id,1).isEmpty()||!target.rules.isEmpty()){toast("履歴・通知ルールがあります。色を変更できません");return;}
                    for(int i=0;i<suggestions.length;i++)if(suggestions[i]!=null)target.colors[i]=suggestions[i];
                    store.save();
                }
                refresh();toast("推定色を登録しました");
            }).setNegativeButton("取消",null);
        }else dialog.setPositiveButton("閉じる",null);
        dialog.show();
    }
    private void chooseLampRegion(){
        if(selected==null){toast("設備を選択してください");return;}
        String[] labels=new String[selected.lampCount()];for(int i=0;i<labels.length;i++)labels[i]=selected.lampLabel(i);
        new AlertDialog.Builder(this).setTitle("発光面を指定する灯").setItems(labels,(d,i)->draw(i)).show();
    }
    private void draw(int mode){if(selected==null){toast("設備を追加してください");return;}stopMonitoring();drawMode=mode;refresh();}
    private void calibration(){if(selected==null||latest==null){toast("設備・カメラ画像が必要です");return;}String[] actions=new String[selected.lampCount()*2];for(int i=0;i<actions.length;i++)actions[i]=selected.lampLabel(i/2)+(i%2==0?" 消灯":" 点灯")+"見本";new AlertDialog.Builder(this).setTitle("現在の画像を登録（朝・昼・夜など随時追加）").setItems(actions,(d,n)->{
        stopMonitoring();int i=n/2;float[] f=feature(latest,selected.lamps[i]);if(f==null){toast("先に灯の発光面を指定してください");return;}if(n%2==0)selected.off[i].add(f);else selected.on[i].add(f);store.save();refresh();toast("見本を保存しました");
    }).show();}
    private static final class CalibrationSample {
        Store.Machine machine;int lamp;float[] values;
        CalibrationSample(Store.Machine machine,int lamp,float[] values){this.machine=machine;this.lamp=lamp;this.values=values;}
    }
    private void bulkCalibration(boolean on,boolean all,Runnable after){
        if(latest==null){toast("カメラ画像を確認してください");return;}
        if(!all&&selected==null){toast("設備を選択してください");return;}
        stopMonitoring();byte[] frame=latest;ArrayList<CalibrationSample> samples=new ArrayList<>();int skipped=0;
        synchronized(store){
            for(Store.Machine m:store.machines){
                if(!all&&m!=selected)continue;
                for(int i=0;i<m.lampCount();i++){
                    float[] f=feature(frame,m.lamps[i]);
                    if(f!=null)samples.add(new CalibrationSample(m,i,f));else skipped++;
                }
            }
        }
        if(samples.isEmpty()){toast("先に発光面を囲んでください");return;}
        String type=on?"点灯":"消灯",scope=all?"全設備":selected.name;
        String message=scope+" の "+samples.size()+" 灯を "+type+"見本として登録します。\nすべて "+type+" していることを確認してください。"+(skipped>0?"\n未指定の "+skipped+" 灯は対象外です。":"");
        new AlertDialog.Builder(this).setTitle(type+"見本を登録").setMessage(message).setPositiveButton("登録する",(dialog,which)->{
            synchronized(store){
                for(CalibrationSample sample:samples)(on?sample.machine.on[sample.lamp]:sample.machine.off[sample.lamp]).add(sample.values);
                store.save();
            }
            if(after!=null)after.run();
            refresh();toast(samples.size()+" 灯の見本を保存しました");
        }).setNegativeButton("取消",null).show();
    }
    private void individualWizardCalibration(boolean on){
        Store.Machine target=selected;
        if(target==null||latest==null){toast("設備とカメラ画像を確認してください");return;}
        String[] choices=new String[target.lampCount()];for(int i=0;i<choices.length;i++)choices[i]=target.lampLabel(i)+"　"+((on?target.on[i]:target.off[i]).isEmpty()?"未登録":"登録済み");
        String type=on?"点灯":"消灯";
        new AlertDialog.Builder(this).setTitle(type+"見本を登録する灯を選択").setItems(choices,(dialog,lamp)->{
            float[] values=feature(latest,target.lamps[lamp]);if(values==null){toast("先に発光面を囲んでください");return;}
            new AlertDialog.Builder(this).setTitle(target.lampLabel(lamp)+" の "+type+"確認").setMessage("今、この灯が確かに"+type+"している場合に登録してください。")
                .setPositiveButton("登録する",(d,w)->{
                    synchronized(store){(on?target.on[lamp]:target.off[lamp]).add(values);store.save();}
                    if(missingReference(target,on)<0)setStage(on?OFF:DONE);
                    else individualWizardCalibration(on);
                }).setNegativeButton("取消",null).show();
        }).setNegativeButton("閉じる",null).show();
    }
    private void wizardColorDialog(){
        Store.Machine target=selected;if(target==null||latest==null){toast("点灯画像を確認してください");return;}
        boolean canChange=store.history(target.id,1).isEmpty()&&target.rules.isEmpty();
        if(!canChange){setStage(ON);return;}
        LinearLayout fields=form();TextView note=text("色を確認し、違っていたら色を選び直してください。",13,MUTED,false);fields.addView(note);
        Spinner[] colors=new Spinner[target.lampCount()];byte[] frame=latest;
        for(int i=0;i<colors.length;i++){
            String guess=FrameFeatures.suggestColor(feature(frame,target.lamps[i]));
            LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);fields.addView(row);
            TextView label=text((i+1)+"段目  "+(guess==null?"推定不明":"推定 "+guess),13,INK,true);row.addView(label,new LinearLayout.LayoutParams(0,-2,1));
            Spinner picker=new Spinner(this);picker.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,Detector.PALETTE));
            picker.setSelection(Detector.colorIndex(guess==null?target.colors[i]:guess));colors[i]=picker;
            row.addView(picker,new LinearLayout.LayoutParams(0,dp(40),1));
        }
        ScrollView scroll=new ScrollView(this);scroll.addView(fields);
        new AlertDialog.Builder(this).setTitle("点灯色を確認").setView(scroll).setPositiveButton("色を決定",(d,w)->{
            synchronized(store){
                if(store.history(target.id,1).isEmpty()&&target.rules.isEmpty()){
                    for(int i=0;i<colors.length;i++)target.colors[i]=(String)colors[i].getSelectedItem();
                    store.save();
                }
            }
            setStage(ON);
        }).setNegativeButton("取消",null).show();
    }
    private void startMonitoring(){
        if(camera==null){toast("カメラを確認してください");return;}
        synchronized(store){
            boolean anyReady=false;for(Store.Machine m:store.machines)if(ready(m))anyReady=true;
            if(!anyReady){openPage(1);toast("案内に沿って先に設備を設定してください");return;}
            for(Store.Machine m:store.machines)m.reset();
        }
        generation++;monitoring=true;store.heartbeat(System.currentTimeMillis());lastFrame=SystemClock.elapsedRealtime();drawMode=-2;
        wizardStage=SETUP_HOME;openPage(0);
    }
    private void stopMonitoring(){if(!monitoring)return;monitoring=false;generation++;synchronized(store){for(Store.Machine m:store.machines){if(m.current>=0)store.record(m,-1,System.currentTimeMillis());m.reset();}}refresh();}
    void refresh(){
        if(status==null||machineCards==null||notificationResult==null)return;
        int readyCount=0,total;
        synchronized(store){
            total=store.machines.size();
            StringBuilder cardKey=new StringBuilder();
            for(Store.Machine m:store.machines){if(ready(m))readyCount++;cardKey.append(m.id).append(m.name).append(m.current).append(m.currentSince).append(ready(m));for(String color:m.colors)cardKey.append(color);}
            cardKey.append(monitoring).append(selected==null?"":selected.id);
            if(!cardKey.toString().equals(lastCardKey)){lastCardKey=cardKey.toString();renderCards();}
        }
        String stateText=monitoring?"● 監視中":"○ 停止";
        status.setText(stateText+" "+readyCount+"/"+total);
        String monitorTitle=monitoring?"監視停止":"監視開始";
        if(!monitorTitle.contentEquals(monitorButton.getText())){monitorButton.setText(monitorTitle);monitorButton.setBackground(buttonBackground(monitoring?0xffb94536:TEAL));}
        if(drawMode!=-2&&selected!=null)guidance.setText(drawMode==-1?"設備全体を指で囲む":"「"+(drawMode+1)+"段目」の発光面だけを指で囲む");
        else if(page==1)guidance.setText(wizardInstruction.getText());
        else if(monitoring)guidance.setText("監視中　カメラを動かさないでください");
        else guidance.setText(total==0?"まず設備を登録しましょう。":"監視開始を押すと、現在の状態を記録します。");
        monitorEmpty.setText(total==0?"まだ設備がありません。設備を登録すると、ここに灯の状態が表示されます。":"");
        monitorEmpty.setVisibility(total==0?View.VISIBLE:View.GONE);
        String browserUrl=server==null?"Wi-Fi 接続待ち":server.address();
        if(!browserUrl.contentEquals(url.getText()))url.setText(browserUrl);
        notificationChoose.setText(selected==null?"設備を選択":selected.name+"　変更");
        notificationResult.setText((mailer.enabled?"自動送信 有効":"自動送信 無効")+"\n"+mailer.result);
        overlay.invalidate();
    }
    private void renderCards(){
        machineCards.removeAllViews();
        for(Store.Machine m:store.machines){
            LinearLayout card=new LinearLayout(this);card.setOrientation(1);card.setPadding(dp(7),dp(5),dp(7),dp(5));
            card.setBackground(buttonBackground(m==selected?0xffdcefeb:BG));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(4);machineCards.addView(card,lp);
            LinearLayout heading=new LinearLayout(this);heading.setGravity(Gravity.CENTER_VERTICAL);card.addView(heading);
            TextView name=text(m.name,15,INK,true);heading.addView(name,new LinearLayout.LayoutParams(0,-2,1));
            String detail=!ready(m)?"設定途中":!monitoring?"準備完了":m.current<0?"判定中":"監視中";
            heading.addView(text(detail,10,MUTED,false));
            LinearLayout chips=new LinearLayout(this);card.addView(chips,new LinearLayout.LayoutParams(-1,-2));
            for(int i=0;i<m.lampCount();i++){
                int state=Detector.lamp(m.current,i,m.lampCount());
                int color=Color.parseColor(Detector.colorHex(m.colors[i]));
                String symbol=state==Detector.ON?"●":state==Detector.BLINK?"◉":state==Detector.OFF?"○":"—";
                int chipFont=state==Detector.ON&&(.299*Color.red(color)+.587*Color.green(color)+.114*Color.blue(color)<125)?Color.WHITE:state==Detector.OFF||state<0?MUTED:INK;
                TextView chip=text((i+1)+" "+m.colors[i]+"\n"+symbol+" "+(state<0?"待機":Detector.STATES[state]),11,chipFont,true);
                chip.setGravity(Gravity.CENTER);chip.setPadding(0,dp(4),0,dp(3));
                android.graphics.drawable.GradientDrawable bg=buttonBackground(state==Detector.OFF||state<0?0xfff7f9fa:state==Detector.ON?color:0xffe5f1f5);
                bg.setStroke(dp(1),color==Color.WHITE?0xff8092a0:color);
                chip.setBackground(bg);chip.setContentDescription(m.lampLabel(i)+" "+(state<0?"判定待ち":Detector.STATES[state]));
                LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(0,-2,1);cp.rightMargin=dp(2);chips.addView(chip,cp);
            }
            if(m.currentSince>0)card.addView(text(BrowserServer.date(m.currentSince),10,MUTED,false));
            card.setOnClickListener(v->{selected=m;machines.setSelection(store.machines.indexOf(m));refresh();});
        }
    }
    private void toast(String message){Toast.makeText(this,message,Toast.LENGTH_LONG).show();}
    @Override protected void onResume(){super.onResume();foreground=true;if(preview.isAvailable())openCamera();if(page==1)updateWizard(true);handler.post(tick);}
    @Override protected void onPause(){foreground=false;handler.removeCallbacks(tick);if(voiceReady)voice.stop();stopMonitoring();closeCamera();super.onPause();}
    @Override protected void onDestroy(){if(server!=null)server.close();if(voice!=null){voice.stop();voice.shutdown();voice=null;}analyzer.shutdownNow();mailer.close();super.onDestroy();}
    @Override public void onRequestPermissionsResult(int code,String[] p,int[] grants){super.onRequestPermissionsResult(code,p,grants);if(code==1&&grants.length>0&&grants[0]==PackageManager.PERMISSION_GRANTED)openCamera();}
    private void openCamera(){
        if(camera!=null||!foreground||!preview.isAvailable())return;
        if(checkSelfPermission(android.Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{android.Manifest.permission.CAMERA},1);return;}
        try{int id=-1;Camera.CameraInfo info=new Camera.CameraInfo();for(int i=0;i<Camera.getNumberOfCameras();i++){Camera.getCameraInfo(i,info);if(info.facing==Camera.CameraInfo.CAMERA_FACING_BACK){id=i;break;}}
            if(id<0)throw new IllegalStateException("背面カメラがありません");camera=Camera.open(id);
            int rotation=getWindowManager().getDefaultDisplay().getRotation();int degrees=rotation==Surface.ROTATION_90?90:rotation==Surface.ROTATION_180?180:rotation==Surface.ROTATION_270?270:0;
            orientation=(info.orientation-degrees+360)%360;camera.setDisplayOrientation(orientation);
            Camera.Parameters p=camera.getParameters();Camera.Size best=null;
            for(Camera.Size size:p.getSupportedPreviewSizes())if(best==null||Math.abs(size.width-960)+Math.abs(size.height-540)<Math.abs(best.width-960)+Math.abs(best.height-540))best=size;
            p.setPreviewSize(best.width,best.height);p.setPreviewFormat(ImageFormat.NV21);
            if(p.getSupportedFocusModes().contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO))p.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO);
            camera.setParameters(p);frameWidth=best.width;frameHeight=best.height;fitPreview();camera.setPreviewTexture(preview.getSurfaceTexture());
            camera.setPreviewCallback((data,c)->{long now=SystemClock.elapsedRealtime();if(now-lastFrame<90)return;latest=data;lastFrame=now;if(monitoring&&analyzing.compareAndSet(false,true)){int session=generation;analyzer.execute(()->{try{process(data,now,session);}finally{analyzing.set(false);}});}});camera.startPreview();
        }catch(Exception e){closeCamera();toast("カメラを開始できません: "+e.getMessage());}
    }
    private void fitPreview(){if(frameWidth==0||image.getWidth()==0)return;int w=(orientation%180==0?frameWidth:frameHeight),h=(orientation%180==0?frameHeight:frameWidth);float scale=Math.min((float)image.getWidth()/w,(float)image.getHeight()/h);int pw=(int)(w*scale),ph=(int)(h*scale);FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(pw,ph,Gravity.CENTER);preview.setLayoutParams(lp);overlay.setLayoutParams(new FrameLayout.LayoutParams(pw,ph,Gravity.CENTER));}
    private void closeCamera(){latest=null;if(camera!=null){try{camera.setPreviewCallback(null);camera.stopPreview();}catch(Exception ignored){}camera.release();camera=null;}}
    private float[] feature(byte[] data,RectF r){
        return FrameFeatures.sample(data,frameWidth,frameHeight,orientation,r.left,r.top,r.right,r.bottom);
    }
    private void process(byte[] data,long now,int session){synchronized(store){if(!monitoring||session!=generation)return;if(now-lastHeartbeat>5000){lastHeartbeat=now;store.heartbeat(System.currentTimeMillis());}for(Store.Machine m:store.machines){int[] lamps=new int[m.lampCount()];for(int i=0;i<m.lampCount();i++){float[] f=feature(data,m.lamps[i]);lamps[i]=m.timers[i].update(f==null?-1:Detector.classify(f,m.off[i],m.on[i]),now);}int state=Detector.combine(lamps);if(state!=m.current){int old=m.current;m.current=state;m.currentSince=System.currentTimeMillis();store.record(m,state,m.currentSince);if(old>=0&&state>=0&&mailer.enabled){Store.Rule rule=m.rules.get(state);if(rule!=null)mailer.send(m.name,state,m.label(state),rule);}}}}}
    private void showHistory(){android.webkit.WebView web=new android.webkit.WebView(this);web.loadDataWithBaseURL(null,BrowserServer.html(store,false),"text/html","utf-8",null);new AlertDialog.Builder(this).setTitle("設備別タイムライン・履歴").setView(web).setPositiveButton("閉じる",null).show();}
    private void rules(){
        if(selected==null){chooseNotificationMachine();return;}
        Store.Machine m=selected;LinearLayout fields=form();
        TextView note=text("通知したいときの各段の状態を選んでください。",14,MUTED,false);fields.addView(note);
        Spinner[] states=new Spinner[m.lampCount()];
        for(int i=0;i<states.length;i++){
            LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);fields.addView(row);
            TextView lamp=text(m.lampLabel(i),15,INK,true);row.addView(lamp,new LinearLayout.LayoutParams(0,-2,1));
            Spinner chooser=new Spinner(this);chooser.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,Detector.STATES));
            if(m.current>=0)chooser.setSelection(Detector.lamp(m.current,i,m.lampCount()));
            states[i]=chooser;row.addView(chooser,new LinearLayout.LayoutParams(0,dp(42),1));
        }
        ScrollView scroll=new ScrollView(this);scroll.addView(fields);
        AlertDialog.Builder dialog=new AlertDialog.Builder(this).setTitle(m.name+" / 通知の条件").setView(scroll)
            .setPositiveButton("文面へ進む",(d,w)->{int[] values=new int[states.length];for(int i=0;i<values.length;i++)values[i]=states[i].getSelectedItemPosition();editRule(m,Detector.combine(values));})
            .setNegativeButton("取消",null);
        if(!m.rules.isEmpty())dialog.setNeutralButton("登録済みの条件",(d,w)->{
            ArrayList<Integer> saved=new ArrayList<>(m.rules.keySet());Collections.sort(saved);
            String[] labels=new String[saved.size()];for(int i=0;i<labels.length;i++)labels[i]=m.label(saved.get(i));
            new AlertDialog.Builder(this).setTitle("登録済みの通知条件").setItems(labels,(dd,index)->editRule(m,saved.get(index))).show();
        });
        dialog.show();
    }
    private void editRule(Store.Machine m,int state){
        Store.Rule existing;synchronized(store){existing=m.rules.get(state);}if(existing==null)existing=new Store.Rule();
        LinearLayout form=form();EditText to=field(form,"宛先（カンマ区切り）",existing.recipients),subject=field(form,"件名（{machine}、{state}）",existing.subject),body=field(form,"本文（{machine}、{state}）",existing.body);
        addAction(form,action("テスト送信（1通）",0xfffce8e6,0xff983027,()->confirmTestMail(m,state,readRule(to,subject,body))));
        ScrollView editorScroll=new ScrollView(this);editorScroll.addView(form);
        AlertDialog editor=new AlertDialog.Builder(this).setTitle(m.label(state)).setView(editorScroll).setPositiveButton("保存",null)
            .setNeutralButton("文面プレビュー",null).setNegativeButton("取消",null).create();
        editor.setOnShowListener(dialog->{
            editor.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view->{
                Store.Rule rule=readRule(to,subject,body);
                if(!rule.recipients.trim().isEmpty())try{MailMessage.create(m.name,state,m.label(state),rule.recipients,rule.subject,rule.body);}catch(IllegalArgumentException ex){to.setError("宛先・文面を確認してください");return;}
                synchronized(store){if(rule.recipients.trim().isEmpty())m.rules.remove(state);else m.rules.put(state,rule);store.save();}editor.dismiss();
            });
            editor.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(view->new AlertDialog.Builder(this).setTitle("送信なし / プレビュー")
                .setMessage(Mailer.preview(m.name,state,m.label(state),readRule(to,subject,body))).setPositiveButton("閉じる",null).show());
        });editor.show();
    }
    private void confirmTestMail(Store.Machine machine,int state,Store.Rule rule){
        if(mailer.enabled){toast("Gmail 接続設定で自動送信を無効にしてください");return;}
        if(!MailMessage.validAddress(mailer.account)||mailer.password.isEmpty()){toast("先に Gmail 接続設定でアカウントとアプリパスワードを保存してください");return;}
        try{
            MailMessage message=MailMessage.create(machine.name,state,machine.label(state),rule.recipients,rule.subject,rule.body);
            if(message.recipients.size()!=1){toast("テスト送信は宛先を1件にしてください");return;}
        }catch(IllegalArgumentException ex){toast("宛先・件名・本文を確認してください");return;}
        String detail="実際のメールを1通送信します。\n送信元："+mailer.account+"\n設備："+machine.name+"\n状態："+machine.label(state)+"\n\n"+Mailer.preview(machine.name,state,machine.label(state),rule);
        new AlertDialog.Builder(this).setTitle("テスト送信の確認").setMessage(detail)
            .setPositiveButton("1通送信する",(d,w)->{
                mailer.sendTest(machine.name,state,machine.label(state),rule);refresh();toast(mailer.result);
            }).setNegativeButton("取消",null).show();
    }
    private Store.Rule readRule(EditText to,EditText subject,EditText body){Store.Rule rule=new Store.Rule();rule.recipients=to.getText().toString();rule.subject=subject.getText().toString();rule.body=body.getText().toString();return rule;}
    private LinearLayout form(){LinearLayout v=new LinearLayout(this);v.setOrientation(1);v.setPadding(dp(16),dp(8),dp(16),dp(8));return v;}
    private EditText field(LinearLayout v,String hint,String value){EditText e=new EditText(this);e.setHint(hint);e.setText(value);v.addView(e);return e;}
    private void smtp(){LinearLayout v=form();EditText account=field(v,"Gmail アドレス",mailer.account);EditText pass=field(v,"アプリ パスワード","");pass.setInputType(129);CheckBox enabled=new CheckBox(this);enabled.setText("本番メール送信を有効にする（アプリ起動中のみ）");enabled.setChecked(mailer.enabled);v.addView(enabled);TextView log=new TextView(this);log.setText(mailer.result);v.addView(log);
        new AlertDialog.Builder(this).setTitle("Gmail SMTP・初期無効").setView(v).setPositiveButton("保存",(d,w)->{mailer.enabled=false;String nextAccount=account.getText().toString().trim();if(!mailer.account.equals(nextAccount))mailer.password="";mailer.account=nextAccount;if(pass.length()>0)mailer.password=pass.getText().toString().replace(" ","");mailer.enabled=enabled.isChecked()&&MailMessage.validAddress(mailer.account)&&!mailer.password.isEmpty();toast(mailer.enabled?"メール送信が有効です":"メール送信は無効です");}).setNegativeButton("取消",null).show();
    }
    class Overlay extends View {
        Paint paint=new Paint(3);RectF moving;float startX,startY;
        Overlay(){super(MainActivity.this);}
        private RectF viewRect(RectF r){return new RectF(r.left*getWidth(),r.top*getHeight(),r.right*getWidth(),r.bottom*getHeight());}
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);
            synchronized(store){
                for(int index=0;index<store.machines.size();index++){
                    Store.Machine machine=store.machines.get(index);
                    if(machine.area.isEmpty())continue;
                    RectF area=viewRect(machine.area);
                    boolean focused=machine==selected&&page==1;
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setColor(focused?0xff48dfc5:0xcce0e9ef);
                    paint.setStrokeWidth(dp(focused?2:1));
                    canvas.drawRoundRect(area,dp(3),dp(3),paint);
                    label(canvas,area,(index+1)+" "+machine.name,focused);
                    if(!focused)continue;
                    for(int i=0;i<machine.lampCount();i++){
                        if(machine.lamps[i].isEmpty())continue;
                        RectF frame=viewRect(machine.lamps[i]);
                        paint.setStyle(Paint.Style.STROKE);
                        paint.setStrokeWidth(dp(2));
                        paint.setColor(i==drawMode?0xffffc849:Color.parseColor(Detector.colorHex(machine.colors[i])));
                        canvas.drawRect(frame,paint);
                    }
                }
            }
            if(moving!=null){paint.setStyle(Paint.Style.STROKE);paint.setColor(0xff48dfc5);paint.setStrokeWidth(dp(2));canvas.drawRect(viewRect(moving),paint);}
        }
        private void label(Canvas canvas,RectF area,String title,boolean focused){
            paint.setStyle(Paint.Style.FILL);paint.setTextSize(dp(10));paint.setTypeface(Typeface.DEFAULT_BOLD);
            float width=Math.min(dp(114),Math.max(dp(22),area.width()));
            int length=paint.breakText(title,true,Math.max(dp(10),width-dp(8)),null);
            String visible=title.substring(0,Math.max(1,length));
            float x=Math.max(0,Math.min(area.left,getWidth()-width));
            float y=area.top-dp(18);if(y<0)y=area.top;
            paint.setColor(focused?0xff087b72:0xdd163241);
            canvas.drawRoundRect(new RectF(x,y,x+width,y+dp(17)),dp(3),dp(3),paint);
            paint.setColor(Color.WHITE);canvas.drawText(visible,x+dp(4),y+dp(12),paint);paint.setTypeface(Typeface.DEFAULT);
        }
        @Override public boolean onTouchEvent(android.view.MotionEvent e){if(drawMode==-2||selected==null){if(e.getAction()==MotionEvent.ACTION_UP){synchronized(store){float tx=e.getX()/getWidth(),ty=e.getY()/getHeight();for(int i=0;i<store.machines.size();i++)if(store.machines.get(i).area.contains(tx,ty)){machines.setSelection(i);break;}}}return true;}float x=Math.max(0,Math.min(1,e.getX()/getWidth())),y=Math.max(0,Math.min(1,e.getY()/getHeight()));if(e.getAction()==MotionEvent.ACTION_DOWN){startX=x;startY=y;return true;}if(e.getAction()==MotionEvent.ACTION_MOVE||e.getAction()==MotionEvent.ACTION_UP){moving=new RectF(Math.min(x,startX),Math.min(y,startY),Math.max(x,startX),Math.max(y,startY));if(e.getAction()==MotionEvent.ACTION_UP){if(moving.width()>.005&&moving.height()>.005){if(drawMode==-1)selected.area.set(moving);else if(selected.area.contains(moving)){selected.lamps[drawMode].set(moving);selected.off[drawMode].clear();selected.on[drawMode].clear();}else{toast("設備枠の内側を指定してください");moving=null;invalidate();return true;}store.save();afterDraw();}moving=null;}invalidate();return true;}return true;}
    }
}
