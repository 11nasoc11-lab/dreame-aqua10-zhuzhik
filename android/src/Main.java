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
    private static final int PAPER=0xFFF5F5EF, INK=0xFF153C34, MUTED=0xFF4F665E, GREEN=0xFF10604D,
        MINT=0xFFE1F4E7, GOLD=0xFFFFD477, WHITE=Color.WHITE, DARK=0xFF10483E;
    private SharedPreferences p;
    private TextView status,caption,robot,last,feedback,net;
    private Button routing;
    private boolean logging;
    private ProgressBar progress;
    private boolean preview;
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
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x2613332B),bg(color,16),bg(WHITE,16)));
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
        ScrollView root=new ScrollView(this);root.setBackgroundColor(PAPER);
        if(Build.VERSION.SDK_INT>=30)getWindow().setDecorFitsSystemWindows(false);
        if(Build.VERSION.SDK_INT>=30)root.setOnApplyWindowInsetsListener((v,insets)->{
            android.graphics.Insets a=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
            v.setPadding(a.left,a.top,a.right,a.bottom);return insets;});
        LinearLayout body=box(null,0,16,0);
        root.addView(body,new ScrollView.LayoutParams(-1,-2));
        LinearLayout head=box(body,DARK,20,0);
        LinearLayout title=box(head,0,0,0);title.setOrientation(LinearLayout.HORIZONTAL);title.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout stack=box(title,0,0,0);stack.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        caption=text(stack,"ОЗВУЧКА   /   DREAME",12,GOLD,0,true);caption.setLetterSpacing(0.08f);
        text(stack,"Жужик",34,WHITE,2,true);
        ImageView mark=new ImageView(this);mark.setImageResource(R.drawable.icon);title.addView(mark,lp(dp(76),dp(76),0));
        status=text(head,"",17,WHITE,10,false);
        robot=text(head,"",14,0xFFCBE7D9,10,true);last=text(head,"",13,0xFFCBE7D9,4,false);
        net=text(head,"",13,GOLD,7,false);
        credentials=box(body,WHITE,18,14);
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
        feedback=text(credentials,"",15,0xFF903921,8,true);
        login=button(credentials,"Войти и проверить",GREEN,WHITE,12,v->doLogin());
        pass.setOnEditorActionListener((v,id,e)->{
            if(id!=EditorInfo.IME_ACTION_DONE)return false;
            login.performClick();return true;
        });
        fillPass=button(credentials,"Автозаполнение Android",PAPER,GREEN,8,v->requestSaved());
        chooseMail=button(credentials,"Выбрать только адрес Google",PAPER,GREEN,8,v->pickEmail());
        button(credentials,"Помощь со входом",WHITE,GREEN,0,v->loginHelp());
        text(credentials,"При входе проверяется только связь. «Жужик» не хранит пароль. Сеанс Dreame зашифрован на телефоне.",13,MUTED,12,false);
        actions=box(body,WHITE,18,14);
        text(actions,"Смена реплик",21,INK,0,true);
        text(actions,"После уборки телефон соберёт новый набор и передаст его на базу по Wi-Fi.",15,MUTED,6,false);
        primary=button(actions,"Включить автосмену",GREEN,WHITE,14,v->{
            if(p.getBoolean("auto",false)&&Control.running)start("stop");
            else confirm(true);
        });
        manual=button(actions,"Сменить сейчас",GOLD,INK,9,v->confirm(false));
        check=button(actions,"Проверить связь",MINT,GREEN,9,v->start("check"));
        grumble=new Switch(this);grumble.setText("Ворчание при уборке");grumble.setTextColor(INK);grumble.setTextSize(16);
        grumble.setSwitchPadding(dp(12));grumble.setMinHeight(dp(48));grumble.setChecked(p.getBoolean("grumble",false));
        grumble.setOnCheckedChangeListener((b,on)->p.edit().putBoolean("grumble",on).apply());actions.addView(grumble,lp(-1,-2,10));
        text(actions,"Иногда с 09:00 до 21:00 по Москве в режиме автосмены. Использует команду «Найти робот» не чаще раза за уборку.",14,MUTED,0,false);
        routing=button(body,"Сеть и VPN",MINT,GREEN,12,v->routes());
        if(!preview)button(body,"Уведомления",WHITE,GREEN,8,v->alerts());
        LinearLayout library=box(body,WHITE,18,14);
        text(library,"107 реплик",21,INK,0,true);
        text(library,"24 события  ·  Прослушивание на телефоне",14,MUTED,5,false);
        button(library,"Послушать реплики",MINT,GREEN,13,v->listen());
        if(!preview)button(body,"Как это работает",PAPER,GREEN,8,v->help());
        bind=button(body,"Это мой Wi-Fi",PAPER,GREEN,0,v->new AlertDialog.Builder(this).setTitle("Обновить домашнюю сеть?")
            .setMessage("Подтвердите, только если телефон сейчас дома в одной сети с Жужиком. Приложение заново запомнит параметры сети.")
            .setPositiveButton("Подтвердить",(d,i)->start("bind")).setNegativeButton("Отмена",null).show());
        if(!preview)button(body,"Диагностика",PAPER,GREEN,0,v->diagnostic());
        logout=button(body,"Выйти из аккаунта",PAPER,0xFF944B3B,0,v->new AlertDialog.Builder(this)
            .setMessage("Удалить сохранённый сеанс с телефона? Установленная озвучка останется у Жужика.")
            .setPositiveButton("Выйти",(d,i)->start("forget")).setNegativeButton("Отмена",null).show());
        text(body,"AQUA10 ROLLER    /    1.2",12,MUTED,8,true).setGravity(Gravity.CENTER);
        setContentView(root);refresh();
        if(!preview&&p.contains("auth")&&p.getBoolean("auto",false)&&!Control.running)start("resume");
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
        String msg=(fromMac?"Сначала отключите автосмену в Home Assistant. Телефон установит первый набор JP01. ":"")+
            (auto?"Жужик будет получать новый набор после каждой уборки. Оповещения приходят только при проблемах. Служебную строку Android можно скрыть в «Уведомлениях». Если история потеряна, телефон установит новый набор сразу.":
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
        if(preview){
            show(credentials,false);show(actions,false);show(bind,false);show(logout,false);show(routing,false);
            fill(caption,"ОЗВУЧКА   /   ПРОСЛУШИВАНИЕ");
            fill(status,"Локальная сборка. Слушайте реплики на телефоне. Подключение к роботу отключено.");
            return;
        }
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
            feedback.setTextColor(waiting?GREEN:0xFF903921);
            fill(feedback,result);
        }
        String recent=p.getString("net","");
        show(net,!recent.isEmpty());fill(net,"Последний маршрут · "+recent);
        fill(routing,"Сеть и VPN   ·   "+Routes.NAMES[Routes.mode(p.getInt("routing",0))]);can(routing,!busy);
        boolean localReady=p.getBoolean("localReady",true);
        String code=p.getString("pack","");boolean mine=Voice.laptop(code)||Voice.phone(code);
        fill(caption,Control.writing?"ПЕРЕДАЧА":auto&&active?"АВТОСМЕНА   /   ВКЛ":!logged?"ОЗВУЧКА   /   DREAME":auto?"АВТОСМЕНА   /   ПАУЗА":"РУЧНОЙ РЕЖИМ");
        fill(status,p.getString("message","Я слышал, тут кому-то опять лень подмести."));
        String info=p.getString("robot","");fill(robot,info);show(robot,logged&&!info.isEmpty());
        String updated=p.getString("last","");long when=p.getLong("checked",0);
        fill(last,(when>0?"Проверка "+new java.text.SimpleDateFormat("dd.MM в HH:mm",Locale.US).format(new Date(when)):"")+
            (updated.isEmpty()?"":"\nПоследняя смена "+updated));show(last,logged&&when>0);
        fill(primary,auto&&active?"Выключить автосмену":"Включить автосмену");
        can(primary,auto&&active?!Control.writing:!busy&&mine&&localReady&&p.contains("home"));
        can(manual,!busy&&mine&&localReady&&p.contains("home"));can(check,!busy);can(login,!busy);can(fillPass,!busy);can(chooseMail,!busy);can(logout,!busy);can(bind,!busy);
    }
    private void routes(){
        int mode=Routes.mode(p.getInt("routing",0));
        LinearLayout box=box(null,0,20,0);
        text(box,CloudRoute.vpn(this)?"Android сообщает о подключении через VPN.":"Android не показывает VPN для приложения.",15,INK,0,true);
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
        text(box,"Для установки пакета Жужику нужен доступ к телефону в домашней сети. Если VPN её блокирует, разрешите локальную сеть или добавьте в исключения только «Жужик» (home.zhuzhik.community).",14,MUTED,10,false);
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
            "1. Войдите дома. Для первой передачи закройте MacBook. Дождитесь, пока робот на базе закончит обслуживание, заряд нужен от 20%.\n\n"+
            "2. Один раз включите автосмену. После подтверждения JP01 запускайте уборку как обычно. Для работы в фоне разрешите уведомления и выберите режим батареи «Без ограничений» в настройках телефона.\n\n"+
            "3. Телефон сверяет счётчик через Dreame. Если вы вернулись позже, он подготовит один новый набор. Внутри одной уборки события могут звучать одинаково.\n\n"+
            "4. Если Android остановил службу, откройте приложение. «Сменить сейчас» загружает один набор вручную. Если вы дома, но телефон ждёт Wi-Fi, нажмите «Это мой Wi-Fi».\n\n"+
            "Выключение автосмены оставляет последний набор. Для возврата к заводскому голосу выберите русский в Dreamehome.")
            .setPositiveButton("Понятно",null).setNeutralButton("Настройки",(d,i)->{
                try{startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.parse("package:"+getPackageName())));}
                catch(Exception e){toast("Откройте настройки приложения Жужик.");}
            }).show();
    }
    private void diagnostic(){
        String s=p.getString("diag","Нет данных от робота.")+"\nVPN для приложения "+CloudRoute.vpn(this)+" · "+Routes.NAMES[Routes.mode(p.getInt("routing",0))]+" · "+p.getString("net","ещё нет проверки")+"\nAndroid API "+Build.VERSION.SDK_INT+" · авто "+p.getBoolean("auto",false)+" · служба "+Control.running+
            "\n"+p.getString("message","")+"\nПрошлая ошибка · "+p.getString("fault","нет");
        new AlertDialog.Builder(this).setTitle("Диагностика").setMessage(s).setPositiveButton("Закрыть",null)
            .setNeutralButton("Скопировать",(d,i)->getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Жужик",s))).show();
    }
    private void toast(String text){Toast.makeText(this,text,Toast.LENGTH_LONG).show();}
    private void silence(){if(player!=null){player.release();player=null;}}
    private void play(int id){
        silence();
        try(AssetFileDescriptor fd=getAssets().openFd("audio/"+id+".ogg")){
            player=new MediaPlayer();player.setDataSource(fd.getFileDescriptor(),fd.getStartOffset(),fd.getLength());
            player.setOnCompletionListener(mp->silence());player.setOnPreparedListener(MediaPlayer::start);
            player.setOnErrorListener((mp,w,e)->{silence();toast("Не удалось воспроизвести запись.");return true;});
            player.prepareAsync();
        }catch(Exception e){silence();toast("Не удалось открыть запись.");}
    }
    private void listen(){
        if(voices==null){toast("Проверьте установку приложения.");return;}
        ArrayList<String> groups=new ArrayList<>(voices.pools.keySet());groups.remove("7");groups.add(0,"7");
        ArrayList<String> labels=new ArrayList<>();
        for(String event:groups)labels.add(voices.lines.getAsJsonArray(voices.pools.getAsJsonArray(event).get(0).getAsString()).get(1).getAsString());
        LinearLayout layout=box(null,0,16,0);
        Spinner select=new Spinner(this,Spinner.MODE_DIALOG);
        select.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,labels));
        layout.addView(select,lp(-1,dp(54),0));
        ScrollView scroller=new ScrollView(this);LinearLayout rows=box(null,0,0,0);scroller.addView(rows);
        layout.addView(scroller,lp(-1,Math.min(dp(370),getResources().getDisplayMetrics().heightPixels/2),5));
        select.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onNothingSelected(AdapterView<?> v){}
            public void onItemSelected(AdapterView<?> v,View item,int pos,long index){
                silence();rows.removeAllViews();scroller.scrollTo(0,0);
                for(JsonElement track:voices.pools.getAsJsonArray(groups.get(pos))){
                    JsonArray line=voices.lines.getAsJsonArray(track.getAsString());
                    Button b=button(rows,"▶  "+line.get(0).getAsString()+"    "+line.get(2).getAsString(),MINT,INK,8,w->play(track.getAsInt()));
                    b.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);b.setTextSize(15);
                }
            }
        });
        AlertDialog dialog=new AlertDialog.Builder(this).setView(layout).setPositiveButton("Готово",null).setNeutralButton("Стоп",null).create();
        dialog.setOnDismissListener(d->silence());dialog.show();
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->silence());
    }
    @Override public void onResume(){super.onResume();ticker.run();}
    @Override public void onPause(){h.removeCallbacks(ticker);silence();super.onPause();}
}
