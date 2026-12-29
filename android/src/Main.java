package home.zhuzhik.community;
import android.app.*;
import android.accounts.AccountManager;
import android.view.autofill.AutofillManager;
import android.content.*;
import android.content.res.*;
import android.content.pm.PackageManager;
import android.os.*;
import android.text.InputType;
import android.graphics.*;
import android.graphics.drawable.*;
import android.media.MediaPlayer;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import com.google.gson.*;
import java.util.*;

public final class Main extends Activity {
    private static final int PAPER=0xFF101314, INK=0xFFF4F4EF, MUTED=0xFFA8B5B7, GREEN=0xFF9BEBCF,
        MINT=0xFF283634, GOLD=0xFFFFB765, WHITE=0xFF1C2123, DARK=0xFF21292C;
    private LinearLayout home,settings,library;
    private ScrollView root;
    private Button[] nav=new Button[3];
    private int page;
    private TextView[] values=new TextView[3];
    private final View[] columns=new View[3];
    private static final String SHOW_PACK="home.showPack", SHOW_COUNT="home.showCount";
    private ConsoleArt face;
    private EditText search;
    private TextView found;
    private ListView clips;
    private HashSet<String> selected=new HashSet<>();
    private Map<String,String> assigned=new HashMap<>();
    private String previousState="";
    private final ArrayList<String> ids=new ArrayList<>(),filtered=new ArrayList<>();
    private final Map<String,String> labels=new HashMap<>(), index=new HashMap<>();
    private ArrayAdapter<String> rows;
    private String playing="";
    private SharedPreferences p;
    private TextView status,caption,robot,last,feedback,net;
    private Button routing;
    private boolean preview;
    private LocalLink probe;
    private boolean logging;
    private ProgressBar progress;
    private Button primary,manual,login,check,bind,logout;
    private EditText email,pass;
    private Button fillPass,chooseMail;
    private static final int PICK_EMAIL=418;
    private static final String DREAME_APP="com.dreame.smartlife";
    private AutofillManager manager;
    private boolean filling;
    private final AutofillManager.AutofillCallback callback=new AutofillManager.AutofillCallback(){
        @Override public void onAutofillEvent(View view,int event){
            if(!filling||(view!=email&&view!=pass))return;
            if(event==EVENT_INPUT_UNAVAILABLE){
                filling=false;
                toast("Подходящая запись не предложена. Откройте «Помощь со входом».");
            }else if(event==EVENT_INPUT_SHOWN)filling=false;
        }
    };
    private LinearLayout credentials,actions;
    private Switch grumble;
    private Voice voices;
    private MediaPlayer player;
    private String pending,consentPack;
    private long blocked;
    private final Handler h=new Handler(Looper.getMainLooper());
    private final Runnable ticker=new Runnable(){@Override public void run(){refresh();h.postDelayed(this,700);}};
    private int dp(int d){return Math.round(getResources().getDisplayMetrics().density*d);}
    private LinearLayout.LayoutParams lp(int w,int height,int top){
        LinearLayout.LayoutParams q=new LinearLayout.LayoutParams(w,height);q.topMargin=dp(top);return q;
    }
    private GradientDrawable bg(int color,int r){
        GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(r));return g;
    }
    private LinearLayout box(LinearLayout parent,int color,int pad,int top){
        LinearLayout c=new LinearLayout(this);c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(pad),dp(pad),dp(pad),dp(pad));if(color!=0)c.setBackground(bg(color,24));
        if(parent!=null)parent.addView(c,lp(-1,-2,top));return c;
    }
    private TextView text(LinearLayout parent,String label,int size,int color,int top,boolean heavy){
        TextView v=new TextView(this);v.setText(label);v.setTextSize(size);v.setTextColor(color);v.setLineSpacing(dp(2),1);
        if(heavy)v.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        parent.addView(v,lp(-1,-2,top));return v;
    }
    private Button button(LinearLayout parent,String label,int color,int fg,int top,View.OnClickListener click){
        Button b=new Button(this);b.setText(label);b.setAllCaps(false);b.setTextSize(16);b.setTextColor(fg);
        b.setMinHeight(dp(50));b.setMinimumHeight(dp(50));b.setStateListAnimator(null);b.setPadding(dp(10),dp(11),dp(10),dp(11));
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x30929e9d),bg(color,16),bg(WHITE,16)));
        b.setOnClickListener(click);parent.addView(b,lp(-1,-2,top));return b;
    }
    private EditText input(LinearLayout parent,String hint,int kind){
        EditText e=new EditText(this);e.setInputType(InputType.TYPE_CLASS_TEXT|kind);e.setHint(hint);e.setTextSize(16);
        e.setSingleLine(true);e.setSaveEnabled(false);
        boolean secret=kind==InputType.TYPE_TEXT_VARIATION_PASSWORD;
        e.setId(secret?R.id.dreame_password:R.id.dreame_username);
        e.setAutofillHints(secret?View.AUTOFILL_HINT_PASSWORD:View.AUTOFILL_HINT_USERNAME);
        e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_YES);
        e.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING | (kind==InputType.TYPE_TEXT_VARIATION_PASSWORD?EditorInfo.IME_ACTION_DONE:EditorInfo.IME_ACTION_NEXT));
        e.setBackground(bg(PAPER,13));e.setTextColor(INK);e.setHintTextColor(MUTED);e.setPadding(dp(14),dp(14),dp(14),dp(14));
        parent.addView(e,lp(-1,-2,11));return e;
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);p=new Safe(this).prefs;
        new Notices(this,p);
        try(java.io.InputStream profile=getAssets().open("api.json")){preview=false;}
        catch(java.io.IOException absent){preview=true;}
        logging=Control.running&&!p.contains("auth");
        try{voices=new Voice(getAssets()::open);}catch(Exception ignored){}
        LinearLayout shell=box(null,PAPER,0,0);
        root=new ScrollView(this);root.setBackgroundColor(PAPER);root.setVerticalScrollBarEnabled(false);
        if(Build.VERSION.SDK_INT>=30)getWindow().setDecorFitsSystemWindows(false);
        if(Build.VERSION.SDK_INT>=30)shell.setOnApplyWindowInsetsListener((v,insets)->{
            android.graphics.Insets a=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
            v.setPadding(a.left,a.top,a.right,a.bottom);return insets;});
        shell.addView(root,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout body=box(null,0,16,0);
        root.addView(body,new ScrollView.LayoutParams(-1,-2));
        home=box(body,0,0,0);
        LinearLayout bar=box(home,0,0,0);bar.setOrientation(LinearLayout.HORIZONTAL);bar.setGravity(Gravity.CENTER_VERTICAL);
        TextView title=text(bar,"Жужик",31,INK,0,true);title.setTypeface(Typeface.DEFAULT_BOLD);title.setLetterSpacing(-.04f);
        title.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        TextView model=text(bar,"AQUA10  /  ROLLER",11,MUTED,0,true);
        model.setTypeface(Typeface.MONOSPACE);model.setLetterSpacing(.08f);model.setLayoutParams(lp(-2,-2,0));
        LinearLayout head=box(home,DARK,17,14);
        GradientDrawable shade=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff293736,0xff1d2629,0xff1b2022});
        shade.setCornerRadius(dp(25));shade.setStroke(dp(1),0xff354244);head.setBackground(shade);
        LinearLayout top=box(head,0,0,0);top.setOrientation(LinearLayout.HORIZONTAL);top.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout stack=box(top,0,0,0);stack.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        caption=text(stack,"",11,GREEN,0,true);caption.setLetterSpacing(.08f);
        robot=text(stack,"",26,INK,8,true);robot.setLetterSpacing(-.025f);
        status=text(stack,"",14,0xFFC1CDCB,6,false);
        face=new ConsoleArt(this);int side=Math.min(150,Math.round(getResources().getConfiguration().screenWidthDp*.36f));
        top.addView(face,lp(dp(side),dp(side),0));
        root.setOnScrollChangeListener((v,x,y,oldX,oldY)->face.checkVisibility());
        LinearLayout data=box(head,0,0,10);data.setOrientation(LinearLayout.HORIZONTAL);
        for(int i=0;i<3;i++){
            LinearLayout col=box(data,0,0,0);col.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
            columns[i]=col;
            if(i!=0)col.setPadding(dp(11),0,0,0);
            text(col,new String[]{"Заряд","Пакет","Уборок"}[i],12,MUTED,0,false);
            values[i]=text(col,"—",20,i==0?GREEN:INK,1,true);
        }
        credentials=box(home,WHITE,18,14);

        text(credentials,"Вход в Dreamehome",21,INK,0,true);
        text(credentials,"Россия  ·  Домашний Wi-Fi Жужика",14,MUTED,4,false);
        text(credentials,"Используйте пароль Dreamehome. Пароль от Google сюда вводить нельзя.",15,INK,10,false);
        email=input(credentials,"Электронная почта",InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        pass=input(credentials,"Пароль Dreamehome",InputType.TYPE_TEXT_VARIATION_PASSWORD);
        manager=getSystemService(AutofillManager.class);
        if(manager!=null)try{manager.registerCallback(callback);}catch(RuntimeException ex){manager=null;}
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progress.setIndeterminate(true);
        credentials.addView(progress,lp(-1,dp(8),9));
        feedback=text(credentials,"",15,0xFFFF9985,8,true);
        login=button(credentials,"Войти и проверить",GREEN,PAPER,12,v->doLogin());
        pass.setOnEditorActionListener((v,id,e)->{
            if(id!=EditorInfo.IME_ACTION_DONE)return false;
            login.performClick();return true;
        });
        fillPass=button(credentials,"Автозаполнение Android",PAPER,GREEN,8,v->requestSaved());
        chooseMail=button(credentials,"Выбрать только адрес Google",PAPER,GREEN,8,v->pickEmail());
        button(credentials,"Помощь со входом",WHITE,GREEN,0,v->loginHelp());
        text(credentials,"При входе проверяется только связь. «Жужик» не хранит пароль. Сеанс Dreame зашифрован на телефоне.",13,MUTED,12,false);
        actions=box(home,WHITE,17,14);
        text(actions,"Смена реплик",20,INK,0,true);
        last=text(actions,"",13,MUTED,4,false);
        manual=button(actions,"Сменить сейчас",GOLD,PAPER,14,v->confirm(false));
        primary=button(actions,"Включить автосмену",MINT,GREEN,8,v->{
            if(p.getBoolean("auto",false)&&Control.running)start("stop");
            else confirm(true);
        });
        check=button(actions,"Проверить связь",WHITE,GREEN,3,v->start("check"));
        LinearLayout extra=box(actions,0,0,0);
        View divider=new View(this);divider.setBackgroundColor(0xff333b3d);extra.addView(divider,lp(-1,dp(1),3));
        grumble=new Switch(this);grumble.setText("Ворчание при уборке");grumble.setTextColor(INK);grumble.setTextSize(16);
        grumble.setSwitchPadding(dp(12));grumble.setMinHeight(dp(48));grumble.setChecked(p.getBoolean("grumble",false));
        grumble.setOnCheckedChangeListener((b,on)->p.edit().putBoolean("grumble",on).apply());actions.addView(grumble,lp(-1,-2,10));
        text(actions,"Иногда с 09:00 до 21:00 по Москве в режиме автосмены. Использует команду «Найти робот» не чаще раза за уборку.",14,MUTED,0,false);
        if(!preview)button(home,"История смен",WHITE,INK,12,v->history()).setCompoundDrawables(new ConsoleArt.Symbol(3,GOLD,dp(22)),null,null,null);
        settings=box(body,0,0,0);
        text(settings,"Настройки",30,INK,0,true);
        if(preview){
            text(settings,"Локальный плеер",20,GREEN,20,true);
            text(settings,"Эта сборка воспроизводит записи на телефоне. Для связи с роботом нужна сетевая сборка Community.",16,INK,10,false);
        }else{
            text(settings,"ГЛАВНЫЙ ЭКРАН",11,MUTED,20,true).setLetterSpacing(.12f);
            LinearLayout display=box(settings,WHITE,0,10);
            homeOption(display,"Текущий пакет",SHOW_PACK);
            View line=new View(this);line.setBackgroundColor(0xff333b3d);
            LinearLayout.LayoutParams rule=lp(-1,dp(1),0);rule.setMarginStart(dp(16));rule.setMarginEnd(dp(16));
            display.addView(line,rule);
            homeOption(display,"Счётчик уборок",SHOW_COUNT);
            text(settings,"Автосмена работает и со скрытыми показателями.",13,MUTED,8,false);
            text(settings,"ПОДКЛЮЧЕНИЕ",11,MUTED,20,true).setLetterSpacing(.12f);
            routing=button(settings,"Сеть и VPN",MINT,GREEN,10,v->routes());
            net=text(settings,"",14,MUTED,10,false);
            bind=button(settings,"Это мой Wi-Fi",WHITE,INK,8,v->new AlertDialog.Builder(this).setTitle("Обновить домашнюю сеть?")
                .setMessage("Подтвердите, только если телефон сейчас дома в одной сети с Жужиком. Приложение заново запомнит параметры сети.")
                .setPositiveButton("Подтвердить",(d,i)->start("bind")).setNegativeButton("Отмена",null).show());
            button(settings,"Проверить Wi-Fi с Mac",WHITE,INK,8,v->{
                if(Control.writing){toast("Дождитесь окончания передачи.");return;}
                if(probe!=null)probe.stop();
                probe=new LocalLink(this,p);probe.start();
            });
            button(settings,"Диагностика",WHITE,INK,8,v->diagnostic());
            text(settings,"ПРИЛОЖЕНИЕ",11,MUTED,24,true).setLetterSpacing(.12f);
            button(settings,"Уведомления",WHITE,INK,10,v->alerts());
            button(settings,"История смен",WHITE,INK,8,v->history());
            button(settings,"Как это работает",WHITE,INK,8,v->help());
            logout=button(settings,"Выйти из аккаунта",PAPER,0xFFFF9985,0,v->new AlertDialog.Builder(this)
                .setMessage("Удалить сохранённый сеанс с телефона? Установленная озвучка останется у Жужика.")
                .setPositiveButton("Выйти",(d,i)->start("forget")).setNegativeButton("Отмена",null).show());
        }
        text(settings,"ЖУЖИК COMMUNITY   /   1.3.5",12,MUTED,19,true).setGravity(Gravity.CENTER);
        library=box(shell,0,0,0);library.setLayoutParams(new LinearLayout.LayoutParams(-1,0,1));
        library.setPadding(dp(16),dp(10),dp(16),0);
        listen();
        LinearLayout rail=box(shell,0,4,0);rail.setBackgroundColor(0xff191d1f);rail.setOrientation(LinearLayout.HORIZONTAL);
        for(int i=0;i<3;i++){
            final int n=i;
            Button tab=button(rail,new String[]{"Главная","Реплики","Настройки"}[i],0,MUTED,0,v->navigate(n));
            tab.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));tab.setTextSize(12);
            tab.setPadding(0,dp(7),0,dp(6));tab.setCompoundDrawablePadding(dp(4));tab.setMinWidth(0);tab.setMinimumWidth(0);
            nav[i]=tab;
        }
        if(preview){
            show(credentials,false);show(actions,false);show(data,false);
            fill(caption,"ЛОКАЛЬНЫЙ ПЛЕЕР");
            fill(robot,"Привет!");
            fill(status,"Я слышал, тут кому-то опять лень подмести.");
            button(home,"Слушать реплики",GOLD,PAPER,14,v->navigate(1));
            text(home,"Звук воспроизводится на телефоне. Подключение к роботу отключено.",14,MUTED,12,false);
        }
        setContentView(shell);navigate(0);refresh();
        if(!preview&&p.contains("auth")&&p.getBoolean("auto",false)&&!Control.running)start("resume");
    }
    private void homeOption(LinearLayout parent,String name,String key){
        Switch toggle=new Switch(this);
        toggle.setText(name);toggle.setTextSize(16);toggle.setTextColor(INK);
        toggle.setPadding(dp(16),dp(6),dp(16),dp(6));toggle.setMinHeight(dp(54));
        toggle.setSwitchPadding(dp(12));toggle.setChecked(p.getBoolean(key,true));
        toggle.setOnCheckedChangeListener((b,on)->{
            p.edit().putBoolean(key,on).apply();
            refresh();
        });
        parent.addView(toggle,lp(-1,-2,0));
    }
    private void requestSaved(){
        if(manager==null||!manager.isEnabled()){
            new AlertDialog.Builder(this).setTitle("Автозаполнение выключено")
                .setMessage("В настройках телефона найдите «Автозаполнение» и выберите менеджер паролей, где хранится запись Dreamehome. Затем вернитесь сюда.")
                .setPositiveButton("Настройки",(d,i)->{
                    try{startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS));}
                    catch(ActivityNotFoundException e){toast("Откройте настройки телефона.");}
                }).setNegativeButton("Закрыть",null).show();return;
        }
        View target=email.length()==0?email:pass;
        target.requestFocus();
        try{filling=true;manager.requestAutofill(target);}
        catch(RuntimeException e){filling=false;toast("Автозаполнение недоступно. Нажмите «Помощь со входом».");}
    }
    private void pickEmail(){
        filling=false;
        try{
            Intent picker=AccountManager.newChooseAccountIntent(null,null,new String[]{"com.google"},
                "Вставить только почту для Dreamehome",null,null,null);
            startActivityForResult(picker,PICK_EMAIL);
        }catch(ActivityNotFoundException|SecurityException ex){toast("Выбор адреса недоступен на этом устройстве.");}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request!=PICK_EMAIL||result!=RESULT_OK||data==null||p.contains("auth")||Control.busy)return;
        String chosen=data.getStringExtra(AccountManager.KEY_ACCOUNT_NAME);
        if(!"com.google".equals(data.getStringExtra(AccountManager.KEY_ACCOUNT_TYPE))||chosen==null||
                !android.util.Patterns.EMAIL_ADDRESS.matcher(chosen).matches()){toast("Не удалось выбрать адрес.");return;}
        if(!chosen.equalsIgnoreCase(email.getText().toString().trim()))pass.getText().clear();
        email.setText(chosen);pass.requestFocus();
    }
    private void loginHelp(){
        new AlertDialog.Builder(this).setTitle("Вход в существующий аккаунт")
            .setMessage("Для Жужика используйте тот же аккаунт, в котором уже есть робот.\n\nЕсли менеджер паролей разрешает поиск, выберите сохранённую запись Dreamehome и нажмите «Войти и проверить». Менеджер может показывать только записи для этого приложения.\n\nВ официальном Dreamehome можно проверить привязку Google в разделе «Аккаунт» → «Сторонний логин». Этот вход действует внутри Dreamehome. «Жужик» не получает его сеанс. Выбор адреса Google заполняет только почту.")
            .setPositiveButton("Открыть Dreamehome",(d,i)->{
                Intent target=getPackageManager().getLaunchIntentForPackage(DREAME_APP);
                if(target==null){toast("Приложение Dreamehome не найдено.");return;}
                try{startActivity(target);}catch(ActivityNotFoundException|SecurityException ex){toast("Откройте Dreamehome на телефоне.");}
            }).setNegativeButton("Закрыть",null).show();
    }
    @Override protected void onDestroy(){
        if(probe!=null)probe.stop();
        if(manager!=null)try{manager.unregisterCallback(callback);}catch(RuntimeException ignored){}
        super.onDestroy();
    }
    void doLogin(){
        if(!login.isEnabled()||p.contains("auth"))return;
        String user=email.getText().toString().trim();
        if(user.isEmpty()||pass.length()==0){
            (user.isEmpty()?email:pass).setError("Заполните это поле");return;
        }
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(pass.getWindowToken(),0);
        filling=false;
        if(manager!=null)try{manager.cancel();}catch(RuntimeException ignored){}
        logging=true;
        p.edit().putString("message","Подключаюсь к Dreame…").apply();
        Control.signIn=new String[]{user,pass.getText().toString()};
        start("login");
    }
    private void confirm(boolean auto){
        consentPack=p.getString("pack","");
        boolean fromMac=Voice.laptop(consentPack);
        String msg=(fromMac?"Сначала отключите другие способы автосмены. Телефон установит первый набор JP01. ":"")+
            (auto?"После уборки или замеченного возврата на базу телефон записывает один полный пакет. Оповещения приходят только при проблемах. Служебную строку Android можно скрыть в «Уведомлениях». Если история потеряна, телефон установит новый набор сразу.":
             "Телефон один раз запишет новый набор, даже если уборки не было. Настройка автосмены сохранится.")+
             "\n\nКаждая запись занимает около 12 МБ. Оставьте телефон в домашней сети. Не запускайте уборку до подтверждения.";
        new AlertDialog.Builder(this).setTitle(auto?"Включить автосмену?":"Сменить реплики сейчас?").setMessage(msg)
            .setNegativeButton("Отмена",null).setPositiveButton(auto?"Включить":"Сменить",(d,i)->{
                if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED&&!p.getBoolean("askedAlerts",false)){
                    p.edit().putBoolean("askedAlerts",true).apply();
                    pending=auto?"auto":"manual";requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},107);
                }else start(auto?"auto":"manual");
            }).show();
    }
    @Override public void onRequestPermissionsResult(int code,String[] perms,int[] results){
        super.onRequestPermissionsResult(code,perms,results);
        if(code==107&&pending!=null){String action=pending;pending=null;start(action);}
    }
    private void start(String action){
        if(preview)return;
        if("manual".equals(action)||"auto".equals(action)){
            if(consentPack==null||!consentPack.equals(p.getString("pack",""))){toast("Пакет уже сменился. Проверьте связь.");return;}
            p.edit().putString("consent",consentPack).apply();
        }
        try{
            Intent i=new Intent(this,Control.class).setAction(action);
            if(action.equals("stop")){p.edit().putBoolean("auto",false).apply();startService(i);}
            else if(Control.foregroundAction(action))startForegroundService(i);
            else startService(i);
            blocked=SystemClock.elapsedRealtime()+1100;refresh();
        }catch(RuntimeException e){
            Control.signIn=null;logging=false;
            p.edit().putString("message","Android не запустил службу. Проверьте настройки приложения.").apply();
            refresh();
        }
    }
    private void show(View v,boolean yes){v.setVisibility(yes?View.VISIBLE:View.GONE);}
    private void can(View v,boolean yes){v.setEnabled(yes);v.setAlpha(yes?1:.53f);}
    private void fill(TextView v,String s){if(!v.getText().toString().equals(s))v.setText(s);}
    private void refresh(){
        if(preview)return;
        boolean logged=p.contains("auth"),auto=p.getBoolean("auto",false),active=Control.running;
        boolean busy=Control.busy||Control.writing||active&&!auto||SystemClock.elapsedRealtime()<blocked;
        if(logging&&!busy)logging=false;
        if(logged){if(pass.length()>0)pass.getText().clear();if(email.length()>0)email.getText().clear();}
        boolean showSign=!logged||logging;
        if(showSign)getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        show(credentials,showSign);show(actions,!showSign);show(bind,!showSign);show(logout,!showSign&&!auto);
        if(showSign){
            boolean waiting=logging||active;
            show(progress,waiting);
            email.setEnabled(!waiting);pass.setEnabled(!waiting);
            fill(login,waiting?"Проверяю…":"Войти и проверить");
            String result=p.getString("message","");
            show(feedback,!result.isEmpty());
            feedback.setTextColor(waiting?GREEN:0xFFFF9985);
            fill(feedback,result);
        }
        String recent=p.getString("net","");
        show(net,!recent.isEmpty());fill(net,"Облако Dreame · "+recent);
        fill(routing,"Сеть и VPN   ·   "+Routes.NAMES[Routes.mode(p.getInt("routing",0))]);can(routing,!busy);
        boolean localReady=p.getBoolean("localReady",true);
        String code=p.getString("pack","");boolean mine=Voice.laptop(code)||Voice.phone(code);
        fill(caption,Control.writing?"ПЕРЕДАЧА":auto&&active?"●  АВТОСМЕНА":!logged?"ГОЛОС РОБОТА":auto?"АВТО · ПАУЗА":"ВРУЧНУЮ");
        caption.setTextColor(auto&&active?GREEN:GOLD);
        String msg=p.getString("message","");
        boolean showPack=p.getBoolean(SHOW_PACK,true),showCount=p.getBoolean(SHOW_COUNT,true);
        show(columns[1],showPack);show(columns[2],showCount);
        fill(status,logged?HomeDisplay.message(msg,showPack,showCount):"Я слышал, тут кому-то опять лень подмести.");
        String[] parts=p.getString("robot","").split("·");
        fill(robot,!logged?"Привет!":parts.length==4?parts[0].trim():"Жужик");
        show((View)values[0].getParent().getParent(),logged);
        for(int i=0;i<3;i++)fill(values[i],parts.length==4?parts[i+1].replace("Уборок","").trim():"—");
        int battery=-1;
        if(logged&&parts.length==4)try{battery=Integer.parseInt(parts[1].replace("%","").trim());}catch(NumberFormatException ignored){}
        face.charge(battery);
        String updated=HomeDisplay.last(p.getString("last",""),showPack);long when=p.getLong("checked",0);
        fill(last,(updated.isEmpty()?"Ещё нет подтверждённых смен":"Последняя смена   "+updated)+
            (when>0?"\nПроверка связи   "+new java.text.SimpleDateFormat("dd.MM в HH:mm",Locale.US).format(new Date(when)):""));
        if(page==1)syncSelected();
        fill(primary,auto&&active?"Выключить автосмену":"Включить автосмену");
        can(primary,auto&&active?!Control.writing:!busy&&mine&&localReady&&p.contains("home"));
        can(manual,!busy&&mine&&localReady&&p.contains("home"));can(check,!busy);can(login,!busy);can(fillPass,!busy);can(chooseMail,!busy);can(logout,!busy);can(bind,!busy);
    }
    private void routes(){
        int mode=Routes.mode(p.getInt("routing",0));
        LinearLayout box=box(null,0,20,0);
        text(box,CloudRoute.vpn(this)?"Android видит VPN. Правила исключений здесь не видны.":"Android не показывает VPN.",15,INK,0,true);
        RadioGroup group=new RadioGroup(this);
        for(int i=0;i<Routes.NAMES.length;i++){
            RadioButton radio=new RadioButton(this);radio.setText(Routes.NAMES[i]);radio.setTextSize(16);
            radio.setId(View.generateViewId());radio.setMinHeight(dp(46));
            group.addView(radio);if(mode==i)radio.setChecked(true);
        }
        box.addView(group,lp(-1,-2,8));
        String[] explain={
            "При активном VPN сначала используется сеть Android. Если подключение не установлено, приложение может попробовать прямой Wi-Fi, когда Android это разрешает.",
            "Только системный маршрут телефона, включая активный VPN. Прямого резервного подключения к Dreame не будет.",
            "Облако Dreame через домашний Wi-Fi. Некоторые VPN могут запрещать прямое соединение."};
        TextView detail=text(box,explain[mode],14,MUTED,8,false);
        group.setOnCheckedChangeListener((g,id)->{
            int i=g.indexOfChild(g.findViewById(id));if(i>=0)detail.setText(explain[i]);
        });
        text(box,"Маршрут выше относится к облаку Dreame. Файл робот забирает с телефона отдельно по домашнему Wi-Fi.",14,MUTED,10,false);
        ScrollView scroll=new ScrollView(this);scroll.addView(box);
        new AlertDialog.Builder(this).setTitle("Сеть и VPN").setView(scroll)
            .setPositiveButton(p.contains("auth")?"Сохранить и проверить":"Сохранить",(d,i)->{
                if(Control.writing||Control.busy){toast("Дождитесь окончания операции.");return;}
                int modeIndex=group.indexOfChild(group.findViewById(group.getCheckedRadioButtonId()));
                p.edit().putInt("routing",Routes.mode(modeIndex)).remove("net").apply();
                if(p.contains("auth"))start("check");else toast("Режим сети сохранён.");
            }).setNegativeButton("Отмена",null).show();
    }
    private void channel(String id){
        try{startActivity(Notices.settings(this,id));}
        catch(RuntimeException e){
            try{startActivity(new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,getPackageName()));}
            catch(ActivityNotFoundException no){toast("Откройте настройки уведомлений приложения через Android.");}
        }
    }
    private void alerts(){
        NotificationManager nm=getSystemService(NotificationManager.class);
        boolean allowed=nm.areNotificationsEnabled()&&nm.getNotificationChannel(Notices.ISSUES).getImportance()!=NotificationManager.IMPORTANCE_NONE;
        boolean service=nm.getNotificationChannel(Notices.STATUS).getImportance()!=NotificationManager.IMPORTANCE_NONE;
        LinearLayout box=box(null,0,20,0);
        text(box,"Важные проблемы",18,INK,0,true);
        text(box,"Сбой передачи, потеря сети при ожидающей смене, истёкший вход или остановка автосмены. Обычные события остаются в приложении.",15,MUTED,6,false);
        button(box,allowed?"Настроить предупреждения":"Разрешить предупреждения",MINT,GREEN,10,v->{
            if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED&&
                    !p.getBoolean("askedAlerts",false)){
                p.edit().putBoolean("askedAlerts",true).apply();
                requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},108);
            }else if(!nm.areNotificationsEnabled()){
                try{startActivity(new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,getPackageName()));}
                catch(ActivityNotFoundException ex){channel(Notices.ISSUES);}
            }else channel(Notices.ISSUES);
        });
        text(box,"Фоновая служба",18,INK,19,true);
        text(box,"Android требует строку для постоянной службы. Чтобы убрать её из шторки, отключите только категорию «Фоновая служба». Оставьте «Важные проблемы» включёнными.",15,MUTED,6,false);
        button(box,service?"Скрыть служебную строку":"Настроить служебную строку",PAPER,GREEN,10,v->channel(Notices.STATUS));
        ScrollView scroll=new ScrollView(this);scroll.addView(box);
        new AlertDialog.Builder(this).setTitle("Уведомления").setView(scroll).setPositiveButton("Готово",null).show();
    }
    private void help(){
        new AlertDialog.Builder(this).setTitle("Жужик без MacBook").setMessage(
            "1. Войдите дома. Отключите автосмену в Home Assistant. Дождитесь, пока робот на базе закончит обслуживание, заряд нужен от 20%.\n\n"+
            "2. Один раз включите автосмену. После подтверждения JP01 запускайте уборку как обычно. Для работы в фоне разрешите уведомления и выберите режим батареи «Без ограничений» в настройках телефона.\n\n"+
            "3. Телефон учитывает счётчик и замеченные выезды. Если вы вернули робота голосом, он должен успеть увидеть движение к базе. В момент стыковки звучит прежний набор. Очень короткий выезд можно пропустить. В таком случае нажмите «Сменить сейчас» один раз на свободной базе.\n\n"+
            "4. Если Android остановил службу, откройте приложение. «Сменить сейчас» загружает один набор вручную. Если вы дома, но телефон ждёт Wi-Fi, нажмите «Это мой Wi-Fi».\n\n"+
            "Выключение автосмены оставляет последний набор. Для возврата к заводскому голосу выберите русский в Dreamehome.")
            .setPositiveButton("Понятно",null).setNeutralButton("Настройки",(d,i)->{
                try{startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.parse("package:"+getPackageName())));}
                catch(Exception e){toast("Откройте настройки приложения Жужик.");}
            }).show();
    }
    private void diagnostic(){
        String s=p.getString("diag","Нет данных от робота.")+"\nAndroid видит VPN · "+(CloudRoute.vpn(this)?"да":"нет")+" · "+Routes.NAMES[Routes.mode(p.getInt("routing",0))]+" · "+p.getString("net","ещё нет проверки")+"\nAndroid API "+Build.VERSION.SDK_INT+" · авто "+p.getBoolean("auto",false)+" · служба "+Control.running+"\n"+p.getString("cycle","")+
            "\n"+p.getString("message","")+"\nПередача · "+p.getString("delivery",p.getString("issueText","нет данных"))+
            "\nПроверка с Mac · "+p.getString("probe","ещё не проводилась")+"\nПоследняя ошибка · "+p.getString("fault","нет");
        new AlertDialog.Builder(this).setTitle("Диагностика").setMessage(s).setPositiveButton("Закрыть",null)
            .setNeutralButton("Скопировать",(d,i)->getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Жужик",s))).show();
    }
    private void toast(String text){Toast.makeText(this,text,Toast.LENGTH_LONG).show();}
    private void navigate(int n){
        if(page!=n)silence();
        page=n;show(root,n!=1);show(home,n==0);show(settings,n==2);show(library,n==1);
        root.scrollTo(0,0);
        if(n!=1&&search!=null){
            getSystemService(InputMethodManager.class).hideSoftInputFromWindow(search.getWindowToken(),0);
            search.clearFocus();
        }
        for(int i=0;i<3;i++){
            int color=i==n?GOLD:MUTED;
            nav[i].setTextColor(color);nav[i].setSelected(i==n);
            nav[i].setCompoundDrawables(null,new ConsoleArt.Symbol(i,color,dp(22)),null,null);
        }
        if(n==1)syncSelected();
    }
    @Override public void onBackPressed(){if(page==1&&search!=null&&(search.length()>0||!section.isEmpty()))up();else if(page!=0)navigate(0);else super.onBackPressed();}
    private void history(){
        String device=p.getString("linkedDevice","");
        String data=p.getString(device+"log",p.getString("last",""));
        new AlertDialog.Builder(this).setTitle("История смен").setMessage(data.isEmpty()?"Пока нет подтверждённых передач.":data.replace("\n","\n\n"))
            .setPositiveButton("Закрыть",null).show();
    }
    private void silence(){
        if(player!=null){player.release();player=null;}
        if(!playing.isEmpty()){playing="";if(rows!=null)rows.notifyDataSetChanged();}
    }
    private void play(int id){
        if(playing.equals(""+id)){silence();return;}
        silence();
        try(AssetFileDescriptor fd=getAssets().openFd("audio/"+id+".ogg")){
            player=new MediaPlayer();player.setDataSource(fd.getFileDescriptor(),fd.getStartOffset(),fd.getLength());
            player.setOnCompletionListener(mp->{if(player==mp)silence();});
            player.setOnPreparedListener(mp->{if(player==mp)mp.start();});
            player.setOnErrorListener((mp,w,e)->{if(player==mp){silence();toast("Не удалось воспроизвести запись.");}return true;});
            playing=""+id;rows.notifyDataSetChanged();player.prepareAsync();
        }catch(Exception e){silence();toast("Не удалось открыть запись.");}
    }
    private void syncSelected(){
        if(preview)return;
        if(voices==null||search==null)return;
        String pack=p.getString("pack","");
        String saved=p.getString(p.getString("linkedDevice","")+"state","");
        String next=pack+saved;
        if(next.equals(previousState))return;
        previousState=next;selected.clear();assigned.clear();
        try{
            JsonObject state="JZ63".equals(pack)?voices.initial:JsonParser.parseString(saved).getAsJsonObject();
            if("JZ63".equals(pack)||pack.equals(Voice.str(state,"pack"))){
                JsonObject picks=state.getAsJsonObject("picks");
                for(String k:voices.pools.keySet()){
                    JsonObject entry=picks.getAsJsonObject(k);
                    if(entry==null)entry=voices.initial.getAsJsonObject("picks").getAsJsonObject(k);
                    if(entry.has("legacy"))continue;
                    String id=Voice.str(entry,"id");selected.add(id);
                    String slot=k;
                    if(k.equals("7"))for(int a:Voice.ALSO)slot+=", "+a;
                    assigned.put(id,assigned.containsKey(id)?assigned.get(id)+", "+slot:slot);
                }
            }
        }catch(RuntimeException ignored){selected.clear();}
        if(search!=null)filter();
    }
    private static String normalize(String s){return s.toLowerCase(Locale.ROOT).replace('ё','е').trim();}
    private JsonObject sections;
    private String section="",event="";
    private TextView heading;
    private int categoryPos,actionPos;
    private final Map<String,String> titles=new HashMap<>(),totals=new HashMap<>();
    private void up(){
        if(search.length()>0){search.setText("");return;}
        silence();
        if(!event.isEmpty()){event="";filter();clips.setSelection(actionPos);}
        else if(!section.isEmpty()){section="";filter();clips.setSelection(categoryPos);}
    }
    private void filter(){
        String q=normalize(search.getText().toString());
        filtered.clear();totals.clear();
        int count=0;
        if(!q.isEmpty()){
            for(String i:ids)if(index.get(i).contains(q))filtered.add(i);
            count=filtered.size();
        }else{
            for(String name:sections.keySet()){
                if(!section.isEmpty()&&!section.equals(name))continue;
                int groupSize=0;
                for(JsonElement key:sections.getAsJsonArray(name)){
                    String k=key.getAsString();if(!event.isEmpty()&&!event.equals(k))continue;
                    int size=0;
                    for(JsonElement a:voices.pools.getAsJsonArray(k)){
                        size++;if(!event.isEmpty())filtered.add(a.getAsString());
                    }
                    if(size==0)continue;
                    if(!section.isEmpty()&&event.isEmpty()){filtered.add("@"+k);totals.put("@"+k,""+size);}
                    groupSize+=size;
                }
                if(groupSize==0)continue;
                if(section.isEmpty()){filtered.add("#"+name);totals.put("#"+name,""+groupSize);}
                count+=groupSize;
            }
        }
        heading.setText(!q.isEmpty()?"‹  Результаты поиска":section.isEmpty()?"Реплики":"‹  "+(event.isEmpty()?section:titles.get(event)));
        heading.setTextSize(section.isEmpty()&&q.isEmpty()?29:21);
        heading.setClickable(!section.isEmpty()||!q.isEmpty());
        String hint=(!q.isEmpty()||!event.isEmpty())?(selected.isEmpty()?"":"   ·   ● "+p.getString("pack","")):
            "  ·  "+(section.isEmpty()?"Разделов ":"Действий ")+filtered.size();
        found.setText(count==0?"Нет записей":"Записей "+count+hint);
        rows.notifyDataSetChanged();clips.setSelection(0);
    }
    private void listen(){
        heading=text(library,"Реплики",29,INK,0,true);heading.setMinHeight(dp(46));heading.setGravity(Gravity.CENTER_VERTICAL);
        heading.setOnClickListener(v->up());
        try{sections=Voice.json(getAssets().open("sections.json"));}catch(Exception e){voices=null;}
        if(voices==null){text(library,"Проверьте установку приложения.",16,MUTED,18,false);return;}
        for(String name:sections.keySet())for(JsonElement item:sections.getAsJsonArray(name)){
            String k=item.getAsString();
            String slots=k+(k.equals("7")?Arrays.toString(Voice.ALSO):"");
            JsonArray pool=voices.pools.getAsJsonArray(k);
            titles.put(k,voices.lines.getAsJsonArray(pool.get(0).getAsString()).get(1).getAsString());
            for(JsonElement track:pool){
                String id=track.getAsString();JsonArray v=voices.lines.getAsJsonArray(id);
                String label=v.get(0).getAsString()+"   ·   "+titles.get(k);
                ids.add(id);labels.put(id,label);index.put(id,normalize(name+" "+label+" "+slots+" "+v.get(2).getAsString()));
            }
        }
        search=new EditText(this);search.setSingleLine(true);search.setHint("Фраза, действие или номер");
        search.setTextSize(16);search.setTextColor(INK);search.setHintTextColor(MUTED);search.setBackground(bg(WHITE,15));
        search.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        search.setPadding(dp(16),dp(13),dp(12),dp(13));library.addView(search,lp(-1,-2,10));
        LinearLayout filters=box(library,0,0,1);filters.setOrientation(LinearLayout.HORIZONTAL);filters.setGravity(Gravity.CENTER_VERTICAL);
        found=text(filters,"",13,GREEN,0,false);found.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        search.setHint("Поиск по всем разделам");
        clips=new ListView(this);clips.setDivider(null);clips.setVerticalScrollBarEnabled(false);
        rows=new ArrayAdapter<String>(this,android.R.layout.simple_list_item_1,filtered){
            public int getViewTypeCount(){return 2;}
            public int getItemViewType(int pos){return Character.isDigit(getItem(pos).charAt(0))?0:1;}
            public View getView(int pos,View view,ViewGroup parent){
                String id=getItem(pos);boolean on=playing.equals(id);
                if(getItemViewType(pos)==1){
                    LinearLayout row=(LinearLayout)view;
                    if(row==null){
                        row=box(null,0,0,0);row.setPadding(0,dp(3),0,dp(3));
                        LinearLayout inside=box(row,WHITE,0,0);inside.setOrientation(LinearLayout.HORIZONTAL);inside.setGravity(Gravity.CENTER_VERTICAL);
                        inside.setPadding(dp(16),dp(15),dp(14),dp(15));
                        TextView name=text(inside,"",16,INK,0,true);name.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
                        TextView n=text(inside,"",15,GOLD,0,true);n.setLayoutParams(lp(-2,-2,0));n.setPadding(dp(8),0,0,0);
                    }
                    LinearLayout inside=(LinearLayout)row.getChildAt(0);
                    ((TextView)inside.getChildAt(0)).setText(id.startsWith("#")?id.substring(1):titles.get(id.substring(1)));
                    ((TextView)inside.getChildAt(1)).setText(totals.get(id)+"    ›");
                    return row;
                }
                LinearLayout line=(LinearLayout)view;
                if(line==null){
                    line=box(null,0,0,0);line.setPadding(dp(2),dp(14),dp(2),dp(14));
                    line.setOrientation(LinearLayout.HORIZONTAL);line.setGravity(Gravity.CENTER_VERTICAL);
                    TextView icon=text(line,"",15,PAPER,0,true);icon.setGravity(Gravity.CENTER);icon.setLayoutParams(lp(dp(38),dp(38),0));
                    LinearLayout stack=box(line,0,0,0);stack.setPadding(dp(14),0,0,0);
                    text(stack,"",13,GOLD,0,true);text(stack,"",16,INK,4,false);
                }
                TextView icon=(TextView)line.getChildAt(0);icon.setText(on?"■":"▶");icon.setBackground(bg(on?GOLD:MINT,20));icon.setTextColor(on?PAPER:GREEN);
                LinearLayout stack=(LinearLayout)line.getChildAt(1);
                TextView label=(TextView)stack.getChildAt(0);
                String lineTitle=labels.get(id);
                if(selected.contains(id)){
                    String value=assigned.get(id);
                    if(value!=null && !event.isEmpty() && search.length()==0){
                        String number=voices.lines.getAsJsonArray(id).get(0).getAsString();
                        lineTitle=number+"   ·   "+(value.contains(",")?"Сигналы ":"Сигнал ")+value;
                    }
                    lineTitle="●  "+lineTitle;
                }
                label.setText(lineTitle);
                label.setTextColor(selected.contains(id)?GREEN:GOLD);
                ((TextView)stack.getChildAt(1)).setText(voices.lines.getAsJsonArray(id).get(2).getAsString());
                return line;
            }
        };
        clips.setAdapter(rows);clips.setOnItemClickListener((v,row,pos,id)->{
            getSystemService(InputMethodManager.class).hideSoftInputFromWindow(search.getWindowToken(),0);
            String item=filtered.get(pos);
            if(item.startsWith("#")){categoryPos=pos;section=item.substring(1);filter();}
            else if(item.startsWith("@")){actionPos=pos;event=item.substring(1);filter();}
            else play(Integer.parseInt(item));
        });
        library.addView(clips,new LinearLayout.LayoutParams(-1,0,1));
        search.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence t,int a,int b,int c){}
            public void onTextChanged(CharSequence t,int a,int b,int c){}
            public void afterTextChanged(android.text.Editable t){silence();filter();}
        });
        library.setFocusableInTouchMode(true);filter();
    }
    @Override public void onResume(){super.onResume();face.setActive(true);Control.showApp(true);ticker.run();}
    @Override public void onPause(){face.setActive(false);Control.showApp(false);h.removeCallbacks(ticker);silence();super.onPause();}
}
