package jp.skydive.signaltower;

import android.app.*;
import android.os.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.hardware.Camera;
import android.hardware.display.DisplayManager;
import android.content.res.Configuration;
import android.view.*;
import android.widget.*;
import java.net.*;
import java.util.*;
import static jp.skydive.signaltower.SetupGuide.*;

public class MainActivity extends Activity {
    Store store;
    Camera camera;
    TextureView preview;
    Overlay overlay;
    FrameLayout image;
    TextView status, guidance, monitorEmpty, monitorSummary, wizardHeading, wizardInstruction, wizardDetail, notificationTitle, notificationResult, url;
    TextView ruleCount,notificationStatusBadge;
    Button monitorButton, homeNav, setupNav, notificationNav, wizardPrimary, wizardBack, wizardSecondary, wizardTertiary, voiceButton, voiceRepeat, notificationChoose;
    Button registerButton, browserButton, notificationRuleButton, notificationAutoButton, manageEquipmentButton, addressBookButton;
    Button zoomIn,zoomOut,zoomReset,zoomPan,peopleNav,peopleSave,peopleCancel,peopleAdd,peopleStart,peopleLinkChoice;
    LinearLayout zoomControls,header,headerInfo,navRow,body,cameraColumn,cameraFooter,notificationColumns;
    TextView brand;
    FrameLayout pages;
    View notificationSettings,notificationList;
    boolean portrait,orientationNeedsCheck,layoutInitialized;
    int displayRotation;
    DisplayManager displayManager;
    final DisplayManager.DisplayListener displayListener=new DisplayManager.DisplayListener(){
        public void onDisplayAdded(int id){}
        public void onDisplayRemoved(int id){}
        public void onDisplayChanged(int id){if(id==getWindowManager().getDefaultDisplay().getDisplayId())updateDisplayRotation();}
    };
    LinearLayout setupPanel, setupPage, monitorPanel, notificationPanel, notificationPage, ruleList, machineCards, wizardActions,peoplePanel,peopleCards,peopleLive;
    TextView peopleInstruction,peopleStatus;
    EditText peopleName;
    RectF peopleDraft=new RectF();
    Store.PeopleZone editingPeopleZone;
    String peopleDraftMachineId="";
    boolean editingPeople;
    String lastPeopleKey="";
    private static final int PEOPLE_DRAW=-3;
    ProgressBar wizardProgress;
    EditText wizardName;
    RadioGroup wizardCount;
    ScrollView wizardScroll;
    int page=0, wizardStage=0, wizardLamp=0;
    boolean creating, singleCalibration, reviewingEdit;
    RectF draftArea=new RectF();
    String draftName="";
    String[] draftGuesses;
    int draftCount=0;
    Store.Machine previousSelection;
    float zoomScale=1f,zoomX=.5f,zoomY=.5f;
    boolean panMode;
    String lastCardKey="", lastSpoken="";
    String lastRuleKey=null;
    android.speech.tts.TextToSpeech voice;
    boolean voiceReady, voiceAvailable=true, voiceEnabled=true;
    private int voiceSequence;
    private volatile String activeUtterance="";
    private static final int INK=0xff142d39, MUTED=0xff526673, TEAL=0xff076b62, BG=0xffeef3f5, NAVY=0xff102f3c;
    Spinner machines;
    volatile boolean monitoring;
    volatile boolean previewAnalysis;
    volatile int generation;
    final java.util.concurrent.ExecutorService analyzer=java.util.concurrent.Executors.newSingleThreadExecutor();
    final java.util.concurrent.atomic.AtomicBoolean analyzing=new java.util.concurrent.atomic.AtomicBoolean();
    final java.util.concurrent.ExecutorService peopleAnalyzer=java.util.concurrent.Executors.newSingleThreadExecutor();
    final java.util.concurrent.atomic.AtomicBoolean countingPeople=new java.util.concurrent.atomic.AtomicBoolean();
    volatile PeopleDetector peopleDetector;
    volatile String peopleEngineStatus="人物検出モデル準備中";
    volatile boolean peopleEngineReady;
    volatile List<PeopleCounter.Person> detectedPeople=Collections.emptyList();
    volatile boolean monitorPeople;
    long lastPeopleFrame;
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
        checkPeopleTimeout();refresh();
        if(monitoring && SystemClock.elapsedRealtime()-lastFrame>2000) stopMonitoring();
        handler.postDelayed(this,500);
    }};
    @Override public void onCreate(Bundle state){
        super.onCreate(state);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        store=new Store(this);store.recoverInterrupted();displayRotation=displayDegrees();
        store.setDisplayRotation(displayRotation);
        orientationNeedsCheck=displayRotation!=DisplayRotation.LEGACY_LANDSCAPE&&(!store.machines.isEmpty()||!store.peopleZones.isEmpty());
        build();displayManager=(DisplayManager)getSystemService(DISPLAY_SERVICE);displayManager.registerDisplayListener(displayListener,handler);server=new BrowserServer(this,store);server.start();initVoice();
        peopleAnalyzer.execute(()->{
            try{peopleDetector=new PeopleDetector(getApplicationContext());peopleEngineReady=true;peopleEngineStatus="人物検出の準備完了";}
            catch(Exception|LinkageError ex){peopleEngineStatus="人物検出を開始できません。モデル・端末をご確認ください。";android.util.Log.e("SignalTower","Person detector initialization failed",ex);}
            handler.post(this::refresh);
        });
    }
    private int dp(int x){return (int)(getResources().getDisplayMetrics().density*x+.5f);}
    private int displayDegrees(){
        int rotation=getWindowManager().getDefaultDisplay().getRotation();
        return rotation==Surface.ROTATION_90?90:rotation==Surface.ROTATION_180?180:rotation==Surface.ROTATION_270?270:0;
    }
    @Override public void onConfigurationChanged(Configuration config){
        super.onConfigurationChanged(config);applyResponsiveLayout();updateDisplayRotation();
    }
    private void updateDisplayRotation(){
        int next=displayDegrees();if(next==displayRotation||store==null||image==null)return;
        boolean wasMonitoring=monitoring;stopMonitoring();closeCamera();
        synchronized(store){
            store.setDisplayRotation(next);
            if(creating&&selected!=null&&!store.machines.contains(selected))Store.rotateMachine(selected,displayRotation,next);
            Store.rotateRect(draftArea,displayRotation,next);Store.rotateRect(peopleDraft,displayRotation,next);
        }
        displayRotation=next;orientationNeedsCheck=!store.machines.isEmpty()||!store.peopleZones.isEmpty();
        overlay.cancelGesture();resetZoom();applyResponsiveLayout();
        image.post(()->{openCamera();fitPreview();refresh();});
        if(wasMonitoring)toast("画面を回転したため監視を停止しました。枠を確認して再開してください。");
    }
    private void applyResponsiveLayout(){
        if(header==null||pages==null||notificationColumns==null)return;
        boolean nextPortrait=getResources().getConfiguration().orientation==Configuration.ORIENTATION_PORTRAIT;
        if(layoutInitialized&&portrait==nextPortrait)return;
        portrait=nextPortrait;layoutInitialized=true;cameraColumn.setVisibility(View.VISIBLE);
        header.removeAllViews();headerInfo.removeAllViews();header.setOrientation(portrait?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
        brand.setText(portrait?"現場モニター":"現場\nモニター");
        if(portrait){
            header.addView(headerInfo,new LinearLayout.LayoutParams(-1,dp(40)));
            headerInfo.addView(brand,new LinearLayout.LayoutParams(0,-1,1));
            headerInfo.addView(status,new LinearLayout.LayoutParams(0,-1,1));
            header.addView(navRow,new LinearLayout.LayoutParams(-1,dp(48)));
            header.setLayoutParams(new LinearLayout.LayoutParams(-1,-2));
        }else{
            header.addView(brand,new LinearLayout.LayoutParams(dp(100),-1));
            header.addView(navRow,new LinearLayout.LayoutParams(0,-1,5));
            header.addView(status,new LinearLayout.LayoutParams(0,-1,1.25f));
            header.setLayoutParams(new LinearLayout.LayoutParams(-1,dp(56)));
        }
        body.setOrientation(portrait?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
        cameraColumn.setLayoutParams(portrait?new LinearLayout.LayoutParams(-1,0,1f):new LinearLayout.LayoutParams(0,-1,1.45f));
        pages.setLayoutParams(portrait?new LinearLayout.LayoutParams(-1,0,1.25f):new LinearLayout.LayoutParams(0,-1,1.15f));
        cameraFooter.setOrientation(portrait?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
        cameraFooter.setLayoutParams(new LinearLayout.LayoutParams(-1,portrait?-2:dp(48)));
        guidance.setLayoutParams(portrait?new LinearLayout.LayoutParams(-1,-2):new LinearLayout.LayoutParams(0,-1,1));
        zoomControls.setLayoutParams(new LinearLayout.LayoutParams(-2,portrait?dp(48):-1));
        notificationColumns.setOrientation(portrait?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
        notificationSettings.setLayoutParams(portrait?new LinearLayout.LayoutParams(-1,0,1):new LinearLayout.LayoutParams(0,-1,1));
        LinearLayout.LayoutParams list=portrait?new LinearLayout.LayoutParams(-1,0,1.1f):new LinearLayout.LayoutParams(0,-1,1.55f);
        if(portrait)list.topMargin=dp(8);else list.leftMargin=dp(10);notificationList.setLayoutParams(list);
        image.post(this::fitPreview);refresh();
    }
    private void build(){
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(BG);setContentView(root);
        header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);header.setBackgroundColor(NAVY);
        header.setPadding(dp(8),dp(4),dp(8),dp(4));root.addView(header,new LinearLayout.LayoutParams(-1,dp(56)));
        brand=text("現場\nモニター",15,Color.WHITE,true);brand.setGravity(Gravity.CENTER_VERTICAL);
        headerInfo=new LinearLayout(this);headerInfo.setGravity(Gravity.CENTER_VERTICAL);navRow=new LinearLayout(this);navRow.setGravity(Gravity.CENTER_VERTICAL);
        header.addView(brand,new LinearLayout.LayoutParams(dp(100),-1));
        header.addView(navRow,new LinearLayout.LayoutParams(0,-1,5));
        homeNav=nav(navRow,"監視",()->navigate(0));
        setupNav=nav(navRow,"設備",()->navigate(1));
        peopleNav=nav(navRow,"人数",()->navigate(3));
        nav(navRow,"履歴",()->leaveSetup(this::showHistory));
        notificationNav=nav(navRow,"通知",()->navigate(2));
        status=text("カメラ準備中",12,0xffe2eff7,true);status.setGravity(Gravity.CENTER);
        header.addView(status,new LinearLayout.LayoutParams(0,-1,1.25f));

        FrameLayout bodyContainer=new FrameLayout(this);root.addView(bodyContainer,new LinearLayout.LayoutParams(-1,0,1));
        body=new LinearLayout(this);bodyContainer.addView(body,new FrameLayout.LayoutParams(-1,-1));
        cameraColumn=new LinearLayout(this);cameraColumn.setOrientation(1);cameraColumn.setBackgroundColor(0xff14242e);
        body.addView(cameraColumn,new LinearLayout.LayoutParams(0,-1,1.45f));
        image=new FrameLayout(this);image.setBackgroundColor(Color.BLACK);cameraColumn.addView(image,new LinearLayout.LayoutParams(-1,0,1));
        preview=new TextureView(this);image.addView(preview,new FrameLayout.LayoutParams(-1,-1));
        overlay=new Overlay();image.addView(overlay,new FrameLayout.LayoutParams(-1,-1));
        image.addOnLayoutChangeListener((view,left,top,right,bottom,oldLeft,oldTop,oldRight,oldBottom)->{
            if(right-left!=oldRight-oldLeft||bottom-top!=oldBottom-oldTop)fitPreview();
        });
        preview.setSurfaceTextureListener(new TextureView.SurfaceTextureListener(){
            public void onSurfaceTextureAvailable(SurfaceTexture texture,int w,int h){openCamera();}
            public void onSurfaceTextureSizeChanged(SurfaceTexture texture,int w,int h){fitPreview();}
            public boolean onSurfaceTextureDestroyed(SurfaceTexture texture){closeCamera();return true;}
            public void onSurfaceTextureUpdated(SurfaceTexture texture){}
        });
        guidance=text("スマホを縦または横向きに固定してください。",13,0xffe7f0f5,true);
        guidance.setGravity(Gravity.CENTER_VERTICAL);guidance.setPadding(dp(10),dp(4),dp(10),dp(4));
        cameraFooter=new LinearLayout(this);cameraFooter.setGravity(Gravity.CENTER_VERTICAL);cameraColumn.addView(cameraFooter,new LinearLayout.LayoutParams(-1,dp(48)));
        cameraFooter.addView(guidance,new LinearLayout.LayoutParams(0,-1,1));
        zoomControls=new LinearLayout(this);cameraFooter.addView(zoomControls,new LinearLayout.LayoutParams(-2,-1));
        zoomOut=action("−",BG,INK,()->changeZoom(-.5f));zoomOut.setContentDescription("映像を縮小");
        zoomIn=action("＋",BG,INK,()->changeZoom(.5f));zoomIn.setContentDescription("映像を拡大");
        zoomReset=action("全体",BG,INK,this::resetZoom);zoomPan=action("移動",BG,INK,()->{panMode=!panMode;refresh();});
        for(Button b:new Button[]{zoomOut,zoomIn,zoomReset,zoomPan}){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(48),dp(44));lp.leftMargin=dp(3);zoomControls.addView(b,lp);}

        pages=new FrameLayout(this);pages.setBackgroundColor(Color.WHITE);body.addView(pages,new LinearLayout.LayoutParams(0,-1,1.15f));
        monitorPanel=scrollPage(pages);
        TextView monitorTitle=text("設備・人数の状態",21,INK,true);monitorPanel.addView(monitorTitle);
        monitorSummary=text("",13,MUTED,false);monitorSummary.setPadding(0,dp(4),0,dp(8));monitorPanel.addView(monitorSummary);
        monitorEmpty=text("",15,MUTED,false);monitorEmpty.setPadding(0,0,0,dp(12));monitorPanel.addView(monitorEmpty);
        monitorButton=action("監視を開始",TEAL,Color.WHITE,()->{if(monitoring)stopMonitoring();else startMonitoring();});addAction(monitorPanel,monitorButton);
        registerButton=action("はじめての設定を開始",TEAL,Color.WHITE,this::monitorSetupAction);addAction(monitorPanel,registerButton);
        machineCards=new LinearLayout(this);machineCards.setOrientation(1);monitorPanel.addView(machineCards);
        peopleLive=new LinearLayout(this);peopleLive.setOrientation(1);monitorPanel.addView(peopleLive);
        addAction(monitorPanel,action("＋ 人数エリアを登録",BG,INK,()->navigate(3)));
        browserButton=action("PCで状態・履歴を見る",BG,INK,this::showBrowserAccess);addAction(monitorPanel,browserButton);
        url=text("",12,MUTED,false);url.setTextIsSelectable(true);monitorPanel.addView(url);

        setupPage=new LinearLayout(this);setupPage.setOrientation(1);setupPage.setPadding(dp(10),dp(4),dp(10),dp(6));pages.addView(setupPage,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout voiceRow=new LinearLayout(this);voiceRow.setGravity(Gravity.CENTER_VERTICAL);setupPage.addView(voiceRow,new LinearLayout.LayoutParams(-1,dp(48)));
        wizardHeading=text("設備設定",15,INK,true);voiceRow.addView(wizardHeading,new LinearLayout.LayoutParams(0,-2,1));
        voiceButton=action("音声 ON",BG,INK,this::toggleVoice);voiceRow.addView(voiceButton,new LinearLayout.LayoutParams(dp(76),dp(44)));
        voiceRepeat=action("もう一度",BG,INK,()->{lastSpoken="";updateWizard(true);});voiceRepeat.setContentDescription("案内をもう一度読み上げる");
        LinearLayout.LayoutParams repeatLayout=new LinearLayout.LayoutParams(dp(70),dp(44));repeatLayout.leftMargin=dp(4);voiceRow.addView(voiceRepeat,repeatLayout);
        wizardProgress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);wizardProgress.setMax(TOTAL_STEPS);
        wizardProgress.setProgressTintList(android.content.res.ColorStateList.valueOf(TEAL));setupPage.addView(wizardProgress,new LinearLayout.LayoutParams(-1,dp(6)));
        wizardScroll=new ScrollView(this);wizardScroll.setFillViewport(true);setupPage.addView(wizardScroll,new LinearLayout.LayoutParams(-1,0,1));
        setupPanel=new LinearLayout(this);setupPanel.setOrientation(1);setupPanel.setPadding(0,dp(6),0,dp(6));wizardScroll.addView(setupPanel);
        machines=new Spinner(this);machines.setContentDescription("設備を選択");
        setupPanel.addView(machines,new LinearLayout.LayoutParams(-1,dp(48)));
        machines.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?> p,View v,int pos,long id){
                if(wizardStage!=SETUP_HOME||creating)return;
                Store.Machine next=pos<store.machines.size()?store.machines.get(pos):null;
                if(next!=selected){selected=next;drawMode=-2;wizardStage=SETUP_HOME;updateWizard(true);}
                refresh();
            }
            public void onNothingSelected(AdapterView<?> p){}
        });
        wizardInstruction=text("",20,INK,true);wizardInstruction.setPadding(0,dp(2),0,dp(5));setupPanel.addView(wizardInstruction);
        wizardDetail=text("",14,MUTED,false);wizardDetail.setPadding(0,0,0,dp(8));setupPanel.addView(wizardDetail);
        wizardName=new EditText(this);wizardName.setSingleLine();wizardName.setTextSize(18);wizardName.setHint("例：プレス機1");wizardName.setContentDescription("設備名");
        wizardName.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_NEXT|android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        wizardName.setOnEditorActionListener((v,actionId,event)->{if(actionId==android.view.inputmethod.EditorInfo.IME_ACTION_NEXT){wizardPrimaryAction();return true;}return false;});
        setupPanel.addView(wizardName,new LinearLayout.LayoutParams(-1,dp(52)));
        wizardCount=new RadioGroup(this);wizardCount.setOrientation(LinearLayout.HORIZONTAL);wizardCount.setContentDescription("信号灯の段数");
        for(int n=1;n<=5;n++){
            RadioButton choice=new RadioButton(this);choice.setId(100+n);choice.setText(String.valueOf(n));choice.setTextSize(16);choice.setContentDescription(n+"段");
            wizardCount.addView(choice,new RadioGroup.LayoutParams(0,dp(48),1));
        }
        setupPanel.addView(wizardCount,new LinearLayout.LayoutParams(-1,dp(52)));
        wizardActions=new LinearLayout(this);wizardActions.setOrientation(1);setupPanel.addView(wizardActions);
        wizardSecondary=action("",BG,INK,this::wizardSecondaryAction);
        wizardTertiary=action("",BG,INK,this::wizardTertiaryAction);
        addAction(wizardActions,wizardTertiary);
        manageEquipmentButton=action("登録済みの設備を管理",BG,INK,this::manageEquipment);addAction(wizardActions,manageEquipmentButton);
        addAction(setupPage,wizardSecondary);
        LinearLayout footer=new LinearLayout(this);footer.setGravity(Gravity.CENTER_VERTICAL);setupPage.addView(footer,new LinearLayout.LayoutParams(-1,dp(54)));
        wizardBack=action("戻る",BG,INK,this::wizardBackAction);footer.addView(wizardBack,new LinearLayout.LayoutParams(dp(74),dp(50)));
        wizardPrimary=action("",TEAL,Color.WHITE,this::wizardPrimaryAction);LinearLayout.LayoutParams nextLayout=new LinearLayout.LayoutParams(0,dp(50),1);nextLayout.leftMargin=dp(5);footer.addView(wizardPrimary,nextLayout);

        buildPeoplePage(pages);
        buildNotificationPage(bodyContainer);

        populate();
        openPage(0);applyResponsiveLayout();
        root.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            if(b-t==ob-ot&&r-l==or-ol)return;
            // The IME can consume most of a phone's portrait window; prioritize the active text form.
            boolean inputFocused=getCurrentFocus() instanceof EditText;
            boolean compact=portrait&&inputFocused&&!monitoring&&(page==1||page==3)&&b-t<dp(480);
            int visibility=compact?View.GONE:View.VISIBLE;
            if(cameraColumn.getVisibility()!=visibility)cameraColumn.setVisibility(visibility);
        });
    }
    private void buildNotificationPage(FrameLayout parent){
        // The camera stays attached behind this opaque page so monitoring can continue.
        notificationPage=new LinearLayout(this);notificationPage.setOrientation(LinearLayout.VERTICAL);
        notificationPage.setBackgroundColor(BG);notificationPage.setClickable(true);notificationPage.setPadding(dp(14),dp(8),dp(14),dp(8));
        parent.addView(notificationPage,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout heading=new LinearLayout(this);heading.setGravity(Gravity.CENTER_VERTICAL);
        notificationPage.addView(heading,new LinearLayout.LayoutParams(-1,dp(44)));
        notificationTitle=text("通知設定",22,INK,true);heading.addView(notificationTitle,new LinearLayout.LayoutParams(0,-2,1));
        notificationStatusBadge=text("自動送信 OFF",13,MUTED,true);notificationStatusBadge.setGravity(Gravity.CENTER);notificationStatusBadge.setPadding(dp(8),dp(5),dp(8),dp(5));
        LinearLayout.LayoutParams badgeSize=new LinearLayout.LayoutParams(-2,-2);badgeSize.rightMargin=dp(12);heading.addView(notificationStatusBadge,badgeSize);
        ruleCount=text("登録済み 0件",15,TEAL,true);heading.addView(ruleCount);

        notificationColumns=new LinearLayout(this);LinearLayout columns=notificationColumns;notificationPage.addView(columns,new LinearLayout.LayoutParams(-1,0,1));
        ScrollView settingsScroll=new ScrollView(this);settingsScroll.setFillViewport(true);settingsScroll.setBackground(buttonBackground(Color.WHITE));
        columns.addView(settingsScroll,new LinearLayout.LayoutParams(0,-1,1));notificationSettings=settingsScroll;
        notificationPanel=new LinearLayout(this);notificationPanel.setOrientation(LinearLayout.VERTICAL);notificationPanel.setPadding(dp(12),dp(10),dp(12),dp(10));settingsScroll.addView(notificationPanel);
        notificationPanel.addView(text("新しい通知を設定",18,INK,true));
        notificationPanel.addView(text("設備とランプの状態を選びます。",14,MUTED,false));
        notificationChoose=action("設備を選択",BG,INK,this::chooseNotificationMachine);addAction(notificationPanel,notificationChoose);
        notificationRuleButton=action("＋ 通知条件を追加",TEAL,Color.WHITE,this::rules);addAction(notificationPanel,notificationRuleButton);
        addressBookButton=action("宛先一覧（0件）",BG,INK,this::manageRecipients);addAction(notificationPanel,addressBookButton);
        section(notificationPanel,"送信設定");
        addAction(notificationPanel,action("送信元（Gmail）を設定する",BG,INK,this::smtp));
        notificationAutoButton=action("自動通知を有効にする",TEAL,Color.WHITE,this::toggleAutoMail);addAction(notificationPanel,notificationAutoButton);
        notificationResult=text("",13,MUTED,false);notificationResult.setPadding(0,0,0,dp(8));notificationPanel.addView(notificationResult);

        LinearLayout listColumn=new LinearLayout(this);listColumn.setOrientation(LinearLayout.VERTICAL);listColumn.setPadding(dp(12),dp(9),dp(12),dp(9));listColumn.setBackground(buttonBackground(Color.WHITE));
        LinearLayout.LayoutParams right=new LinearLayout.LayoutParams(0,-1,1.55f);right.leftMargin=dp(10);columns.addView(listColumn,right);notificationList=listColumn;
        listColumn.addView(text("設定済みの通知",18,INK,true));
        TextView listNote=text("信号灯の状態・宛先・件名",12,MUTED,false);listNote.setPadding(0,0,0,dp(4));listColumn.addView(listNote);
        ScrollView listScroll=new ScrollView(this);listScroll.setFillViewport(true);listColumn.addView(listScroll,new LinearLayout.LayoutParams(-1,0,1));
        ruleList=new LinearLayout(this);ruleList.setOrientation(LinearLayout.VERTICAL);listScroll.addView(ruleList);
    }

    private void buildPeoplePage(FrameLayout parent){
        peoplePanel=scrollPage(parent);
        peoplePanel.addView(text("人数エリア",21,INK,true));
        peopleStatus=text("人物検出モデル準備中",13,MUTED,false);peoplePanel.addView(peopleStatus);
        peopleInstruction=text("人数を知りたい場所を登録しましょう。",15,INK,true);peopleInstruction.setPadding(0,dp(8),0,dp(6));peoplePanel.addView(peopleInstruction);
        peopleName=new EditText(this);peopleName.setSingleLine(true);peopleName.setHint("例：プレス機前・作業エリア");peopleName.setContentDescription("人数エリア名");peoplePanel.addView(peopleName,new LinearLayout.LayoutParams(-1,dp(52)));
        peopleLinkChoice=action("組み合わせる設備：未選択",BG,INK,()->choosePeopleMachine(null));addAction(peoplePanel,peopleLinkChoice);
        peopleAdd=action("＋ 人数エリアを追加",TEAL,Color.WHITE,()->beginPeopleEdit(null));addAction(peoplePanel,peopleAdd);
        peopleSave=action("このエリアを保存",TEAL,Color.WHITE,this::savePeopleEdit);addAction(peoplePanel,peopleSave);
        peopleCancel=action("取消",BG,INK,this::cancelPeopleEdit);addAction(peoplePanel,peopleCancel);
        peopleCards=new LinearLayout(this);peopleCards.setOrientation(1);peoplePanel.addView(peopleCards);
        peopleStart=action("人数・設備の監視を開始",TEAL,Color.WHITE,()->{if(monitoring)stopMonitoring();else startMonitoring();});addAction(peoplePanel,peopleStart);
        addAction(peoplePanel,action("人数・信号灯の履歴を見る",BG,INK,()->leaveSetup(this::showHistory)));
        updatePeopleEditor();
    }

    private void beginPeopleEdit(Store.PeopleZone zone){
        if(monitoring){new AlertDialog.Builder(this).setTitle("監視を一時停止しますか？").setMessage("人数エリアの範囲を設定してから監視を再開できます。")
            .setPositiveButton("停止して設定する",(d,w)->{stopMonitoring();beginPeopleEdit(zone);}).setNegativeButton("取消",null).show();return;}
        resetZoom();editingPeople=true;editingPeopleZone=zone;peopleDraft.setEmpty();
        if(zone!=null)peopleDraft.set(zone.area);peopleDraftMachineId=zone==null?"":zone.machineId;
        peopleName.setText(zone==null?"":zone.name);drawMode=PEOPLE_DRAW;openPage(3);updatePeopleEditor();refresh();
    }

    private void updatePeopleEditor(){
        if(peoplePanel==null)return;
        peopleInstruction.setText(editingPeople?(peopleDraft.isEmpty()?"1. 左の映像をなぞり、人数を数える範囲を囲む":"2. エリア名と組み合わせる設備を選んで保存"):
            "人数を数える場所を登録し、設備とセットにできます。");
        peopleName.setVisibility(editingPeople?View.VISIBLE:View.GONE);
        peopleLinkChoice.setVisibility(editingPeople?View.VISIBLE:View.GONE);peopleLinkChoice.setText("組み合わせる設備："+peopleMachineName(peopleDraftMachineId));
        peopleAdd.setVisibility(editingPeople?View.GONE:View.VISIBLE);
        peopleSave.setVisibility(editingPeople?View.VISIBLE:View.GONE);peopleSave.setEnabled(!peopleDraft.isEmpty());
        peopleCancel.setVisibility(editingPeople?View.VISIBLE:View.GONE);
        peopleCards.setVisibility(editingPeople?View.GONE:View.VISIBLE);
        if(peopleStart!=null)peopleStart.setVisibility(!editingPeople&&!store.peopleZones.isEmpty()?View.VISIBLE:View.GONE);
    }

    private void savePeopleEdit(){
        if(!editingPeople||peopleDraft.isEmpty()){toast("監視したい場所の枠を描いてください");return;}
        String name=peopleName.getText().toString().trim();if(name.isEmpty()){peopleName.setError("エリア名を入力してください");return;}
        synchronized(store){Store.PeopleZone zone=editingPeopleZone;
            if(zone==null){zone=new Store.PeopleZone();store.peopleZones.add(zone);}
            zone.name=name;zone.area.set(peopleDraft);zone.machineId=store.machineById(peopleDraftMachineId)==null?"":peopleDraftMachineId;zone.reset();store.save();
        }
        ((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(peopleName.getWindowToken(),0);
        cancelPeopleEdit();toast("人数エリアを保存しました。監視画面から開始できます。");
    }

    private void cancelPeopleEdit(){editingPeople=false;editingPeopleZone=null;peopleDraftMachineId="";peopleDraft.setEmpty();drawMode=-2;resetZoom();updatePeopleEditor();refresh();}

    private String peopleMachineName(String id){Store.Machine machine=store.machineById(id);return machine==null?"単独表示":machine.name;}

    /** Change only the display relationship; saved count samples and monitoring remain intact. */
    private void choosePeopleMachine(Store.PeopleZone zone){
        ArrayList<String> ids=new ArrayList<>(),labels=new ArrayList<>();ids.add("");labels.add("組み合わせなし（単独表示）");
        synchronized(store){for(int i=0;i<store.machines.size();i++){Store.Machine machine=store.machines.get(i);ids.add(machine.id);labels.add((i+1)+". "+machine.name);}}
        String current=zone==null?peopleDraftMachineId:zone.machineId;int[] choice={Math.max(0,ids.indexOf(current))};
        new AlertDialog.Builder(this).setTitle("どの設備とセットで表示しますか？")
            .setSingleChoiceItems(labels.toArray(new String[0]),choice[0],(d,w)->choice[0]=w)
            .setPositiveButton("選択を保存",(d,w)->{String id=ids.get(choice[0]);
                synchronized(store){if(store.machineById(id)==null)id="";if(zone==null)peopleDraftMachineId=id;else if(store.peopleZones.contains(zone)){zone.machineId=id;store.save();}}
                updatePeopleEditor();refresh();toast("表示の組み合わせを設定しました");
            }).setNegativeButton("取消",null).show();
    }

    private String peopleLabel(Store.PeopleZone zone){return zone.current<0?(monitoring?(peopleEngineReady?"判定待ち":"検出停止"):"監視停止"):zone.current+"人";}

    private void renderPeopleCards(){
        peopleCards.removeAllViews();peopleLive.removeAllViews();
        if(store.peopleZones.isEmpty())return;
        boolean standaloneHeading=false;
        for(Store.PeopleZone zone:store.peopleZones){
            LinearLayout card=new LinearLayout(this);card.setOrientation(1);card.setPadding(dp(8),dp(7),dp(8),dp(7));card.setBackground(buttonBackground(0xffe5f1f6));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(5);peopleCards.addView(card,lp);
            LinearLayout line=new LinearLayout(this);line.setGravity(Gravity.CENTER_VERTICAL);card.addView(line);
            line.addView(text(zone.name,16,INK,true),new LinearLayout.LayoutParams(0,-2,1));line.addView(text(peopleLabel(zone),20,0xff126982,true));
            addAction(card,action("組み合わせ："+peopleMachineName(zone.machineId)+"  ›",Color.WHITE,TEAL,()->choosePeopleMachine(zone)));
            if(zone.currentSince>0)card.addView(text("人数確定："+BrowserServer.date(zone.currentSince),11,MUTED,false));
            pair(card,"枠を編集",()->beginPeopleEdit(zone),"削除",()->new AlertDialog.Builder(this).setTitle("人数エリアを削除しますか？")
                .setMessage(zone.name+" の設定と人数履歴が削除されます。")
                .setPositiveButton("削除する",(d,w)->{stopMonitoring();synchronized(store){store.delete(zone);}refresh();}).setNegativeButton("取消",null).show());
            if(store.machineById(zone.machineId)!=null)continue;
            if(!standaloneHeading){peopleLive.addView(text("単独の人数エリア",16,INK,true));standaloneHeading=true;}
            LinearLayout live=new LinearLayout(this);live.setGravity(Gravity.CENTER_VERTICAL);live.setPadding(dp(8),dp(8),dp(8),dp(8));live.setBackground(buttonBackground(0xffe5f1f6));
            LinearLayout.LayoutParams liveLp=new LinearLayout.LayoutParams(-1,-2);liveLp.bottomMargin=dp(4);peopleLive.addView(live,liveLp);
            live.addView(text(zone.name,15,INK,true),new LinearLayout.LayoutParams(0,-2,1));live.addView(text(peopleLabel(zone),20,0xff126982,true));live.setOnClickListener(v->navigate(3));
        }
    }
    private Button nav(LinearLayout bar,String label,Runnable run){
        Button item=action(label,0xff284653,Color.WHITE,run);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(48),1);
        lp.rightMargin=dp(3);bar.addView(item,lp);return item;
    }
    private void chooseNotificationMachine(){chooseNotificationMachine(false);}
    private void chooseNotificationMachine(boolean openEditor){
        String[] names=new String[store.machines.size()];
        if(names.length==0){toast("最初に設備を登録してください");return;}
        for(int i=0;i<names.length;i++)names[i]=store.machines.get(i).name;
        new AlertDialog.Builder(this).setTitle("通知する設備").setItems(names,(d,i)->{
            selected=store.machines.get(i);machines.setSelection(i);refresh();if(openEditor)rules();
        }).show();
    }
    private TextView text(String title,int size,int color,boolean bold){
        TextView value=new TextView(this);value.setText(title);value.setTextSize(size);value.setTextColor(color);
        if(bold)value.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        return value;
    }
    private android.graphics.drawable.GradientDrawable buttonBackground(int fill){
        android.graphics.drawable.GradientDrawable shape=new android.graphics.drawable.GradientDrawable();
        shape.setColor(fill);shape.setCornerRadius(dp(10));return shape;
    }
    private Button action(String title,int fill,int font,Runnable click){
        Button button=new Button(this);button.setText(title);button.setAllCaps(false);button.setTextSize(14);
        button.setTextColor(font);button.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        button.setMinHeight(0);button.setMinimumHeight(0);button.setMinWidth(0);button.setMinimumWidth(0);
        button.setPadding(dp(6),0,dp(6),0);button.setBackground(buttonBackground(fill));button.setElevation(0);button.setStateListAnimator(null);
        button.setOnClickListener(v->click.run());return button;
    }
    private void addAction(LinearLayout parent,Button button){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);button.setMinHeight(dp(48));lp.bottomMargin=dp(6);
        parent.addView(button,lp);
    }
    private LinearLayout scrollPage(FrameLayout pages){
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);pages.addView(scroll,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);content.setPadding(dp(12),dp(8),dp(12),dp(10));scroll.addView(content);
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
    private void navigate(int next){
        if(next==page)return;
        leaveSetup(()->openPage(next));
    }
    private void leaveSetup(Runnable next){
        if(editingPeople){new AlertDialog.Builder(this).setTitle("人数エリアの設定を中断しますか？").setMessage("入力中の範囲・名前は保存されません。")
            .setPositiveButton("中断する",(d,w)->{cancelPeopleEdit();next.run();}).setNegativeButton("続ける",null).show();return;}
        if(!creating){next.run();return;}
        AlertDialog.Builder dialog=new AlertDialog.Builder(this).setTitle("設備の登録を中断しますか？")
            .setMessage(selected==null?"まだ設備名と灯数の登録が完了していません。":"ここまでの設定を保存すると、後から続きの作業ができます。")
            .setNegativeButton("続ける",null).setNeutralButton("破棄する",(d,w)->{discardDraft();next.run();});
        if(selected!=null)dialog.setPositiveButton("途中まで保存",(d,w)->{saveDraft();setStage(SETUP_HOME);next.run();});
        dialog.show();
    }
    @Override public void onBackPressed(){
        if(page==1&&wizardStage!=SETUP_HOME){wizardBackAction();return;}
        if(page!=0){navigate(0);return;}
        super.onBackPressed();
    }
    private void openPage(int next){
        if(page==1&&next!=1&&drawMode!=-2)drawMode=-2;
        page=next;
        if(page!=1&&page!=3){cameraColumn.setVisibility(View.VISIBLE);resetZoom();}
        ((View)monitorPanel.getParent()).setVisibility(page==0?View.VISIBLE:View.GONE);
        setupPage.setVisibility(page==1?View.VISIBLE:View.GONE);
        notificationPage.setVisibility(page==2?View.VISIBLE:View.GONE);
        ((View)peoplePanel.getParent()).setVisibility(page==3?View.VISIBLE:View.GONE);
        homeNav.setBackground(buttonBackground(page==0?TEAL:0xff284653));
        setupNav.setBackground(buttonBackground(page==1?TEAL:0xff284653));
        notificationNav.setBackground(buttonBackground(page==2?TEAL:0xff284653));
        peopleNav.setBackground(buttonBackground(page==3?TEAL:0xff284653));
        if(page==1){if(wizardStage==AREA||wizardStage==NEW_AREA)drawMode=-1;else if(wizardStage==REGION)drawMode=wizardLamp;updateWizard(true);}
        else if(voiceReady)voice.stop();
        refresh();
    }
    private int missingRegion(Store.Machine machine){for(int i=0;i<machine.lampCount();i++)if(machine.lamps[i].isEmpty()||!machine.area.contains(machine.lamps[i]))return i;return -1;}
    private int missingReference(Store.Machine machine,boolean on){for(int i=0;i<machine.lampCount();i++)if((on?machine.on[i]:machine.off[i]).isEmpty())return i;return -1;}
    private boolean ready(Store.Machine machine){return machine!=null&&SetupGuide.ready(!machine.area.isEmpty(),missingRegion(machine),missingReference(machine,true),missingReference(machine,false));}
    private void startNewSetup(){
        if(creating){leaveSetup(this::startNewSetup);return;}
        if(monitoring){new AlertDialog.Builder(this).setTitle("監視を一時停止しますか？")
            .setMessage("新しい設備の設定中は監視を停止します。設定後に再開できます。")
            .setPositiveButton("停止して設定する",(d,w)->{stopMonitoring();beginDraft();}).setNegativeButton("取消",null).show();return;}
        beginDraft();
    }
    private void monitorSetupAction(){
        if(!store.machines.isEmpty()){
            boolean anyReady=false;for(Store.Machine machine:store.machines)anyReady|=ready(machine);
            if(!anyReady){showEquipment(selected!=null?selected:store.machines.get(0));return;}
        }
        startNewSetup();
    }
    private void beginDraft(){
        previousSelection=selected;selected=null;creating=true;draftArea.setEmpty();draftName="";draftGuesses=null;draftCount=0;singleCalibration=false;reviewingEdit=false;
        wizardStage=FIX;wizardName.setText("");wizardCount.clearCheck();openPage(1);setStage(FIX);
    }
    private void saveDraft(){
        if(!creating||selected==null)return;
        synchronized(store){store.machines.add(selected);store.save();}
        creating=false;previousSelection=null;populate();
    }
    private void discardDraft(){
        creating=false;selected=previousSelection;previousSelection=null;draftArea.setEmpty();populate();setStage(SETUP_HOME);
    }
    private void saveMachineChanges(){if(!creating)store.save();}
    private RectF setupArea(){return creating?draftArea:selected==null?null:selected.area;}
    private void startWizard(){
        if(selected==null){startNewSetup();return;}
        if(monitoring){new AlertDialog.Builder(this).setTitle("監視を一時停止しますか？").setMessage("設備の設定を進めるには監視を停止します。")
            .setPositiveButton("停止して設定する",(d,w)->{stopMonitoring();startWizard();}).setNegativeButton("取消",null).show();return;}
        stopMonitoring();singleCalibration=false;openPage(1);
        int missing=missingRegion(selected);
        int stage=SetupGuide.resumeStep(!selected.area.isEmpty(),missing,missingReference(selected,true),missingReference(selected,false));
        if(stage==REGION)wizardLamp=missing;
        setStage(stage);
    }
    private void setStage(int stage){
        wizardStage=stage;drawMode=stage==AREA||stage==NEW_AREA?-1:stage==REGION?wizardLamp:-2;
        panMode=false;if(stage!=AREA&&stage!=NEW_AREA&&stage!=REGION&&stage!=REVIEW_REGION)resetZoom();
        if(stage==NAME)wizardName.setText(draftName);
        if(stage==COUNT){if(draftCount>0)wizardCount.check(100+draftCount);else wizardCount.clearCheck();}
        if(stage==DONE&&creating&&ready(selected))saveDraft();
        wizardScroll.scrollTo(0,0);
        updateWizard(true);refresh();
    }
    private void updateWizard(boolean speak){
        if(wizardHeading==null||wizardPrimary==null)return;
        String stage="",instruction="",detail="",primary="",secondary="",tertiary="",back="";
        if(selected==null&&!creating&&wizardStage!=SETUP_HOME)wizardStage=SETUP_HOME;
        switch(wizardStage){
            case FIX:
                stage="スマホの準備";instruction="まず、スマホを縦または横向きに固定してください。";
                detail="監視したい信号灯が映像内にはっきり見える位置に置きます。";primary="固定しました";back="中止";break;
            case NEW_AREA:
                stage="設備を囲む";instruction="次に、信号灯を囲みましょう。";
                detail="カメラ映像で、信号灯全体が入るように対角線を指でなぞります。";
                if(!draftArea.isEmpty())primary="この枠で次へ";
                back="戻る";break;
            case NAME:
                stage="設備の名前";instruction="この設備の名前を教えてください。";
                detail="あとから見てすぐ分かる名前を入力します。";primary="次へ";back="戻る";break;
            case COUNT:
                stage="信号灯の段数";instruction="信号灯は何段ありますか？";
                detail="色が同じ段も1段ずつ数えてください。";primary="次へ";back="戻る";break;
            case AREA:
                stage="設備の範囲";instruction="設備の信号灯全体を囲んでください。";detail="映像の設備を左上から右下へ指でなぞります。";
                back="戻る";break;
            case AUTO_REGION:
                stage="ランプ位置の認識";instruction="ランプをすべて点灯してください。";
                detail="光っている位置を自動で探します。全部を同時に点灯できない場合は、位置を1段ずつ指定できます。";
                primary="位置を自動認識する";secondary="手動で囲む";back="戻る";break;
            case REVIEW_REGION:
                stage="ランプ位置の確認";instruction="ランプの位置は合っていますか？";
                detail="番号と推定色付きの枠を表示しました。合っていれば次へ。違う枠をタップすると拡大・移動して修正できます。";
                if(draftGuesses!=null){StringBuilder summary=new StringBuilder();for(int i=0;i<draftGuesses.length;i++){if(i>0)summary.append("  ");summary.append(i+1).append(' ').append(draftGuesses[i]==null?"不明":draftGuesses[i]);}detail=summary+"\n"+detail;}
                primary="この位置で次へ";secondary="修正する段を選ぶ";tertiary="もう一度認識する";back="戻る";break;
            case REGION:
                stage="ランプ位置";
                instruction="上から "+(wizardLamp+1)+"段目を囲んでください。";
                detail=selected.lampCount()+"段中 "+(wizardLamp+1)+"段目。＋で拡大。枠の内側を動かして、角を引くと位置を調整できます。";
                if(!selected.lamps[wizardLamp].isEmpty()&&selected.area.contains(selected.lamps[wizardLamp]))primary=reviewingEdit?"この枠で確認へ":"この枠で次へ";
                back="戻る";break;
            case COLOR:
            case ON:
                stage="点灯の見本";
                if(singleCalibration){int lamp=missingReference(selected,true);instruction=lamp<0?"点灯の登録が完了しました。":"上から "+(lamp+1)+"段目を点灯してください。";
                    detail="光っている色を自動で読み取り、点灯した状態を覚えます。";primary=lamp<0?"次へ":"点灯しました";secondary="すべて点灯して登録";}
                else{instruction="ランプをすべて点灯してください。";detail="点灯した色を自動で認識し、見本を登録します。全部を同時に点灯できない場合は1段ずつ登録できます。";
                    primary="すべて点灯しました";secondary="1段ずつ登録する";}
                tertiary="あとで登録する";back="戻る";break;
            case OFF:
                stage="消灯の見本";
                if(singleCalibration){int lamp=missingReference(selected,false);instruction=lamp<0?"消灯の登録が完了しました。":"上から "+(lamp+1)+"段目を消灯してください。";
                    detail="消えた状態を覚えます。";primary=lamp<0?"完了":"消灯しました";secondary="すべて消灯して登録";}
                else{instruction="最後に、ランプをすべて消灯してください。";detail="消えた状態を覚えると、点灯・消灯・点滅を区別できるようになります。";
                    primary="すべて消灯しました";secondary="1段ずつ登録する";}
                tertiary="あとで登録する";back="戻る";break;
            case DONE:
                stage="設定完了";instruction=ready(selected)?selected.name+" の準備ができました！":"設備の範囲を登録しました。";
                detail=ready(selected)?"監視を開始できます。別の設備があれば続けて登録しましょう。":"監視の前に、点灯と消灯の見本を登録してください。";
                primary=ready(selected)?"監視を開始する":"設定を続ける";secondary="次の設備を登録";tertiary="設備一覧へ";back="戻る";break;
            default:
                stage="設備";instruction=selected==null?"監視する設備を登録しましょう。":selected.name;
                detail=selected==null?"画面と音声で順番に案内します。":(ready(selected)?"監視の準備ができています。":"まだ設定が途中です。続きから再開できます。");
                primary=selected==null||ready(selected)?"設備を追加する":"設定を続ける";
                secondary=selected==null?"":"設定を確認・変更";tertiary=selected==null?"":ready(selected)?"全設備の見本を追加":"別の設備を追加";break;
        }
        int number=stepNumber(wizardStage);wizardHeading.setText(number==0?stage:number+" / "+TOTAL_STEPS+"  "+stage);
        wizardProgress.setVisibility(number==0?View.GONE:View.VISIBLE);wizardProgress.setProgress(number);
        wizardInstruction.setText(instruction);wizardDetail.setText(detail);
        machines.setVisibility(wizardStage==SETUP_HOME&&!store.machines.isEmpty()?View.VISIBLE:View.GONE);
        wizardName.setVisibility(wizardStage==NAME?View.VISIBLE:View.GONE);wizardCount.setVisibility(wizardStage==COUNT?View.VISIBLE:View.GONE);
        setWizardButton(wizardPrimary,primary);setWizardButton(wizardSecondary,secondary);setWizardButton(wizardTertiary,tertiary);setWizardButton(wizardBack,back);
        boolean canManage=wizardStage==SETUP_HOME&&!store.machines.isEmpty();manageEquipmentButton.setVisibility(canManage?View.VISIBLE:View.GONE);
        wizardActions.setVisibility(tertiary.isEmpty()&&!canManage?View.GONE:View.VISIBLE);
        voiceButton.setText(!voiceAvailable?"音声なし":voiceEnabled?"音声 ON":"音声 OFF");
        voiceRepeat.setEnabled(voiceEnabled&&voiceReady);
        voiceRepeat.setAlpha(voiceEnabled&&voiceReady?1f:.45f);
        if(speak&&page==1)speakInstruction(instruction+" "+detail);
    }
    private void setWizardButton(Button button,String label){button.setText(label);button.setVisibility(label.isEmpty()?View.GONE:View.VISIBLE);}
    private void wizardPrimaryAction(){
        switch(wizardStage){
            case FIX:if(latest==null){retryCamera();return;}setStage(NEW_AREA);break;
            case NEW_AREA:if(!draftArea.isEmpty())setStage(NAME);break;
            case NAME:
                draftName=wizardName.getText().toString().trim();if(draftName.isEmpty()){wizardName.setError("設備の名前を入力してください");return;}
                ((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(wizardName.getWindowToken(),0);setStage(COUNT);break;
            case COUNT:
                draftCount=wizardCount.getCheckedRadioButtonId()-100;
                if(draftCount<1||draftCount>5){toast("段数を選んでください");return;}
                if(selected==null||selected.lampCount()!=draftCount){String[] defaults=Arrays.copyOf(new String[]{"赤","黄","緑","青","白"},draftCount);selected=new Store.Machine(defaults);draftGuesses=null;}
                selected.name=draftName;selected.area.set(draftArea);wizardLamp=0;setStage(AUTO_REGION);break;
            case AUTO_REGION:suggestLampPositions();break;
            case REVIEW_REGION:singleCalibration=false;setStage(COLOR);break;
            case REGION:if(reviewingEdit){reviewingEdit=false;resetZoom();setStage(REVIEW_REGION);}else afterDraw();break;
            case COLOR:case ON:captureGuidedSample(true);break;
            case OFF:captureGuidedSample(false);break;
            case DONE:if(ready(selected))startMonitoring();else startWizard();break;
            default:if(selected==null||ready(selected))startNewSetup();else startWizard();
        }
    }
    private void wizardSecondaryAction(){
        switch(wizardStage){
            case AUTO_REGION:reviewingEdit=false;wizardLamp=0;setStage(REGION);break;
            case REVIEW_REGION:
                String[] choices=new String[selected.lampCount()];for(int i=0;i<choices.length;i++)choices[i]=(i+1)+"段目"+(draftGuesses!=null&&draftGuesses[i]!=null?"  "+draftGuesses[i]:"");
                new AlertDialog.Builder(this).setTitle("修正するランプを選ぶ").setItems(choices,(d,i)->editCandidate(i)).setNegativeButton("取消",null).show();break;
            case COLOR:case ON:case OFF:singleCalibration=!singleCalibration;updateWizard(true);wizardScroll.scrollTo(0,0);break;
            case DONE:if(creating)saveDraft();startNewSetup();break;
            default:if(selected!=null)editEquipmentMenu();else startNewSetup();
        }
    }
    private void wizardTertiaryAction(){
        if(wizardStage==REVIEW_REGION){setStage(AUTO_REGION);return;}
        if(wizardStage==COLOR||wizardStage==ON||wizardStage==OFF){
            new AlertDialog.Builder(this).setTitle("途中まで保存しますか？").setMessage("点灯と消灯の見本がそろうまで、この設備の監視は開始できません。後から設定を続けられます。")
                .setPositiveButton("保存する",(d,w)->{saveDraft();setStage(SETUP_HOME);}).setNegativeButton("続ける",null).show();
        }else if(wizardStage==DONE){saveDraft();setStage(SETUP_HOME);}
        else if(wizardStage==SETUP_HOME&&selected!=null&&!ready(selected))startNewSetup();else allCalibrationDialog();
    }
    private void wizardBackAction(){
        switch(wizardStage){
            case FIX:leaveSetup(()->openPage(0));break;
            case NEW_AREA:setStage(FIX);break;
            case NAME:draftName=wizardName.getText().toString();setStage(NEW_AREA);break;
            case COUNT:setStage(NAME);break;
            case AUTO_REGION:setStage(COUNT);break;
            case REVIEW_REGION:setStage(AUTO_REGION);break;
            case AREA:setStage(SETUP_HOME);break;
            case REGION:if(reviewingEdit){reviewingEdit=false;resetZoom();setStage(REVIEW_REGION);}else if(wizardLamp>0){wizardLamp--;setStage(REGION);}else setStage(creating?AUTO_REGION:AREA);break;
            case COLOR:wizardLamp=selected.lampCount()-1;setStage(REGION);break;
            case ON:wizardLamp=selected.lampCount()-1;setStage(REGION);break;
            case OFF:singleCalibration=false;setStage(COLOR);break;
            default:setStage(SETUP_HOME);
        }
    }
    private void afterDraw(){
        if(page==1&&wizardStage==NEW_AREA){setStage(NAME);}
        else if(page==1&&wizardStage==AREA){wizardLamp=0;setStage(REGION);}
        else if(page==1&&wizardStage==REGION){int next=SetupGuide.afterRegion(wizardLamp,selected.lampCount());if(next==REGION)wizardLamp++;else singleCalibration=false;setStage(next);}
        else{drawMode=-2;refresh();}
    }
    private static float[] coordinates(RectF rect){return new float[]{rect.left,rect.top,rect.right,rect.bottom};}
    private void changeZoom(float amount){
        if(zoomScale<=1&&amount>0){RectF area=editingPeople?peopleDraft:setupArea();if(area!=null&&!area.isEmpty()){zoomX=area.centerX();zoomY=area.centerY();}}
        zoomScale=Math.max(1f,Math.min(4f,zoomScale+amount));
        if(zoomScale==1f){zoomX=.5f;zoomY=.5f;panMode=false;}
        applyZoom();refresh();
    }
    private void resetZoom(){zoomScale=1;zoomX=.5f;zoomY=.5f;panMode=false;applyZoom();}
    private void applyZoom(){
        if(preview==null||overlay==null)return;
        float w=preview.getWidth(),h=preview.getHeight();
        if(w<=0||h<=0)return;
        float margin=(1-1/zoomScale)/2;zoomX=Math.max(.5f-margin,Math.min(.5f+margin,zoomX));zoomY=Math.max(.5f-margin,Math.min(.5f+margin,zoomY));
        for(View view:new View[]{preview,overlay}){
            view.setPivotX(w/2);view.setPivotY(h/2);view.setScaleX(zoomScale);view.setScaleY(zoomScale);
            view.setTranslationX((.5f-zoomX)*w*zoomScale);view.setTranslationY((.5f-zoomY)*h*zoomScale);
        }
    }
    private static final class PreviewPixels {
        final int width,height;
        final int[] pixels;
        PreviewPixels(Bitmap bitmap){width=bitmap.getWidth();height=bitmap.getHeight();pixels=new int[width*height];bitmap.getPixels(pixels,0,width,0,0,width,height);bitmap.recycle();}
    }
    private PreviewPixels previewPixels(){
        if(!preview.isAvailable()||preview.getWidth()==0||preview.getHeight()==0)return null;
        int width=Math.min(480,preview.getWidth()),height=Math.max(1,width*preview.getHeight()/preview.getWidth());
        try{Bitmap bitmap=preview.getBitmap(width,height);return bitmap==null?null:new PreviewPixels(bitmap);}catch(RuntimeException unavailable){return null;}
    }
    private void suggestLampPositions(){
        if(latest==null||SystemClock.elapsedRealtime()-lastFrame>2000){retryCamera();return;}
        PreviewPixels frame=previewPixels();
        float[][] candidates=frame==null?null:LampLocator.locate(frame.pixels,frame.width,frame.height,coordinates(selected.area),selected.lampCount());
        if(candidates==null){new AlertDialog.Builder(this).setTitle("ランプの位置を認識できませんでした")
            .setMessage("信号灯がすべて点灯しているか、設備の枠に信号灯全体が入っているかを確認してください。")
            .setPositiveButton("もう一度試す",null).setNegativeButton("1段ずつ囲む",(d,w)->{wizardLamp=0;setStage(REGION);}).show();return;}
        draftGuesses=new String[candidates.length];
        for(int i=0;i<candidates.length;i++){
            float[] c=candidates[i];RectF rect=new RectF(c[0],c[1],c[2],c[3]);
            if(!selected.lamps[i].equals(rect)){selected.lamps[i].set(rect);selected.on[i].clear();selected.off[i].clear();}
            draftGuesses[i]=LampLocator.color(frame.pixels,frame.width,frame.height,c);
            if(draftGuesses[i]!=null)selected.colors[i]=draftGuesses[i];
        }
        setStage(REVIEW_REGION);
    }
    private void editCandidate(int lamp){reviewingEdit=true;wizardLamp=lamp;zoomX=selected.lamps[lamp].centerX();zoomY=selected.lamps[lamp].centerY();zoomScale=Math.max(2,zoomScale);applyZoom();setStage(REGION);}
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
        String[] options={"設備名・灯色を変更","設備範囲・発光面を設定し直す","発光面を個別に修正","点灯色を自動推定","点灯見本を追加","消灯見本を追加","個別の灯を校正","判定が違う場合：見本を登録し直す","設備を削除"};
        new AlertDialog.Builder(this).setTitle(selected.name).setItems(options,(d,i)->{
            switch(i){
                case 0:configureMachine(selected);break;
                case 1:stopMonitoring();setStage(AREA);break;
                case 2:chooseLampRegion();break;
                case 3:suggestColors();break;
                case 4:bulkCalibration(true,false,null);break;
                case 5:bulkCalibration(false,false,null);break;
                case 6:calibration();break;
                case 7:retrainMachine();break;
                case 8:deleteSelectedMachine();break;
            }
        }).show();
    }
    private void retrainMachine(){
        Store.Machine target=selected;if(target==null)return;
        new AlertDialog.Builder(this).setTitle("点灯・消灯の見本を登録し直しますか？")
            .setMessage("設備名、ランプの位置、履歴、通知条件を保持し、画面に映る位置から点灯と消灯を新しく覚えます。監視を一時停止します。")
            .setPositiveButton("見本を登録し直す",(d,w)->{
                stopMonitoring();synchronized(store){target.previewSamples=true;for(int i=0;i<target.lampCount();i++){target.on[i].clear();target.off[i].clear();}store.save();}
                singleCalibration=false;startWizard();
            }).setNegativeButton("取消",null).show();
    }
    private void initVoice(){
        voiceEnabled=getPreferences(MODE_PRIVATE).getBoolean("voiceEnabled",true);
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
        getPreferences(MODE_PRIVATE).edit().putBoolean("voiceEnabled",voiceEnabled).apply();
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
        PreviewPixels display=previewPixels();
        synchronized(store){
            editable=store.history(target.id,1).isEmpty()&&target.rules.isEmpty();
            byte[] frame=latest;
            for(int i=0;i<target.lampCount();i++){
                float[] f=feature(target,frame,display,target.lamps[i]);
                String guess=display==null?FrameFeatures.suggestColor(f):LampLocator.color(display.pixels,display.width,display.height,coordinates(target.lamps[i]));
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
        stopMonitoring();int i=n/2;float[] f=feature(selected,latest,previewPixels(),selected.lamps[i]);if(f==null){toast("先に灯の発光面を指定してください");return;}if(n%2==0)selected.off[i].add(f);else selected.on[i].add(f);store.save();refresh();toast("見本を保存しました");
    }).show();}
    private static final class CalibrationSample {
        Store.Machine machine;int lamp;float[] values;
        CalibrationSample(Store.Machine machine,int lamp,float[] values){this.machine=machine;this.lamp=lamp;this.values=values;}
    }
    private void bulkCalibration(boolean on,boolean all,Runnable after){
        if(latest==null){toast("カメラ画像を確認してください");return;}
        if(!all&&selected==null){toast("設備を選択してください");return;}
        stopMonitoring();byte[] frame=latest;PreviewPixels display=previewPixels();ArrayList<CalibrationSample> samples=new ArrayList<>();int skipped=0;
        synchronized(store){
            for(Store.Machine m:store.machines){
                if(!all&&m!=selected)continue;
                for(int i=0;i<m.lampCount();i++){
                    float[] f=feature(m,frame,display,m.lamps[i]);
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
    private void manageEquipment(){
        if(store.machines.isEmpty())return;
        new AlertDialog.Builder(this).setTitle("登録済みの設備を管理")
            .setItems(new String[]{"選択した設備を削除","登録済み設備をすべて削除"},(d,i)->{
                if(i==0){deleteSelectedMachine();return;}
                new AlertDialog.Builder(this).setTitle("全設備を削除しますか？")
                    .setMessage(store.machines.size()+"台の設定・校正見本・通知ルール・変化履歴をすべて削除します。")
                    .setPositiveButton("すべて削除する",(dd,w)->{
                        stopMonitoring();for(Store.Machine machine:new ArrayList<>(store.machines))store.delete(machine);
                        selected=null;drawMode=-2;populate();setStage(SETUP_HOME);openPage(0);
                    }).setNegativeButton("取消",null).show();
            }).setNegativeButton("閉じる",null).show();
    }
    private void captureGuidedSample(boolean on){
        Store.Machine target=selected;
        if(target==null||latest==null||SystemClock.elapsedRealtime()-lastFrame>2000){retryCamera();return;}
        int first=singleCalibration?missingReference(target,on):0;
        if(first<0){singleCalibration=false;setStage(on?OFF:DONE);return;}
        int end=singleCalibration?first+1:target.lampCount();
        ArrayList<CalibrationSample> samples=new ArrayList<>();byte[] frame=latest;PreviewPixels display=previewPixels();
        for(int lamp=first;lamp<end;lamp++){
            float[] values=feature(target,frame,display,target.lamps[lamp]);
            if(values==null||!target.area.contains(target.lamps[lamp])){wizardLamp=lamp;setStage(REGION);toast("先にこの段の光る部分を囲んでください");return;}
            if(!Detector.distinctSample(values,on?target.off[lamp]:target.on[lamp])){
                new AlertDialog.Builder(this).setTitle((lamp+1)+"段目の明るさが似ています")
                    .setMessage("前に登録した"+(on?"消灯":"点灯")+"の見本とほとんど同じです。ランプの状態と枠を確認して、もう一度撮影してください。異なる状態を区別できる見本が必要です。")
                    .setPositiveButton("確認する",null).show();return;
            }
            samples.add(new CalibrationSample(target,lamp,values));
        }
        if(!on){
            String scope=singleCalibration?"上から "+(first+1)+"段目":"すべてのランプ";
            new AlertDialog.Builder(this).setTitle("消灯した状態を保存")
                .setMessage(scope+"が消えていることを確認しましたか？")
                .setPositiveButton("確認して保存",(d,w)->finishGuidedSample(target,samples,false,null))
                .setNegativeButton("撮り直す",null).show();return;
        }
        boolean canChange=creating||(store.history(target.id,1).isEmpty()&&target.rules.isEmpty());
        LinearLayout fields=form();fields.addView(text("点灯した画像から色を認識しました。色を確認して、違う場合は選び直してください。",15,INK,false));
        Spinner[] pickers=new Spinner[samples.size()];
        String[] options=new String[Detector.PALETTE.length+1];options[0]="色を選んでください";System.arraycopy(Detector.PALETTE,0,options,1,Detector.PALETTE.length);
        for(int i=0;i<samples.size();i++){
            CalibrationSample sample=samples.get(i);String guess=display==null?FrameFeatures.suggestColor(sample.values):LampLocator.color(display.pixels,display.width,display.height,coordinates(target.lamps[sample.lamp]));
            LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);fields.addView(row,new LinearLayout.LayoutParams(-1,dp(52)));
            View swatch=new View(this);swatch.setBackground(buttonBackground(Color.parseColor(Detector.colorHex(guess==null?target.colors[sample.lamp]:guess))));
            row.addView(swatch,new LinearLayout.LayoutParams(dp(22),dp(22)));
            TextView label=text("  "+(sample.lamp+1)+"段目\n"+(guess==null?"認識できませんでした":"認識："+guess),13,INK,true);row.addView(label,new LinearLayout.LayoutParams(0,-2,1));
            Spinner picker=new Spinner(this);picker.setContentDescription((sample.lamp+1)+"段目の色");
            picker.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,options));
            picker.setSelection(canChange?(guess==null?0:Detector.colorIndex(guess)+1):Detector.colorIndex(target.colors[sample.lamp])+1);picker.setEnabled(canChange);
            picker.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
                public void onItemSelected(AdapterView<?> p,View v,int pos,long id){swatch.setBackground(buttonBackground(pos==0?BG:Color.parseColor(Detector.colorHex(options[pos]))));}
                public void onNothingSelected(AdapterView<?> p){}
            });
            pickers[i]=picker;row.addView(picker,new LinearLayout.LayoutParams(0,dp(48),1));
        }
        if(!canChange)fields.addView(text("履歴・通知があるため、登録済みの色名を使用します。",13,MUTED,false));
        ScrollView scroll=new ScrollView(this);scroll.addView(fields);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("点灯色と見本を確認").setView(scroll)
            .setPositiveButton("確認して保存",null).setNegativeButton("撮り直す",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String[] colors=new String[pickers.length];
            for(int i=0;i<pickers.length;i++){
                int index=pickers[i].getSelectedItemPosition();if(index<=0){toast((samples.get(i).lamp+1)+"段目の色を選んでください");return;}
                colors[i]=options[index];
            }
            dialog.dismiss();finishGuidedSample(target,samples,true,canChange?colors:null);
        }));dialog.show();
    }
    private void finishGuidedSample(Store.Machine target,List<CalibrationSample> samples,boolean on,String[] colors){
        synchronized(store){
            for(int i=0;i<samples.size();i++){
                CalibrationSample sample=samples.get(i);
                if(colors!=null)target.colors[sample.lamp]=colors[i];
                (on?target.on[sample.lamp]:target.off[sample.lamp]).add(sample.values);
            }
            saveMachineChanges();
        }
        if(missingReference(target,on)<0){singleCalibration=false;setStage(on?OFF:DONE);}
        else setStage(on?ON:OFF);
    }
    private void startMonitoring(){
        if(camera==null||latest==null){retryCamera();return;}
        if(orientationNeedsCheck){
            final int confirmedRotation=displayRotation;
            new AlertDialog.Builder(this).setTitle("監視範囲を確認してください")
                .setMessage("端末の向きが変わりました。設備と人数エリアの枠が実物と一致しているか確認してください。ずれている場合は設定で調整してください。")
                .setPositiveButton("確認して開始",(d,w)->{if(displayRotation==confirmedRotation){orientationNeedsCheck=false;startMonitoring();}})
                .setNegativeButton("取消",null).show();return;
        }
        synchronized(store){
            boolean anyReady=false;previewAnalysis=false;for(Store.Machine m:store.machines)if(ready(m)){anyReady=true;previewAnalysis|=m.previewSamples;}
            monitorPeople=!store.peopleZones.isEmpty();
            if(!anyReady&&(!monitorPeople||!peopleEngineReady)){if(!store.peopleZones.isEmpty()){openPage(3);toast(peopleEngineStatus);return;}openPage(1);startWizard();return;}
            for(Store.Machine m:store.machines)m.reset();
            for(Store.PeopleZone zone:store.peopleZones)zone.reset();detectedPeople=Collections.emptyList();lastPeopleFrame=0;
        }
        generation++;monitoring=true;store.heartbeat(System.currentTimeMillis());lastFrame=SystemClock.elapsedRealtime();drawMode=-2;
        wizardStage=SETUP_HOME;openPage(0);
    }
    private void stopMonitoring(){if(!monitoring)return;monitoring=false;monitorPeople=false;generation++;synchronized(store){long end=System.currentTimeMillis();for(Store.Machine m:store.machines){if(m.current>=0)store.record(m,-1,end);m.reset();}for(Store.PeopleZone zone:store.peopleZones){if(zone.current>=0)store.record(zone,-1,end);zone.reset();}detectedPeople=Collections.emptyList();}refresh();}
    void refresh(){
        if(status==null||machineCards==null||notificationResult==null)return;
        int readyCount=0,total,zoneCount;
        synchronized(store){
            total=store.machines.size();
            StringBuilder cardKey=new StringBuilder();
            for(Store.Machine m:store.machines){if(ready(m))readyCount++;cardKey.append(m.id).append(m.name).append(m.current).append(m.currentSince).append(ready(m)).append(Arrays.toString(m.latestLamps));for(String color:m.colors)cardKey.append(color);}
            for(Store.PeopleZone zone:store.peopleZones)cardKey.append(zone.id).append(zone.machineId).append(zone.name).append(zone.current).append(zone.currentSince);
            cardKey.append(monitoring).append(selected==null?"":selected.id);
            if(!cardKey.toString().equals(lastCardKey)){lastCardKey=cardKey.toString();renderCards();}
            zoneCount=store.peopleZones.size();StringBuilder peopleKey=new StringBuilder();peopleKey.append(monitoring);
            for(Store.PeopleZone zone:store.peopleZones)peopleKey.append(zone.id).append(zone.name).append(zone.machineId).append(peopleMachineName(zone.machineId)).append(zone.current).append(zone.currentSince);
            if(!peopleKey.toString().equals(lastPeopleKey)){lastPeopleKey=peopleKey.toString();renderPeopleCards();}
        }
        peopleStatus.setText(peopleEngineStatus);
        peopleStart.setText(monitoring?"監視を停止":"人数・設備の監視を開始");peopleStart.setVisibility(!editingPeople&&zoneCount>0?View.VISIBLE:View.GONE);
        status.setText(monitoring?"● 監視中\n"+readyCount+"台 / "+(monitorPeople&&peopleEngineReady?zoneCount:0)+"エリア":"○ 監視停止");
        String monitorTitle=monitoring?"監視を停止":"監視を開始";
        if(!monitorTitle.contentEquals(monitorButton.getText())){monitorButton.setText(monitorTitle);monitorButton.setBackground(buttonBackground(monitoring?0xffb94536:TEAL));}
        monitorButton.setVisibility(readyCount>0||zoneCount>0?View.VISIBLE:View.GONE);
        String registerLabel=total==0?"はじめての設定を開始":readyCount==0?"設定の続きを開く":"＋ 別の設備を追加する";
        if(!registerLabel.contentEquals(registerButton.getText())){registerButton.setText(registerLabel);registerButton.setBackground(buttonBackground(readyCount==0?TEAL:BG));registerButton.setTextColor(readyCount==0?Color.WHITE:INK);}
        boolean editPage=editingPeople||page==1&&(wizardStage==AREA||wizardStage==NEW_AREA||wizardStage==REGION||wizardStage==REVIEW_REGION);
        zoomControls.setVisibility(editPage?View.VISIBLE:View.GONE);zoomOut.setEnabled(zoomScale>1);zoomIn.setEnabled(zoomScale<4);zoomPan.setEnabled(zoomScale>1);
        zoomOut.setAlpha(zoomOut.isEnabled()?1f:.45f);zoomIn.setAlpha(zoomIn.isEnabled()?1f:.45f);zoomPan.setAlpha(zoomPan.isEnabled()?1f:.45f);
        zoomPan.setText(panMode?"固定":"移動");
        if(latest==null){guidance.setText("カメラ映像を待っています。必要ならカメラを許可してください。");}
        else if(panMode)guidance.setText("指で映像を移動　「固定」で枠を調整");
        else if(drawMode==PEOPLE_DRAW)guidance.setText("人数を数える範囲を指で囲む  ↘");
        else if(drawMode!=-2)guidance.setText(drawMode==-1?"信号灯全体を指で囲む  ↘":"上から "+(drawMode+1)+"段目の光る部分を指で囲む");
        else if(page==1)guidance.setText("カメラ映像　画面の案内に沿って進んでください");
        else if(monitoring)guidance.setText("監視中　カメラを動かさないでください");
        else if(orientationNeedsCheck)guidance.setText("端末の向き変更後は枠を確認して監視を再開してください。");
        else guidance.setText(total==0?"映像内の設備を登録しましょう。":"監視の準備ができたら開始ボタンを押してください。");
        monitorSummary.setText(total==0&&zoneCount==0?"初回セットアップ":total+"台登録  •  "+readyCount+"台準備完了  •  "+zoneCount+"人数エリア"+(readyCount<total?"  •  "+(total-readyCount)+"台設定途中":""));
        monitorEmpty.setText(total==0&&zoneCount==0?"信号灯または人数を監視したい場所を登録しましょう。":"");
        monitorEmpty.setVisibility(total==0&&zoneCount==0?View.VISIBLE:View.GONE);
        String browserUrl=server==null?"Wi-Fi 接続待ち":server.address();
        if(!browserUrl.contentEquals(url.getText()))url.setText(browserUrl);
        notificationChoose.setText(selected==null||creating?"通知したい設備を選ぶ":selected.name+"　変更");
        notificationRuleButton.setEnabled(total>0);
        addressBookButton.setText("宛先一覧（"+store.recipientDirectory.addresses().size()+"件）");
        boolean connected=mailer.configured();
        String sendStatus=(connected?"Gmail設定済み":"Gmail未設定")+" ・ "+(mailer.enabled?"自動送信 ON":"自動送信 OFF");
        if(!sendStatus.contentEquals(notificationStatusBadge.getText())){notificationStatusBadge.setText(sendStatus);notificationStatusBadge.setTextColor(mailer.enabled?TEAL:MUTED);notificationStatusBadge.setBackground(buttonBackground(mailer.enabled?0xffdcefeb:Color.WHITE));}
        notificationResult.setText(mailer.result);
        String autoLabel=mailer.enabled?"自動通知を停止する":"自動通知を有効にする";
        if(!autoLabel.contentEquals(notificationAutoButton.getText())){
            notificationAutoButton.setText(autoLabel);notificationAutoButton.setBackground(buttonBackground(mailer.enabled?0xffa7372a:TEAL));
        }
        if(page==2)refreshRuleList();
        overlay.invalidate();
    }
    private void refreshRuleList(){
        synchronized(store){
            StringBuilder signature=new StringBuilder();int count=0;
            for(Store.Machine machine:store.machines){
                signature.append(machine.id).append(machine.name).append(Arrays.toString(machine.colors));
                ArrayList<Integer> states=new ArrayList<>(machine.rules.keySet());Collections.sort(states);
                for(int state:states){Store.Rule rule=machine.rules.get(state);signature.append('|').append(state).append('|').append(rule.recipients).append('|').append(rule.subject).append('|').append(rule.body);count++;}
            }
            String key=signature.toString();if(key.equals(lastRuleKey))return;lastRuleKey=key;
            ruleCount.setText("登録済み "+count+"件");ruleList.removeAllViews();
            if(count==0){
                LinearLayout empty=new LinearLayout(this);empty.setOrientation(1);empty.setGravity(Gravity.CENTER);empty.setPadding(dp(16),dp(24),dp(16),dp(24));empty.setBackground(buttonBackground(BG));
                TextView title=text("通知条件がまだありません",18,INK,true);title.setGravity(Gravity.CENTER);empty.addView(title);
                TextView note=text(store.machines.isEmpty()?"まず監視する設備を登録しましょう。":"左の「通知条件を追加」から、知らせたい状態を設定してください。",14,MUTED,false);note.setGravity(Gravity.CENTER);note.setPadding(0,dp(6),0,0);empty.addView(note);
                ruleList.addView(empty,new LinearLayout.LayoutParams(-1,-2));return;
            }
            for(Store.Machine machine:store.machines){
                if(machine.rules.isEmpty())continue;
                ArrayList<Integer> states=new ArrayList<>(machine.rules.keySet());Collections.sort(states);
                for(int state:states)ruleList.addView(ruleCard(machine,state,machine.rules.get(state)));
            }
        }
    }
    private View ruleCard(Store.Machine machine,int state,Store.Rule rule){
        LinearLayout card=new LinearLayout(this);card.setGravity(Gravity.CENTER_VERTICAL);card.setPadding(dp(8),dp(6),dp(8),dp(6));card.setBackground(buttonBackground(BG));
        LinearLayout.LayoutParams cardParams=new LinearLayout.LayoutParams(-1,-2);cardParams.bottomMargin=dp(6);card.setLayoutParams(cardParams);
        SignalTowerView tower=new SignalTowerView(this,machine.colors,new NotificationCondition(machine.lampCount(),state).states());
        card.addView(tower,new LinearLayout.LayoutParams(dp(64),dp(Math.max(72,machine.lampCount()*20+10))));
        LinearLayout details=new LinearLayout(this);details.setOrientation(1);details.setPadding(dp(8),0,0,0);card.addView(details,new LinearLayout.LayoutParams(0,-2,1));
        details.addView(text(machine.name,15,TEAL,true));
        details.addView(text(machine.label(state),14,INK,true));
        String subject=rule.subject,recipients=rule.recipients;
        try{MailMessage message=MailMessage.create(machine.name,state,machine.label(state),rule.recipients,rule.subject,rule.body);subject=message.subject;recipients=android.text.TextUtils.join("、",message.recipients);}catch(IllegalArgumentException ignored){}
        TextView recipientText=text("宛先  "+(recipients.trim().isEmpty()?"未設定":recipients),12,MUTED,false);recipientText.setPadding(0,dp(4),0,0);recipientText.setMaxLines(2);recipientText.setEllipsize(android.text.TextUtils.TruncateAt.END);details.addView(recipientText);
        TextView subjectText=text("件名  "+subject,12,MUTED,false);subjectText.setMaxLines(2);subjectText.setEllipsize(android.text.TextUtils.TruncateAt.END);details.addView(subjectText);
        Button edit=action("編集",Color.WHITE,TEAL,()->editRule(machine,state));LinearLayout.LayoutParams editSize=new LinearLayout.LayoutParams(dp(64),dp(48));editSize.leftMargin=dp(8);card.addView(edit,editSize);
        card.setOnClickListener(v->editRule(machine,state));return card;
    }
    private void renderCards(){
        machineCards.removeAllViews();
        for(Store.Machine m:store.machines){
            LinearLayout card=new LinearLayout(this);card.setOrientation(1);card.setPadding(dp(7),dp(5),dp(7),dp(5));
            card.setBackground(buttonBackground(m==selected?0xffdcefeb:BG));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(4);machineCards.addView(card,lp);
            LinearLayout heading=new LinearLayout(this);heading.setGravity(Gravity.CENTER_VERTICAL);card.addView(heading);
            TextView name=text((store.machines.indexOf(m)+1)+"  "+m.name,16,INK,true);heading.addView(name,new LinearLayout.LayoutParams(0,-2,1));
            String detail=!ready(m)?"設定途中 ›":!monitoring?"準備完了 ›":m.current<0?"判定中 ›":"監視中 ›";
            heading.addView(text(detail,11,!ready(m)?0xffa35e13:TEAL,true));
            LinearLayout chips=new LinearLayout(this);card.addView(chips,new LinearLayout.LayoutParams(-1,-2));
            for(int i=0;i<m.lampCount();i++){
                int state=m.latestLamps[i];
                int color=Color.parseColor(Detector.colorHex(m.colors[i]));
                String symbol=state==Detector.ON?"●":state==Detector.BLINK?"◉":state==Detector.OFF?"○":"—";
                int chipFont=state==Detector.ON&&(.299*Color.red(color)+.587*Color.green(color)+.114*Color.blue(color)<125)?Color.WHITE:state==Detector.OFF||state<0?MUTED:INK;
                TextView chip=text((i+1)+" "+m.colors[i]+"\n"+symbol+" "+(state<0?"待機":Detector.STATES[state]),12,chipFont,true);
                chip.setGravity(Gravity.CENTER);chip.setPadding(0,dp(4),0,dp(3));
                android.graphics.drawable.GradientDrawable bg=buttonBackground(state==Detector.OFF||state<0?0xfff7f9fa:state==Detector.ON?color:0xffe5f1f5);
                bg.setStroke(dp(1),color==Color.WHITE?0xff8092a0:color);
                chip.setBackground(bg);chip.setContentDescription(m.lampLabel(i)+" "+(state<0?"判定待ち":Detector.STATES[state]));
                LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(0,-2,1);cp.rightMargin=dp(2);chips.addView(chip,cp);
            }
            if(m.currentSince>0)card.addView(text(BrowserServer.date(m.currentSince),10,MUTED,false));
            boolean linked=false;for(Store.PeopleZone zone:store.peopleZones)if(m.id.equals(zone.machineId)){
                linked=true;LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(6),dp(5),dp(6),dp(5));row.setBackground(buttonBackground(0xffe2f1f6));
                LinearLayout.LayoutParams rowParams=new LinearLayout.LayoutParams(-1,-2);rowParams.topMargin=dp(3);card.addView(row,rowParams);
                row.addView(text(zone.name,13,INK,true),new LinearLayout.LayoutParams(0,-2,1));row.addView(text(peopleLabel(zone),18,0xff126982,true));
            }
            if(linked)addAction(card,action("信号灯・人数の時間軸を見る",Color.WHITE,TEAL,()->showHistory(m.id)));
            if(!ready(m))card.addView(text("タップして設定の続きへ",12,MUTED,false));
            card.setContentDescription(m.name+"、"+detail+"、"+m.label(m.current)+"、詳細を開く");
            card.setOnClickListener(v->showEquipment(m));
        }
    }
    private void showEquipment(Store.Machine machine){
        selected=machine;wizardStage=SETUP_HOME;machines.setSelection(store.machines.indexOf(machine));refresh();
        if(!ready(machine)){openPage(1);startWizard();return;}
        new AlertDialog.Builder(this).setTitle(machine.name)
            .setItems(new String[]{"設定を確認・変更する","通知を設定する","すべての設備の履歴を見る"},(d,i)->{
                if(i==0){openPage(1);editEquipmentMenu();}else if(i==1){openPage(2);rules();}else showHistory();
            }).setNegativeButton("閉じる",null).show();
    }
    private void showBrowserAccess(){
        String address=server==null?"Wi-Fi 接続待ち":server.address();
        AlertDialog.Builder dialog=new AlertDialog.Builder(this).setTitle("PCで見る")
            .setMessage("1. PCをスマホと同じWi-Fiに接続します。\n2. PCのブラウザーで次のURLを開きます。\n\n"+address)
            .setNegativeButton("閉じる",null);
        if(address.startsWith("http://"))dialog.setPositiveButton("URLをコピー",(d,w)->{
            android.content.ClipboardManager clipboard=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
            clipboard.setPrimaryClip(ClipData.newPlainText("現場モニター",address));toast("URLをコピーしました");
        });dialog.show();
    }
    private void retryCamera(){
        if(camera==null){openCamera();if(camera==null)toast("カメラの使用を許可してください。設定から許可できます。");}
        else toast("カメラ映像を確認し、もう一度押してください。");
    }
    private void toast(String message){Toast.makeText(this,message,Toast.LENGTH_LONG).show();}
    @Override protected void onResume(){super.onResume();foreground=true;updateDisplayRotation();if(preview.isAvailable())openCamera();if(page==1)updateWizard(true);handler.post(tick);}
    @Override protected void onPause(){foreground=false;handler.removeCallbacks(tick);if(voiceReady)voice.stop();stopMonitoring();closeCamera();super.onPause();}
    @Override protected void onDestroy(){if(displayManager!=null)displayManager.unregisterDisplayListener(displayListener);if(server!=null)server.close();if(voice!=null){voice.stop();voice.shutdown();voice=null;}analyzer.shutdownNow();peopleAnalyzer.execute(()->{if(peopleDetector!=null)peopleDetector.close();});peopleAnalyzer.shutdown();mailer.close();super.onDestroy();}
    @Override public void onRequestPermissionsResult(int code,String[] p,int[] grants){super.onRequestPermissionsResult(code,p,grants);if(code==1&&grants.length>0&&grants[0]==PackageManager.PERMISSION_GRANTED)openCamera();}
    private void openCamera(){
        if(camera!=null||!foreground||!preview.isAvailable())return;
        if(checkSelfPermission(android.Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{android.Manifest.permission.CAMERA},1);return;}
        try{int id=-1;Camera.CameraInfo info=new Camera.CameraInfo();for(int i=0;i<Camera.getNumberOfCameras();i++){Camera.getCameraInfo(i,info);if(info.facing==Camera.CameraInfo.CAMERA_FACING_BACK){id=i;break;}}
            if(id<0)throw new IllegalStateException("背面カメラがありません");camera=Camera.open(id);
            int degrees=displayRotation;
            orientation=(info.orientation-degrees+360)%360;camera.setDisplayOrientation(orientation);
            Camera.Parameters p=camera.getParameters();Camera.Size best=null;
            for(Camera.Size size:p.getSupportedPreviewSizes())if(best==null||Math.abs(size.width-960)+Math.abs(size.height-540)<Math.abs(best.width-960)+Math.abs(best.height-540))best=size;
            p.setPreviewSize(best.width,best.height);p.setPreviewFormat(ImageFormat.NV21);
            if(p.getSupportedFocusModes().contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO))p.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO);
            camera.setParameters(p);Camera.Size actual=camera.getParameters().getPreviewSize();frameWidth=actual.width;frameHeight=actual.height;fitPreview();camera.setPreviewTexture(preview.getSurfaceTexture());
            camera.setPreviewCallback((data,c)->{if(c!=camera)return;long now=SystemClock.elapsedRealtime();if(now-lastFrame<90)return;latest=data;lastFrame=now;if(monitoring&&analyzing.compareAndSet(false,true)){int session=generation;PreviewPixels display=previewAnalysis?previewPixels():null;analyzer.execute(()->{try{process(data,display,now,session);}finally{analyzing.set(false);}});}
                if(monitoring&&monitorPeople&&peopleEngineReady&&now-lastPeopleFrame>=500&&countingPeople.compareAndSet(false,true)){
                    lastPeopleFrame=now;int session=generation,w=frameWidth,h=frameHeight,frameRotation=orientation;byte[] image=data.clone();
                    peopleAnalyzer.execute(()->{try{processPeople(image,w,h,frameRotation,now,session);}finally{countingPeople.set(false);}});
                }
            });camera.startPreview();
        }catch(Exception e){closeCamera();toast("カメラを開始できません: "+e.getMessage());}
    }
    private void fitPreview(){if(frameWidth==0||image.getWidth()==0)return;int w=(orientation%180==0?frameWidth:frameHeight),h=(orientation%180==0?frameHeight:frameWidth);float scale=Math.min((float)image.getWidth()/w,(float)image.getHeight()/h);int pw=(int)(w*scale),ph=(int)(h*scale);FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(pw,ph,Gravity.CENTER);preview.setLayoutParams(lp);overlay.setLayoutParams(new FrameLayout.LayoutParams(pw,ph,Gravity.CENTER));image.post(this::applyZoom);}
    private void closeCamera(){latest=null;if(camera!=null){try{camera.setPreviewCallback(null);camera.stopPreview();}catch(Exception ignored){}camera.release();camera=null;}}
    private float[] feature(Store.Machine machine,byte[] data,PreviewPixels display,RectF r){
        if(machine.previewSamples)return display==null?null:LampLocator.sample(display.pixels,display.width,display.height,coordinates(r));
        return FrameFeatures.sample(data,frameWidth,frameHeight,orientation,r.left,r.top,r.right,r.bottom);
    }
    private void process(byte[] data,PreviewPixels display,long now,int session){
        synchronized(store){
            if(!monitoring||session!=generation)return;
            if(now-lastHeartbeat>5000){lastHeartbeat=now;store.heartbeat(System.currentTimeMillis());}
            for(Store.Machine m:store.machines){
                if(!ready(m))continue;
                int[] lamps=new int[m.lampCount()];
                for(int i=0;i<m.lampCount();i++){float[] f=feature(m,data,display,m.lamps[i]);lamps[i]=m.timers[i].update(f==null?-1:Detector.classify(f,m.off[i],m.on[i]),now);}
                System.arraycopy(lamps,0,m.latestLamps,0,lamps.length);
                int state=Detector.combine(lamps);
                if(state!=m.current){
                    int old=m.current;m.current=state;m.currentSince=System.currentTimeMillis();store.record(m,state,m.currentSince);
                    if(old>=0&&state>=0&&mailer.enabled){Store.Rule rule=m.rules.get(state);if(rule!=null)mailer.send(m.name,state,m.label(state),rule);}
                }
            }
        }
    }
    private void processPeople(byte[] data,int width,int height,int rotation,long elapsed,int session){
        List<PeopleCounter.Person> people;
        ArrayList<float[]> zones=new ArrayList<>();
        synchronized(store){if(!monitoring||!monitorPeople||session!=generation)return;for(Store.PeopleZone zone:store.peopleZones)zones.add(coordinates(zone.area));}
        try{people=peopleDetector.detect(data,width,height,rotation,PeopleCounter.inferenceCrop(zones));}
        catch(RuntimeException|LinkageError exception){
            synchronized(store){if(session!=generation)return;peopleEngineReady=false;peopleEngineStatus="人物検出エラー。監視を停止し、アプリを再起動してください。";monitorPeople=false;detectedPeople=Collections.emptyList();long time=System.currentTimeMillis();for(Store.PeopleZone zone:store.peopleZones){zone.timer.reset();recordPeopleState(zone,PeopleCounter.UNKNOWN,time);}}
            android.util.Log.e("SignalTower","Person detection failed",exception);return;
        }
        synchronized(store){
            if(!monitoring||!monitorPeople||session!=generation||SystemClock.elapsedRealtime()-elapsed>PeopleCounter.STALE_MS)return;
            detectedPeople=people;long time=System.currentTimeMillis();
            for(Store.PeopleZone zone:store.peopleZones){int observed=PeopleCounter.count(people,coordinates(zone.area));recordPeopleState(zone,zone.timer.update(observed,elapsed),time);}
        }
    }

    private void recordPeopleState(Store.PeopleZone zone,int value,long time){
        if(value==zone.current)return;
        zone.current=value;zone.currentSince=time;store.record(zone,value,time);
    }

    private void checkPeopleTimeout(){
        if(!monitoring||!monitorPeople)return;
        long now=SystemClock.elapsedRealtime(),time=System.currentTimeMillis();
        synchronized(store){for(Store.PeopleZone zone:store.peopleZones){int state=zone.timer.expire(now);if(state<0&&zone.current>=0)detectedPeople=Collections.emptyList();recordPeopleState(zone,state,time);}}
    }
    private void showHistory(){
        showHistory(null);
    }
    private void showHistory(String machineId){
        Dialog dialog=new Dialog(this,android.R.style.Theme_Material_Light_NoActionBar);
        LinearLayout layout=new LinearLayout(this);layout.setOrientation(1);layout.setBackgroundColor(BG);
        LinearLayout bar=new LinearLayout(this);bar.setGravity(Gravity.CENTER_VERTICAL);bar.setPadding(dp(10),dp(4),dp(10),dp(4));layout.addView(bar,new LinearLayout.LayoutParams(-1,-2));
        TextView heading=text(machineId==null?"設備・人数の履歴":peopleMachineName(machineId)+"　信号灯・人数の履歴",20,INK,true);
        LinearLayout controls=new LinearLayout(this);controls.setGravity(Gravity.CENTER_VERTICAL);
        Spinner range=new Spinner(this);range.setContentDescription("履歴の表示期間");range.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"15分","1時間","8時間","24時間","直近250件"}));controls.addView(range,new LinearLayout.LayoutParams(0,dp(48),1));
        android.webkit.WebView web=new android.webkit.WebView(this);web.getSettings().setJavaScriptEnabled(true);web.getSettings().setUseWideViewPort(true);web.getSettings().setLoadWithOverviewMode(false);layout.addView(web,new LinearLayout.LayoutParams(-1,0,1));
        String[] ranges={"15m","1h","8h","24h","all"};
        Runnable load=()->{if(dialog.isShowing())web.loadDataWithBaseURL(null,BrowserServer.html(store,false,ranges[Math.max(0,range.getSelectedItemPosition())],null,machineId),"text/html","utf-8",null);};
        range.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> p,View v,int pos,long id){load.run();}public void onNothingSelected(AdapterView<?> p){}});
        controls.addView(action("更新",BG,INK,load),new LinearLayout.LayoutParams(dp(64),dp(48)));
        controls.addView(action("閉じる",TEAL,Color.WHITE,dialog::dismiss),new LinearLayout.LayoutParams(dp(64),dp(48)));
        Runnable arrange=()->{
            boolean narrow=layout.getWidth()>0?layout.getWidth()<dp(600):portrait;
            int direction=narrow?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL;
            if(bar.getChildCount()>0&&bar.getOrientation()==direction)return;
            bar.removeAllViews();bar.setOrientation(direction);
            bar.addView(heading,narrow?new LinearLayout.LayoutParams(-1,-2):new LinearLayout.LayoutParams(0,-2,1));
            bar.addView(controls,narrow?new LinearLayout.LayoutParams(-1,dp(48)):new LinearLayout.LayoutParams(dp(260),dp(48)));
        };
        arrange.run();layout.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{if(r-l!=or-ol)arrange.run();});
        dialog.setOnDismissListener(d->{layout.removeView(web);web.destroy();});dialog.setContentView(layout);dialog.show();dialog.getWindow().setLayout(-1,-1);load.run();
    }
    private void rules(){
        if(selected==null||!store.machines.contains(selected)){chooseNotificationMachine(true);return;}
        showConditionEditor(selected,-1,selected.current,null);
    }
    private void showConditionEditor(Store.Machine machine,int originalState,int initialState,Store.Rule draft){
        NotificationCondition condition=new NotificationCondition(machine.lampCount(),initialState);
        Dialog dialog=new Dialog(this,android.R.style.Theme_Material_Light_NoActionBar);
        LinearLayout layout=new LinearLayout(this);layout.setOrientation(1);layout.setBackgroundColor(BG);layout.setPadding(dp(14),dp(8),dp(14),dp(8));
        TextView title=text(machine.name+"  /  通知する状態",21,INK,true);layout.addView(title);
        TextView instruction=text("設定したすべてのランプの状態が一致したときにメールを送ります。",14,MUTED,false);instruction.setPadding(0,dp(4),0,dp(8));layout.addView(instruction);

        LinearLayout body=new LinearLayout(this);layout.addView(body,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout previewCard=new LinearLayout(this);previewCard.setOrientation(1);previewCard.setGravity(Gravity.CENTER);previewCard.setPadding(dp(10),dp(8),dp(10),dp(8));previewCard.setBackground(buttonBackground(Color.WHITE));
        body.addView(previewCard,new LinearLayout.LayoutParams(0,-1,1));
        previewCard.addView(text("この状態になったら送る",15,TEAL,true));
        SignalTowerView tower=new SignalTowerView(this,machine.colors,condition.states());previewCard.addView(tower,new LinearLayout.LayoutParams(-1,0,1));
        TextView summary=text(machine.label(condition.key()),13,INK,true);summary.setGravity(Gravity.CENTER);summary.setMaxLines(3);previewCard.addView(summary);

        ScrollView choicesScroll=new ScrollView(this);choicesScroll.setFillViewport(true);choicesScroll.setBackground(buttonBackground(Color.WHITE));
        LinearLayout.LayoutParams selectorSize=new LinearLayout.LayoutParams(0,-1,2.4f);selectorSize.leftMargin=dp(10);body.addView(choicesScroll,selectorSize);
        LinearLayout choices=new LinearLayout(this);choices.setOrientation(1);choices.setPadding(dp(10),dp(8),dp(10),dp(8));choicesScroll.addView(choices);
        Runnable arrangeCondition=()->{
            boolean narrow=layout.getWidth()>0?layout.getWidth()<dp(600):portrait;
            body.setOrientation(narrow?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
            previewCard.setLayoutParams(narrow?new LinearLayout.LayoutParams(-1,0,1):new LinearLayout.LayoutParams(0,-1,1));
            LinearLayout.LayoutParams choiceSize=narrow?new LinearLayout.LayoutParams(-1,0,2.4f):new LinearLayout.LayoutParams(0,-1,2.4f);
            if(narrow)choiceSize.topMargin=dp(8);else choiceSize.leftMargin=dp(10);choicesScroll.setLayoutParams(choiceSize);
        };
        arrangeCondition.run();layout.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{if(r-l!=or-ol)arrangeCondition.run();});
        for(int i=0;i<machine.lampCount();i++){
            int lamp=i;String color=machine.colors[lamp];
            LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(0,dp(4),0,dp(4));choices.addView(row,new LinearLayout.LayoutParams(-1,dp(60)));
            TextView label=text(machine.lampLabel(lamp),15,INK,true);label.setGravity(Gravity.CENTER_VERTICAL);row.addView(label,new LinearLayout.LayoutParams(dp(84),-1));
            Button[] buttons=new Button[3];
            for(int j=0;j<buttons.length;j++){
                int state=j;Button button=action("",BG,INK,()->{
                    condition.select(lamp,state);updateConditionButtons(buttons,color,condition.state(lamp),machine.lampLabel(lamp));
                    tower.setStates(condition.states());summary.setText(machine.label(condition.key()));
                });buttons[j]=button;LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(0,dp(50),1);size.leftMargin=dp(4);row.addView(button,size);
            }
            updateConditionButtons(buttons,color,condition.state(lamp),machine.lampLabel(lamp));
        }
        Runnable back=()->{dialog.dismiss();if(draft!=null)editRule(machine,initialState,originalState,draft);};
        LinearLayout footer=new LinearLayout(this);footer.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);layout.addView(footer,new LinearLayout.LayoutParams(-1,-2));
        footer.addView(action(draft==null?"取消":"文面へ戻る",Color.WHITE,INK,back),new LinearLayout.LayoutParams(0,dp(48),1));
        Button proceed=action("宛先・文面へ",TEAL,Color.WHITE,()->{
            int key=condition.key();boolean available;
            synchronized(store){available=NotificationCondition.canSave(machine.rules.keySet(),originalState,key);}
            if(!available){
                if(originalState<0&&draft==null){new AlertDialog.Builder(this).setTitle("この通知条件は設定済みです")
                    .setMessage("既存の宛先と文面を編集できます。")
                    .setPositiveButton("設定済み通知を編集",(d,w)->{dialog.dismiss();editRule(machine,key);}).setNegativeButton("別の状態を選ぶ",null).show();}
                else toast("同じ状態の通知が登録されています。別の状態を選んでください。");
                return;
            }
            dialog.dismiss();editRule(machine,key,originalState,draft);
        });LinearLayout.LayoutParams proceedSize=new LinearLayout.LayoutParams(0,dp(48),1.65f);proceedSize.leftMargin=dp(8);footer.addView(proceed,proceedSize);
        dialog.setOnCancelListener(d->{if(draft!=null)editRule(machine,initialState,originalState,draft);});dialog.setContentView(layout);dialog.show();
    }
    private void updateConditionButtons(Button[] buttons,String lampColor,int selectedState,String lampLabel){
        int color=Color.parseColor(Detector.colorHex(lampColor));
        String[] marks={"○","●","◉"};
        for(int i=0;i<buttons.length;i++){
            boolean active=i==selectedState;Button button=buttons[i];
            int fill=active?(i==Detector.OFF?0xffe1e8ec:i==Detector.ON?color:0xffe0f1ee):0xfff3f6f7;
            android.graphics.drawable.GradientDrawable background=buttonBackground(fill);
            background.setStroke(dp(active?3:1),active?color==Color.WHITE?0xff708696:TEAL:0xffd7e2e7);
            int font=active&&i==Detector.ON&&(.299*Color.red(color)+.587*Color.green(color)+.114*Color.blue(color)<135)?Color.WHITE:INK;
            button.setTextColor(font);button.setText((active?"✓ ":"")+marks[i]+" "+Detector.STATES[i]);
            button.setContentDescription(lampLabel+" "+Detector.STATES[i]+(active?" 選択中":""));button.setSelected(active);button.setBackground(background);
        }
    }
    private void editRule(Store.Machine m,int state){
        int original;synchronized(store){original=m.rules.containsKey(state)?state:-1;}
        editRule(m,state,original,null);
    }
    private void editRule(Store.Machine m,int state,int originalState,Store.Rule draft){
        Store.Rule existing=draft;synchronized(store){if(existing==null&&originalState>=0)existing=m.rules.get(originalState);}
        if(existing==null){existing=new Store.Rule();existing.subject="{machine} の状態が変わりました";existing.body="設備：{machine}\n状態：{state}";}
        LinearLayout form=form();
        LinearLayout overview=new LinearLayout(this);overview.setGravity(Gravity.CENTER_VERTICAL);overview.setPadding(dp(6),dp(6),dp(6),dp(6));overview.setBackground(buttonBackground(BG));form.addView(overview);
        overview.addView(new SignalTowerView(this,m.colors,new NotificationCondition(m.lampCount(),state).states()),new LinearLayout.LayoutParams(dp(88),dp(Math.max(100,m.lampCount()*26+14))));
        LinearLayout conditionDetails=new LinearLayout(this);conditionDetails.setOrientation(1);conditionDetails.setPadding(dp(8),0,0,0);overview.addView(conditionDetails,new LinearLayout.LayoutParams(0,-2,1));
        conditionDetails.addView(text("この状態になったら送信",15,TEAL,true));conditionDetails.addView(text(m.label(state),15,INK,true));
        section(form,"通知先メールアドレス");
        LinearLayout recipientRow=new LinearLayout(this);recipientRow.setGravity(Gravity.CENTER_VERTICAL);form.addView(recipientRow);
        EditText to=new EditText(this);to.setHint("例：user@example.com");to.setText(existing.recipients);to.setContentDescription("通知先メールアドレス");
        recipientRow.addView(to,new LinearLayout.LayoutParams(0,-2,1));
        Button selectRecipients=action("登録済みから選ぶ",BG,TEAL,()->pickRecipients(to));LinearLayout.LayoutParams pickSize=new LinearLayout.LayoutParams(dp(130),dp(48));pickSize.leftMargin=dp(6);recipientRow.addView(selectRecipients,pickSize);
        form.addView(text("複数の宛先はカンマか改行で区切ってください。",13,MUTED,false));
        EditText subject=labeledField(form,"件名","設備の状態変化",existing.subject),body=labeledField(form,"本文","通知する内容",existing.body);
        body.setMinLines(3);form.addView(text("{machine} は設備名、{state} はそのときの状態に置き換わります。",13,MUTED,false));
        addAction(form,action("テスト送信（1通）",0xfffce8e6,0xff983027,()->confirmTestMail(m,state,readRule(to,subject,body))));
        ScrollView editorScroll=new ScrollView(this);editorScroll.addView(form);
        AlertDialog editor=new AlertDialog.Builder(this).setTitle(m.name+" / 宛先とメール文面").setView(editorScroll).setPositiveButton("保存",null)
            .setNeutralButton("文面プレビュー",null).setNegativeButton("取消",null).create();
        addAction(conditionDetails,action("通知条件を変更",Color.WHITE,TEAL,()->{
            Store.Rule current=readRule(to,subject,body);editor.dismiss();showConditionEditor(m,originalState,state,current);
        }));
        editor.setOnShowListener(dialog->{
            editor.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view->{
                Store.Rule rule=readRule(to,subject,body);
                MailMessage validated;try{validated=MailMessage.create(m.name,state,m.label(state),rule.recipients,rule.subject,rule.body);}catch(IllegalArgumentException ex){to.setError("宛先・文面を確認してください");return;}
                synchronized(store){
                    if(!NotificationCondition.canSave(m.rules.keySet(),originalState,state)){toast("同じ状態の通知が登録されています");return;}
                    if(originalState>=0&&originalState!=state)m.rules.remove(originalState);
                    m.rules.put(state,rule);store.recipientDirectory.addAll(validated.recipients);store.save();
                }editor.dismiss();refresh();toast("通知条件を保存しました");
            });
            editor.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(view->new AlertDialog.Builder(this).setTitle("送信なし / プレビュー")
                .setMessage(Mailer.preview(m.name,state,m.label(state),readRule(to,subject,body))).setPositiveButton("閉じる",null).show());
        });
        if(originalState>=0)addAction(form,action("この通知条件を削除",BG,0xff983027,()->new AlertDialog.Builder(this).setTitle("通知条件を削除しますか？")
            .setMessage(m.name+"："+m.label(originalState))
            .setPositiveButton("削除する",(d,w)->{synchronized(store){m.rules.remove(originalState);store.save();}editor.dismiss();refresh();}).setNegativeButton("取消",null).show()));
        editor.show();
    }
    private void pickRecipients(EditText input){
        List<String> current;
        try{current=MailMessage.recipientList(input.getText().toString());}catch(IllegalArgumentException ex){input.setError("入力中のアドレスを確認してください");return;}
        List<String> options;synchronized(store){options=store.recipientDirectory.choices(current);}
        if(options.isEmpty()){
            new AlertDialog.Builder(this).setTitle("登録済みの宛先がありません")
                .setMessage("アドレスを登録すると、次回から選択できるようになります。")
                .setPositiveButton("アドレスを登録",(d,w)->registerRecipients(()->pickRecipients(input))).setNegativeButton("閉じる",null).show();return;
        }
        String[] addresses=options.toArray(new String[0]);boolean[] checked=new boolean[addresses.length];
        for(int i=0;i<addresses.length;i++)checked[i]=current.contains(addresses[i]);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("通知先を選ぶ（複数選択可）")
            .setMultiChoiceItems(addresses,checked,(d,i,value)->checked[i]=value)
            .setPositiveButton("選択を反映",null).setNegativeButton("取消",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            ArrayList<String> chosen=new ArrayList<>();for(int i=0;i<addresses.length;i++)if(checked[i])chosen.add(addresses[i]);
            if(chosen.size()>50){toast("1件の通知の宛先は50件までです");return;}
            input.setText(android.text.TextUtils.join(", ",chosen));input.setError(null);dialog.dismiss();
        }));dialog.show();
    }
    private void manageRecipients(){
        List<String> addresses;synchronized(store){addresses=store.recipientDirectory.addresses();}
        AlertDialog.Builder dialog=new AlertDialog.Builder(this).setTitle("登録済みの宛先（"+addresses.size()+"件）")
            .setPositiveButton("アドレス追加",(d,w)->registerRecipients(this::manageRecipients)).setNegativeButton("閉じる",null);
        if(addresses.isEmpty())dialog.setMessage("通知設定で保存した宛先がここに登録されます。先にアドレスを追加することもできます。");
        else dialog.setItems(addresses.toArray(new String[0]),(d,i)->new AlertDialog.Builder(this).setTitle("宛先一覧から削除しますか？")
            .setMessage(addresses.get(i)+"\n\n既存の通知条件で使用中の宛先は、その通知条件の編集画面で変更できます。")
            .setPositiveButton("削除する",(dd,w)->{synchronized(store){store.recipientDirectory.remove(addresses.get(i));store.save();}refresh();manageRecipients();})
            .setNegativeButton("取消",(dd,w)->manageRecipients()).show());
        dialog.show();
    }
    private void registerRecipients(Runnable after){
        LinearLayout fields=form();EditText address=labeledField(fields,"登録するメールアドレス","例：user@example.com","");
        fields.addView(text("複数の場合はカンマか改行で区切ってください。登録だけではメールは送信されません。",13,MUTED,false));
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("宛先を追加").setView(fields).setPositiveButton("登録する",null).setNegativeButton("取消",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            List<String> addresses;
            try{addresses=MailMessage.recipientList(address.getText().toString());if(addresses.isEmpty())throw new IllegalArgumentException("Empty address");}
            catch(IllegalArgumentException ex){address.setError("メールアドレスを確認してください");return;}
            synchronized(store){store.recipientDirectory.addAll(addresses);store.save();}dialog.dismiss();refresh();after.run();
        }));dialog.show();
    }
    private void confirmTestMail(Store.Machine machine,int state,Store.Rule rule){
        if(mailer.enabled){toast("Gmail 接続設定で自動送信を無効にしてください");return;}
        if(!mailer.configured()){toast("先に Gmail 接続設定でアカウントとアプリパスワードを保存してください");return;}
        try{
            MailMessage message=MailMessage.create(machine.name,state,machine.label(state),rule.recipients,rule.subject,rule.body);
            if(message.recipients.size()!=1){toast("テスト送信は宛先を1件にしてください");return;}
        }catch(IllegalArgumentException ex){toast("宛先・件名・本文を確認してください");return;}
        String detail="実際のメールを1通送信します。\n送信元："+mailer.senderLabel()+"\n設備："+machine.name+"\n状態："+machine.label(state)+"\n\n"+Mailer.preview(machine.name,state,machine.label(state),rule);
        new AlertDialog.Builder(this).setTitle("テスト送信の確認").setMessage(detail)
            .setPositiveButton("1通送信する",(d,w)->{
                mailer.sendTest(machine.name,state,machine.label(state),rule);refresh();toast(mailer.result);
            }).setNegativeButton("取消",null).show();
    }
    private Store.Rule readRule(EditText to,EditText subject,EditText body){Store.Rule rule=new Store.Rule();rule.recipients=to.getText().toString();rule.subject=subject.getText().toString();rule.body=body.getText().toString();return rule;}
    private LinearLayout form(){LinearLayout v=new LinearLayout(this);v.setOrientation(1);v.setPadding(dp(16),dp(8),dp(16),dp(8));return v;}
    private EditText field(LinearLayout v,String hint,String value){EditText e=new EditText(this);e.setHint(hint);e.setText(value);v.addView(e);return e;}
    private EditText labeledField(LinearLayout parent,String label,String hint,String value){
        TextView title=text(label,14,INK,true);title.setPadding(0,dp(8),0,0);parent.addView(title);EditText input=field(parent,hint,value);input.setContentDescription(label);return input;
    }
    private void smtp(){
        LinearLayout v=form();v.addView(text("1. Gmailに接続する",18,INK,true));
        v.addView(text("通知専用のGmailアカウントも利用できます。",14,MUTED,false));
        EditText account=labeledField(v,"接続用Gmailアドレス","example@gmail.com",mailer.account);account.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);account.setSingleLine(true);
        EditText pass=labeledField(v,"Googleのアプリパスワード",mailer.password.isEmpty()?"16文字のアプリパスワード":"保存済み（変更する場合だけ入力）","");pass.setInputType(129);pass.setSingleLine(true);
        v.addView(text("通常のGoogleパスワードとは別の16文字の認証用パスワードです。Googleの2段階認証を有効にして作成します。",13,MUTED,false));
        addAction(v,action("アプリパスワードの作り方・リンク",BG,INK,this::showAppPasswordHelp));
        v.addView(text("2. 受信者に表示する送信元",18,INK,true));
        EditText name=labeledField(v,"送信者名","現場モニター（自動通知）",mailer.senderName);name.setSingleLine(true);
        EditText alias=labeledField(v,"別の送信元アドレス（任意）","例：noreply@example.com",mailer.fromAlias);alias.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);alias.setSingleLine(true);
        v.addView(text("空欄の場合は接続用Gmailアドレスで送信します。別のアドレスはGoogle側で送信元として確認済みのものを入力してください。",13,MUTED,false));
        addAction(v,action("Google公式：別のアドレスで送信する ↗",BG,TEAL,()->openOfficialLink("https://support.google.com/mail/answer/22370?hl=ja")));
        ScrollView scroll=new ScrollView(this);scroll.addView(v);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("送信元の設定").setView(scroll).setPositiveButton("設定を保存",null).setNegativeButton("取消",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view->{
            String next=account.getText().toString().trim(),password=pass.getText().toString().replaceAll("\\s","");
            String from=alias.getText().toString().trim(),displayName=name.getText().toString().trim();
            if(!MailMessage.validAddress(next)){account.setError("Gmailアドレスを確認してください");return;}
            if(!from.isEmpty()&&!MailMessage.validAddress(from)){alias.setError("送信元アドレスを確認してください");return;}
            if(!MailMessage.validSenderName(displayName)){name.setError("送信者名は80文字以内で入力してください");return;}
            if(password.isEmpty()&&next.equals(mailer.account))password=mailer.password;
            if(password.isEmpty()){pass.setError("アプリパスワードを入力してください");return;}
            mailer.enabled=false;mailer.account=next;mailer.password=password;mailer.fromAlias=from;mailer.senderName=displayName;dialog.dismiss();refresh();toast("Gmail設定を保存しました。次は通知条件を設定してください。");
        }));dialog.show();
    }
    private void showAppPasswordHelp(){
        LinearLayout help=form();help.addView(text("1. Googleアカウントの2段階認証を有効にしてください。",15,INK,true));
        addAction(help,action("Googleの2段階認証を開く ↗",BG,TEAL,()->openOfficialLink("https://myaccount.google.com/signinoptions/two-step-verification")));
        help.addView(text("2. アプリパスワードを作成します。アプリ名は『現場モニター』を入力してください。",15,INK,true));
        addAction(help,action("Googleでアプリパスワードを作成 ↗",TEAL,Color.WHITE,()->openOfficialLink("https://myaccount.google.com/apppasswords")));
        help.addView(text("3. 発行された16文字をコピーし、現場モニターのGmail設定に戻って入力します。",15,INK,true));
        help.addView(text("パスワードは他の人に共有せず、アプリに直接入力してください。アプリ終了後は再入力が必要です。",13,MUTED,false));
        addAction(help,action("Google公式ヘルプを開く ↗",BG,TEAL,()->openOfficialLink("https://support.google.com/mail/answer/185833?hl=ja")));
        ScrollView scroll=new ScrollView(this);scroll.addView(help);
        new AlertDialog.Builder(this).setTitle("アプリパスワードの作り方").setView(scroll).setPositiveButton("Gmail設定に戻る",null).show();
    }
    private void openOfficialLink(String url){
        try{startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(url)));}
        catch(ActivityNotFoundException ex){
            new AlertDialog.Builder(this).setTitle("ブラウザーで開くURL").setMessage(url)
                .setPositiveButton("URLをコピー",(d,w)->((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Google",url)))
                .setNegativeButton("閉じる",null).show();
        }
    }
    private void toggleAutoMail(){
        if(mailer.enabled){mailer.enabled=false;refresh();return;}
        if(!mailer.configured()){toast("先に送信元Gmailを設定してください");smtp();return;}
        boolean any=false;synchronized(store){for(Store.Machine m:store.machines)if(!m.rules.isEmpty()){any=true;break;}}
        if(!any){toast("先に通知する設備・状態・宛先を設定してください");return;}
        new AlertDialog.Builder(this).setTitle("自動通知を有効にしますか？").setMessage("設定した設備の状態が変化すると、登録した宛先に実際のメールが送られます。\n\n送信元："+mailer.senderLabel())
            .setPositiveButton("有効にする",(d,w)->{mailer.enabled=true;refresh();}).setNegativeButton("取消",null).show();
    }
    class Overlay extends View {
        Paint paint=new Paint(3);RectF moving,editing;float startX,startY,rawX,rawY,panStartX,panStartY;int editEdges;
        boolean touching;
        Overlay(){super(MainActivity.this);}
        void cancelGesture(){moving=null;editing=null;touching=false;invalidate();}
        private RectF viewRect(RectF r){return new RectF(r.left*getWidth(),r.top*getHeight(),r.right*getWidth(),r.bottom*getHeight());}
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);
            synchronized(store){
                for(int index=0;index<store.machines.size();index++){
                    Store.Machine machine=store.machines.get(index);
                    if(machine.area.isEmpty())continue;
                    RectF area=viewRect(machine.area);
                    boolean focused=machine==selected&&!creating;
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setColor(focused?0xff48dfc5:0xcce0e9ef);
                    paint.setStrokeWidth(dp(focused?2:1));
                    canvas.drawRoundRect(area,dp(3),dp(3),paint);
                    label(canvas,area,(index+1)+" "+machine.name,focused);
                    if(!focused||page!=1)continue;
                    for(int i=0;i<machine.lampCount();i++){
                        if(machine.lamps[i].isEmpty())continue;
                        RectF frame=viewRect(machine.lamps[i]);
                        paint.setStyle(Paint.Style.STROKE);
                        paint.setStrokeWidth(dp(2));
                        paint.setColor(i==drawMode?0xffffc849:Color.parseColor(Detector.colorHex(machine.colors[i])));
                        canvas.drawRect(frame,paint);
                    }
                }
                for(Store.PeopleZone zone:store.peopleZones){
                    if(editingPeople&&zone==editingPeopleZone)continue;
                    RectF area=viewRect(zone.area);paint.setStyle(Paint.Style.STROKE);paint.setColor(0xff52c5f1);paint.setStrokeWidth(dp(2)/zoomScale);
                    canvas.drawRoundRect(area,dp(3)/zoomScale,dp(3)/zoomScale,paint);
                    label(canvas,area,peopleLabel(zone)+" "+zone.name,true);
                }
                if(monitoring&&monitorPeople){
                    for(PeopleCounter.Person person:detectedPeople){
                        RectF box=viewRect(new RectF(person.left,person.top,person.right,person.bottom));
                        paint.setStyle(Paint.Style.STROKE);paint.setColor(0xff7ddcff);paint.setStrokeWidth(dp(1)/zoomScale);canvas.drawRect(box,paint);
                        paint.setStyle(Paint.Style.FILL);canvas.drawCircle(box.centerX(),box.bottom,dp(4)/zoomScale,paint);
                    }
                }
            }
            if(creating&&!draftArea.isEmpty()){
                RectF area=viewRect(draftArea);paint.setStyle(Paint.Style.STROKE);paint.setColor(0xff48dfc5);paint.setStrokeWidth(dp(2));
                canvas.drawRoundRect(area,dp(3),dp(3),paint);label(canvas,area,draftName.isEmpty()?"新しい設備":draftName,true);
                if(selected!=null){for(int i=0;i<selected.lampCount();i++){
                    if(selected.lamps[i].isEmpty())continue;
                    RectF lamp=viewRect(selected.lamps[i]);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(2));
                    String guess=draftGuesses==null?null:draftGuesses[i];
                    paint.setColor(Color.WHITE);paint.setStrokeWidth(dp(4)/zoomScale);canvas.drawRect(lamp,paint);
                    paint.setColor(i==drawMode?0xffffc849:guess==null?0xff48dfc5:Color.parseColor(Detector.colorHex(guess)));paint.setStrokeWidth(dp(2)/zoomScale);
                    canvas.drawRect(lamp,paint);lampFrameLabel(canvas,lamp,(i+1)+(draftGuesses==null?"":guess==null?" 不明":" "+guess),guess==null?0xff48dfc5:Color.parseColor(Detector.colorHex(guess)));
                }}
            }
            if(editingPeople&&!peopleDraft.isEmpty()){
                RectF area=viewRect(peopleDraft);paint.setStyle(Paint.Style.STROKE);paint.setColor(0xff52c5f1);paint.setStrokeWidth(dp(3)/zoomScale);canvas.drawRect(area,paint);
                label(canvas,area,"人数エリア",true);
            }
            RectF active=editingRect();
            if(!panMode&&active!=null&&!active.isEmpty())handles(canvas,viewRect(moving==null?active:moving));
            if(moving!=null){paint.setStyle(Paint.Style.STROKE);paint.setColor(0xff48dfc5);paint.setStrokeWidth(dp(2));canvas.drawRect(viewRect(moving),paint);}
        }
        private void handles(Canvas canvas,RectF rect){
            paint.setStyle(Paint.Style.STROKE);paint.setColor(0xffffc849);paint.setStrokeWidth(dp(2)/zoomScale);canvas.drawRect(rect,paint);
            paint.setStyle(Paint.Style.FILL);paint.setColor(0xffffc849);float radius=dp(5)/zoomScale;
            for(float x:new float[]{rect.left,rect.right})for(float y:new float[]{rect.top,rect.bottom})canvas.drawCircle(x,y,radius,paint);
        }
        private void lampFrameLabel(Canvas canvas,RectF frame,String title,int color){
            paint.setStyle(Paint.Style.FILL);paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextSize(dp(11)/zoomScale);
            float pad=dp(4)/zoomScale,height=dp(19)/zoomScale,width=paint.measureText(title)+pad*2;
            float x=frame.right+pad;if(x+width>getWidth())x=frame.left-width-pad;x=Math.max(0,x);
            float y=Math.max(0,Math.min(getHeight()-height,frame.centerY()-height/2));RectF badge=new RectF(x,y,x+width,y+height);
            paint.setColor(0xe6102f3c);canvas.drawRoundRect(badge,pad,pad,paint);paint.setColor(color);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(1)/zoomScale);canvas.drawRoundRect(badge,pad,pad,paint);
            paint.setStyle(Paint.Style.FILL);paint.setColor(Color.WHITE);canvas.drawText(title,x+pad,y+height*.72f,paint);paint.setTypeface(Typeface.DEFAULT);
        }
        private RectF editingRect(){if(drawMode==PEOPLE_DRAW)return peopleDraft;if(drawMode==-1)return setupArea();if(drawMode>=0&&selected!=null)return selected.lamps[drawMode];return null;}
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
        @Override public boolean onTouchEvent(android.view.MotionEvent e){
            if(e.getActionMasked()==MotionEvent.ACTION_DOWN)touching=true;
            else if(!touching)return true;
            if(e.getActionMasked()==MotionEvent.ACTION_UP||e.getActionMasked()==MotionEvent.ACTION_CANCEL)touching=false;
            if(panMode&&zoomScale>1){
                switch(e.getActionMasked()){
                    case MotionEvent.ACTION_DOWN:rawX=e.getRawX();rawY=e.getRawY();panStartX=zoomX;panStartY=zoomY;return true;
                    case MotionEvent.ACTION_MOVE:case MotionEvent.ACTION_UP:
                        zoomX=panStartX-(e.getRawX()-rawX)/(zoomScale*getWidth());zoomY=panStartY-(e.getRawY()-rawY)/(zoomScale*getHeight());applyZoom();return true;
                    default:return true;
                }
            }
            if(drawMode==-2){
                if(creating&&wizardStage==REVIEW_REGION&&e.getAction()==MotionEvent.ACTION_UP){
                    float x=e.getX()/getWidth(),y=e.getY()/getHeight();
                    for(int lamp=0;lamp<selected.lampCount();lamp++)if(selected.lamps[lamp].contains(x,y)){editCandidate(lamp);break;}
                }else if(!creating&&wizardStage==SETUP_HOME&&e.getAction()==MotionEvent.ACTION_UP){
                    float tx=e.getX()/getWidth(),ty=e.getY()/getHeight();
                    synchronized(store){for(int i=0;i<store.machines.size();i++)if(store.machines.get(i).area.contains(tx,ty)){selected=store.machines.get(i);machines.setSelection(i);break;}}
                    if(page==1)updateWizard(true);refresh();performClick();
                }
                return true;
            }
            if(latest==null||(drawMode!=PEOPLE_DRAW&&setupArea()==null))return true;
            float x=Math.max(0,Math.min(1,e.getX()/getWidth())),y=Math.max(0,Math.min(1,e.getY()/getHeight()));
            switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:
                    startX=x;startY=y;editing=null;RectF active=editingRect();
                    if(active!=null&&!active.isEmpty()){
                        float toleranceX=Math.min(dp(14)/(zoomScale*getWidth()),active.width()*.25f),toleranceY=Math.min(dp(14)/(zoomScale*getHeight()),active.height()*.25f);
                        RectF touch=new RectF(active);touch.inset(-toleranceX,-toleranceY);
                        if(touch.contains(x,y)){
                            editing=new RectF(active);editEdges=RegionEditor.MOVE;
                            if(Math.abs(x-active.left)<toleranceX)editEdges|=RegionEditor.LEFT;else if(Math.abs(x-active.right)<toleranceX)editEdges|=RegionEditor.RIGHT;
                            if(Math.abs(y-active.top)<toleranceY)editEdges|=RegionEditor.TOP;else if(Math.abs(y-active.bottom)<toleranceY)editEdges|=RegionEditor.BOTTOM;
                        }
                    }
                    return true;
                case MotionEvent.ACTION_MOVE:case MotionEvent.ACTION_UP:
                    if(editing!=null){
                        float[] bounds=drawMode==-1||drawMode==PEOPLE_DRAW?new float[]{0,0,1,1}:coordinates(selected.area);
                        float[] rect=RegionEditor.adjust(coordinates(editing),bounds,x-startX,y-startY,editEdges);moving=new RectF(rect[0],rect[1],rect[2],rect[3]);
                    }else moving=new RectF(Math.min(x,startX),Math.min(y,startY),Math.max(x,startX),Math.max(y,startY));
                    if(e.getActionMasked()==MotionEvent.ACTION_UP){
                        RectF completed=moving;boolean adjusting=editing!=null;moving=null;editing=null;
                        if(completed.width()>.005&&completed.height()>.005)acceptRegion(completed,adjusting);
                        else toast("指をなぞって、四角い枠を描いてください");
                        performClick();
                    }
                    invalidate();return true;
                case MotionEvent.ACTION_CANCEL:moving=null;editing=null;invalidate();return true;
                default:return true;
            }
        }
        @Override public boolean performClick(){super.performClick();return true;}
    }
    private void acceptRegion(RectF completed,boolean adjusting){
        if(drawMode==PEOPLE_DRAW){peopleDraft.set(completed);updatePeopleEditor();refresh();return;}
        if(drawMode==-1){
            boolean existing=!setupArea().isEmpty();setupArea().set(completed);if(creating&&selected!=null)selected.area.set(completed);
            saveMachineChanges();if(existing&&wizardStage==NEW_AREA){updateWizard(false);refresh();}else afterDraw();return;
        }
        if(selected==null||!selected.area.contains(completed)){toast("設備全体の枠の内側で、光る部分を囲んでください");return;}
        Store.Machine target=selected;int lamp=drawMode;int regionRotation=displayRotation;boolean existing=!target.lamps[lamp].isEmpty();
        Runnable apply=()->{
            Store.rotateRect(completed,regionRotation,displayRotation);
            if(!target.lamps[lamp].equals(completed)){
                target.lamps[lamp].set(completed);target.off[lamp].clear();target.on[lamp].clear();saveMachineChanges();
                if(creating&&draftGuesses!=null){PreviewPixels frame=previewPixels();String color=frame==null?null:LampLocator.color(frame.pixels,frame.width,frame.height,coordinates(completed));draftGuesses[lamp]=color;if(color!=null)target.colors[lamp]=color;}
            }
            if((existing||adjusting)&&wizardStage==REGION){updateWizard(false);refresh();}else afterDraw();
        };
        if(!creating&&!target.lamps[lamp].equals(completed)&&(!target.off[lamp].isEmpty()||!target.on[lamp].isEmpty())){
            new AlertDialog.Builder(this).setTitle("このランプの位置を変更しますか？")
                .setMessage("新しい位置で点灯・消灯の見本を登録し直す必要があります。")
                .setPositiveButton("変更する",(d,w)->apply.run()).setNegativeButton("取消",null).show();
        }else apply.run();
    }
}
