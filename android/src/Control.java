package home.zhuzhik.community;
import android.app.*;
import android.content.*;
import android.net.*;
import android.os.*;
import java.util.*;
import java.io.*;
import java.net.*;
import java.security.*;

import java.util.concurrent.*;
import com.google.gson.*;
import static home.zhuzhik.community.Voice.*;
import static home.zhuzhik.community.Dreame.Problem;

public class Control extends Service {
    private CloudRoute route;
    private Notices notices;
    private boolean transfer,foreground;
    private ConnectivityManager.NetworkCallback primaryListener;
    static boolean foregroundAction(String action){
        return "resume".equals(action)||"manual".equals(action)||"auto".equals(action);
    }
    static volatile boolean running,writing,busy;
    private final BlockingQueue<String> commands=new LinkedBlockingQueue<>(1);
    private final Rotation plan=new Rotation(new SecureRandom());

    static volatile boolean visible;
    private static volatile Control live;
    static void showApp(boolean value){
        visible=value;
        Control service=live;
        if(value && service!=null && !busy && !writing && service.auto() && !service.cancel)
            service.commands.offer("resume");
    }
    private int cadence(int normal){return visible ? Math.min(7,normal) : normal;}
    private boolean matched;
    private ConnectivityManager.NetworkCallback listener;
    private volatile int failures;
    private static long now(){return System.currentTimeMillis();}
    private boolean auto(){return prefs.getBoolean("auto",false);}
    private void enable(boolean on){prefs.edit().putBoolean("auto",on).commit();}
    static volatile String[] signIn;
    private SharedPreferences prefs;
    private Safe safe;
    private Voice voice;
    private Dreame client;
    private String device;

    private volatile boolean cancel;
    private final ExecutorService work=Executors.newSingleThreadExecutor();
    static String reason(Throwable ex){
        if(ex instanceof Problem)return ex.getMessage();
        if(ex instanceof javax.net.ssl.SSLException)return "Не удалось подтвердить защищённое соединение с Dreame. Проверьте Wi-Fi, VPN и дату.";
        if(ex instanceof SocketTimeoutException)return "Dreame не отвечает. Проверьте домашний Wi-Fi и VPN.";
        if(ex instanceof GeneralSecurityException)return "Не удалось прочитать защищённый сеанс. Войдите заново.";
        if(ex instanceof UnknownHostException)return "Телефон не нашёл сервер Dreame. Проверьте интернет и выберите другой маршрут в «Сеть и VPN».";
        if(ex instanceof SocketException||ex instanceof SecurityException)return "Соединение заблокировано или прервано. Откройте «Сеть и VPN» и проверьте маршрут и доступ к локальной сети.";
        if(ex instanceof IOException)return "Нет связи с Dreame или роботом. Проверьте «Сеть и VPN».";
        return "Неожиданный ответ. Откройте диагностику и повторите проверку.";
    }
    static String stamp(){return new java.text.SimpleDateFormat("HH:mm",Locale.US).format(new Date());}
    void say(String text){
        if(!text.equals(prefs.getString("message","")))
            prefs.edit().putString("message",text).putString("time",stamp()).apply();
    }
    private void pending(boolean value){
        if(value!=prefs.getBoolean("pendingPack",false))prefs.edit().putBoolean("pendingPack",value).apply();
    }
    private void recovered(){
        if("UPLOAD".equals(prefs.getString("issue",""))||"MISMATCH".equals(prefs.getString("issue","")))return;
        if(!route.readOnly)notices.clear();
    }
    private Robot check()throws Exception{return check(false);}
    private Robot check(boolean speech)throws Exception{
        route.select(!matched);
        Robot r=speech?client.beforeSpeech():client.snapshot();
        prefs.edit().putString("diag",r.diagnostic()).putString("robot",r.description()).putString("pack",r.pack).putLong("checked",System.currentTimeMillis()).apply();
        if(!r.ready())plan.dock=-1;
        if(!r.complete())throw new Problem("Часть датчиков недоступна. Обновление заблокировано. Скопируйте диагностику.");
        if(!phone(r.pack)&&!laptop(r.pack)){
            if(auto())notices.warn(Alerts.Kind.MISMATCH,"На роботе другая озвучка. Проверьте выбранный пакет.");
            enable(false);throw new Problem("Активна другая озвучка. Приложение её не заменит.");
        }
        JsonObject pending=record("waiting");
        if(pending!=null&&str(pending,"pack").equals(r.pack)){
            String summary=r.pack+"   ·   "+new java.text.SimpleDateFormat("dd.MM   HH:mm",Locale.US).format(new Date())+"   ·   "+r.count+" уб.";
            String[] history=(summary+"\n"+prefs.getString(device+"log","")).split("\n");
            String log=android.text.TextUtils.join("\n",Arrays.copyOf(history,Math.min(8,history.length)));
            if(!prefs.edit().putString(device+"log",log).putString(device+"state",pending.toString()).remove(device+"waiting").putString("last",r.pack+" · "+new java.text.SimpleDateFormat("dd.MM в HH:mm",Locale.US).format(new Date())).commit())throw new IOException();
            pending(false);notices.clear();prefs.edit().remove("cycle").apply();
        }
        if(!device.equals(prefs.getString("linkedDevice","")))prefs.edit().putString("linkedDevice",device).apply();
        if(auto() && matched && !route.readOnly && !cancel && !writing && record("waiting")==null){
            JsonObject confirmed=record("state");
            if(Rotation.observe(r,confirmed,now())){
                if(!prefs.edit().putString(device+"state",confirmed.toString()).commit())throw new IOException();
            }
            if(Rotation.linked(r,confirmed)){
                String info="Последний пакет · уборок "+num(confirmed,"counter")+" · "+(Rotation.observed(confirmed)?"выезд замечен":"ожидание выезда");
                if(!info.equals(prefs.getString("cycle","")))prefs.edit().putString("cycle",info).apply();
            }
        }
        return r;
    }
    private JsonObject record(String k){
        String s=prefs.getString(device+k,"");
        return s.isEmpty()?null:JsonParser.parseString(s).getAsJsonObject();
    }
    private void rest(int seconds)throws Exception{
        for(int i=0;i<seconds;i++){if(cancel&&!writing)throw new InterruptedException();Thread.sleep(1000);}
    }
    void upload(Robot before,JsonObject prev)throws Exception{
        if(!before.ready())throw new Problem("Нужна свободная база, заряд от 20% и отсутствие ошибок.");
        if(cancel)throw new InterruptedException();
        route.requireHome();
        transfer=true;pending(true);writing=true;
        File temp=File.createTempFile("voice-",".tar.gz",getCacheDir());
        PowerManager.WakeLock lock=getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"Zhuzhik:voice");
        try{
            lock.acquire(150000);
            say("Собираю новый пакет. Оставьте телефон в сети.");
            JsonObject next=voice.next(prev,before.pack,before.count);
            voice.assemble(next,temp);
            String nextID=str(next,"pack");
            MessageDigest md=MessageDigest.getInstance("MD5");
            try(InputStream f=new FileInputStream(temp)){byte[] b=new byte[32768];int n;while((n=f.read(b))!=-1)md.update(b,0,n);}
            String digest=hex(md.digest());
            Robot now=check();
            if(cancel||!now.ready()||!now.pack.equals(before.pack)||now.count!=before.count)throw new Problem("Состояние изменилось. Передача отменена.");
            route.requireHome();
            try(Share share=LocalLink.open(route,temp)){
                route.requireHome();
                Rotation.stamp(now,prev,next,now());
                next.addProperty("sentAt",now());
                if(!prefs.edit().putString(device+"waiting",next.toString()).commit())throw new IOException();
                say("Передаю "+nextID+". Не начинайте уборку.");
                boolean accepted=false;
                try{
                try{client.install(nextID,share.url,digest,temp.length());accepted=true;}
                catch(IOException ex){if(ex instanceof Problem)throw ex;/* Lost reply: keep serving, never submit twice. */}
                long deadline=SystemClock.elapsedRealtime()+85000;
                while(SystemClock.elapsedRealtime()<deadline){
                    rest(5);
                    Robot after;
                    try{after=check();}catch(IOException ex){if(ex instanceof Problem)throw ex;continue;}
                    if(after.pack.equals(nextID)){
                        pending(false);notices.clear();transfer=false;
                        say("Установлен "+nextID+" · "+after.count+" уборок. Готово!");return;
                    }
                    if(!after.pack.equals(before.pack))throw new Problem("Изменился голосовой пакет. Проверьте состояние.");
                }
                throw new Problem(share.sent?"Файл передан. Нет подтверждения, нажмите «Проверить связь».":
                    share.stage()+". Проверьте домашнюю сеть в настройках Жужика.");
                }finally{
                    String report=stamp()+" · "+before.pack+" → "+nextID+" · "+
                        (accepted?"команда принята":"нет подтверждения команды")+" · "+share.summary();
                    prefs.edit().putString("delivery",report).apply();
                }
            }
        }finally{temp.delete();if(lock.isHeld())lock.release();writing=false;}
    }
    @Override public IBinder onBind(Intent intent){return null;}
    @Override public void onCreate(){
        super.onCreate();safe=new Safe(this);prefs=safe.prefs;
        notices=new Notices(this,prefs);route=new CloudRoute(this,prefs);
    }
    private void prepare(String action)throws Exception{
        if(voice==null)voice=new Voice(getAssets()::open);
        if(client==null||"login".equals(action)){
            matched=!"login".equals(action)&&!"bind".equals(action)&&prefs.contains("home");
            route.select(!matched);
            boolean login="login".equals(action);
            JsonObject session=login?new JsonObject():safe.load();
            client=new Dreame(json(getAssets().open("api.json")),session,route,safe);
            if(login){
                String[] input=signIn;signIn=null;
                if(input==null)throw new Problem("Введите почту и пароль ещё раз.");
                say("Проверяю вход в Dreamehome…");
                try{client.login(input[0],input[1]);}finally{Arrays.fill(input,null);}
                safe.save(client.session);
            }
            device=hash("SHA-256",Dreame.utf(client.did()))+".";
        }
    }
    private void manual(String action)throws Exception{
        if("forget".equals(action)){
            enable(false);safe.forget();client=null;pending(false);notices.clear();say("Вы вышли. Установленный голос остался на роботе.");return;
        }
        if(!"login".equals(action))say("Проверяю связь с Жужиком…");
        prepare(action);
        matched=prefs.contains("home")&&!"bind".equals(action)&&!"login".equals(action);
        JsonObject oldPending=record("waiting");
        Robot r=check();
        if(cancel)throw new InterruptedException();
        if(route.readOnly){
            say("Данные получены через VPN. Для смены озвучки разрешите локальную сеть и нажмите «Это мой Wi-Fi».");
            return;
        }
        if("bind".equals(action)||"login".equals(action)||(!prefs.contains("home")&&"check".equals(action))){
            if(!prefs.edit().putString("home",route.key).commit())throw new IOException();
        }
        matched=true;
        route.requireHome();recovered();
        JsonObject prev=record("state"),pending=record("waiting");
        boolean enableNow="auto".equals(action);
        if(enableNow||"manual".equals(action)){
            String expected=prefs.getString("consent","");
            if(!r.pack.equals(expected)&&(oldPending==null||pending!=null))throw new Problem("Пакет уже изменился. Проверьте состояние ещё раз.");
            if(pending!=null&&pending.has("sentAt")&&Math.abs(now()-pending.get("sentAt").getAsLong())<150000)
                {say("Идёт проверка прошлой передачи. Подождите пару минут.");return;}
            if(oldPending!=null&&pending==null){
                say("Предыдущая передача подтверждена. Пакет "+r.pack+" активен.");
            }else if(!enableNow||laptop(r.pack)||prev==null||!r.pack.equals(str(prev,"pack"))||pending!=null){
                if(!r.ready())throw new Problem("Дождитесь базы, окончания обслуживания и заряда от 20%.");
                if(laptop(r.pack))prev=r.pack.equals("JZ63")?voice.initial:null;
                else if(prev==null||!r.pack.equals(str(prev,"pack")))prev=null;
                say("Проверяю готовность базы…");rest(8);
                upload(r,prev);
            }else say("Автосмена включена. Уборку запускайте как обычно.");
            if(enableNow&&!cancel){
                enable(true);
                notices.clear();
            }
        }else say(laptop(r.pack)?"Связь есть. Отключите другие способы автосмены.":pending!=null?
            "Прошлая передача не подтверждена. Можно повторить вручную.":"Связь есть. Жужик использует "+r.pack+".");
    }
    private int pollRobot()throws Exception{
        matched=true;
        if(!prefs.contains("home"))throw new Problem("Подтвердите домашнюю сеть кнопкой «Это мой Wi-Fi».");
        prepare("poll");
        boolean speech=plan.due>=0&&SystemClock.elapsedRealtime()>=plan.due&&prefs.getBoolean("grumble",false);
        Robot r=check(speech);
        if(cancel||!auto())return 0;
        route.requireHome();recovered();
        JsonObject prev=record("state");
        int hour=Calendar.getInstance(TimeZone.getTimeZone("Europe/Moscow")).get(Calendar.HOUR_OF_DAY);
        Rotation.Step step=plan.tick(r,prev,record("waiting")!=null,prefs.getInt(device+"said",-1),
            prefs.getBoolean("grumble",false),hour,SystemClock.elapsedRealtime());
        pending((prev!=null&&Rotation.observed(prev))||step==Rotation.Step.PENDING||step==Rotation.Step.WAIT||step==Rotation.Step.SETTLE||step==Rotation.Step.UPDATE);
        switch(step){
            case FOREIGN:case ROLLBACK:case NO_HISTORY:
                enable(false);say("Пакет или счётчик сменился. Автосмена выключена. Проверьте связь.");
                notices.warn(Alerts.Kind.MISMATCH,"Пакет или счётчик сменился. Проверьте связь с Жужиком.");return 0;
            case PENDING:
                JsonObject wait=record("waiting");
                if(wait!=null&&wait.has("sentAt")&&now()-wait.get("sentAt").getAsLong()>150000)
                    notices.warn(Alerts.Kind.UPLOAD,"Пакет не подтверждён. Проверьте связь и при необходимости повторите смену вручную.");
                say("Проверяю прошлую передачу. Если пакет остался прежним, нажмите «Сменить сейчас».");return 180;
            case SETTLE:
                long seconds=Math.max(1,(plan.dock+40000-SystemClock.elapsedRealtime()+999)/1000);
                say("Проверю готовность базы через "+seconds+" с.");return (int)seconds;
            case WAIT:
                if(r.cleaning())say("Уборка идёт. Обновлю голос после возвращения.");
                else if(r.n(3)==5||r.n(6)==3)say("Вижу возврат на базу. Новый набор подготовлю после парковки.");
                else if(r.n(1)!=0)say("Смена ждёт устранения ошибки робота.");
                else if(r.n(30)==2)say("Идёт сушка. Обновлю голос после неё.");
                else if(r.n(30)!=0)say("Жду окончания обслуживания на базе.");
                else if(r.n(147)!=0)say("Жду освобождения пылесборника и базы.");
                else if(r.battery<20)say("Жду заряда от 20 %.");
                else say("Жду окончания задания и зарядки на базе.");
                return cadence(r.n(3)==5?15:r.n(30)==2?120:35);
            case UPDATE:
                upload(r,prev);plan.lost();return cadence(45);
            case SPEAK:
                if(!cancel&&auto()&&prefs.getBoolean("grumble",false)&&prefs.edit().putInt(device+"said",r.count).commit()){
                    client.locate();say("Жужик получил команду поворчать. Уборка продолжается.");
                }
                return 45;
            default:
                say(r.cleaning()?"Вижу уборку. Сменю реплики после возвращения.":r.onBase()?"Жду уборку или возврат по команде.":"Жду уборку или движение к базе.");
                return cadence(r.cleaning()?35:r.n(3)==2?12:hour>=8&&hour<22?55:150);
        }
    }
    private void loop(String action){
        int delay=0;
        try{
            while(!cancel){
                boolean poll="resume".equals(action);
                busy=!poll;
                transfer=false;
                route.action=action;
                try{
                    if(poll){
                        if(!auto())break;
                        delay=pollRobot();
                    }else{manual(action);delay="bind".equals(action)?3:15;}
                    failures=0;
                }catch(InterruptedException ex){break;}
                catch(Exception ex){
                    plan.lost();writing=false;
                    if(device==null)client=null;
                    if(!poll&&"login".equals(action))client=null;
                    delay=Math.min(900,45<<Math.min(5,failures++));
                    String msg=reason(ex);
                    boolean network=!prefs.getBoolean("localReady",false);
                    // After absence from Wi-Fi, start the cloud failure count from scratch.
                    if(network)failures=1;
                    boolean expired=ex instanceof Dreame.Expired||ex instanceof GeneralSecurityException||msg.contains("повторный вход");
                    boolean changing="manual".equals(action)||"auto".equals(action);
                    if(network)delay=180;
                    if(ex instanceof Dreame.Limited)delay=1800;
                    if(!cancel){
                        Alerts.Kind issue=Alerts.decide(expired,false,transfer,network,
                            prefs.getBoolean("pendingPack",false),changing,auto(),failures);
                        if(issue==Alerts.Kind.NETWORK)msg="Вернитесь в домашний Wi-Fi и разрешите локальную сеть в VPN. Затем проверьте связь.";
                        if(expired)enable(false);
                        if(transfer||auto()||changing||expired)notices.warn(issue,msg);
                    }
                    say(msg);
                    prefs.edit().putString("fault",stamp()+" · "+ex.getClass().getSimpleName()+" · "+msg).apply();
                }finally{busy=false;signIn=null;}
                if(cancel||!auto())break;
                try{action=commands.poll(delay,TimeUnit.SECONDS);}catch(InterruptedException e){break;}
                if(action==null)action="resume";
            }
        }finally{
            if(cancel){
                say("Автосмена выключена. Голос остался на Жужике.");
                if("NETWORK".equals(prefs.getString("issue","")))notices.clear();
            }
            signIn=null;busy=false;writing=false;
            new Handler(Looper.getMainLooper()).post(()->{
                running=false;if(foreground)stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();
            });
        }
    }
    @Override public int onStartCommand(Intent intent,int flags,int id){
        String action=intent==null?"resume":intent.getAction();
        if("stop".equals(action)){
            enable(false);cancel=true;commands.offer("stop");
            if(!running)stopSelf();
            return START_NOT_STICKY;
        }
        if(running){
            if(!writing&&!busy&&!"resume".equals(action)&&auto()&&!cancel){
                commands.remove("resume");commands.offer(action);
            }
            return START_STICKY;
        }
        live=this;running=true;cancel=false;busy=!"resume".equals(action);
        foreground=foregroundAction(action);
        if(foreground)startForeground(Notices.SERVICE_ID,notices.service(!"manual".equals(action)||auto()));
        listener=new ConnectivityManager.NetworkCallback(){
            @Override public void onAvailable(Network n){
                if(auto()&&!cancel&&!writing&&!busy&&(failures>0||!prefs.getBoolean("localReady",true)))commands.offer("resume");
            }
        };
        try{getSystemService(ConnectivityManager.class).registerNetworkCallback(new NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build(),listener);}
        catch(RuntimeException ignored){listener=null;}
        primaryListener=new ConnectivityManager.NetworkCallback(){
            @Override public void onAvailable(Network n){
                if(auto()&&!cancel&&!writing&&!busy&&(failures>0||!prefs.getBoolean("localReady",true)))commands.offer("resume");
            }
        };
        try{getSystemService(ConnectivityManager.class).registerDefaultNetworkCallback(primaryListener);}
        catch(RuntimeException ignored){primaryListener=null;}
        work.execute(()->loop(action));
        return foreground?START_STICKY:START_NOT_STICKY;
    }
    @Override public void onDestroy(){
        if(listener!=null)try{getSystemService(ConnectivityManager.class).unregisterNetworkCallback(listener);}catch(RuntimeException ignored){}
        if(primaryListener!=null)try{getSystemService(ConnectivityManager.class).unregisterNetworkCallback(primaryListener);}catch(RuntimeException ignored){}
        if(live==this)live=null;
        work.shutdown();super.onDestroy();
    }
}
