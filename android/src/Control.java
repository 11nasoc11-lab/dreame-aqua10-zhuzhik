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
        if(!r.complete())throw new Problem("Часть датчиков недоступна. Обновление заблокировано. Скопируйте диагностику.");
        if(!phone(r.pack)&&!laptop(r.pack)){
            if(auto())notices.warn(Alerts.Kind.MISMATCH,"На роботе другая озвучка. Проверьте выбранный пакет.");
            enable(false);throw new Problem("Активна другая озвучка. Приложение её не заменит.");
        }
        JsonObject pending=record("waiting");
        if(pending!=null&&str(pending,"pack").equals(r.pack)){
            if(!prefs.edit().putString(device+"state",pending.toString()).remove(device+"waiting").putString("last",r.pack+" · "+new java.text.SimpleDateFormat("dd.MM в HH:mm",Locale.US).format(new Date())).commit())throw new IOException();
            pending(false);notices.clear();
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
            voice.assemble(next,temp);String nextID=str(next,"pack");
            MessageDigest md=MessageDigest.getInstance("MD5");
            try(InputStream f=new FileInputStream(temp)){byte[] b=new byte[32768];int n;while((n=f.read(b))!=-1)md.update(b,0,n);}
            String digest=hex(md.digest());
            Robot now=check();
            if(cancel||!now.ready()||!now.pack.equals(before.pack)||now.count!=before.count)throw new Problem("Состояние изменилось. Передача отменена.");
            route.requireHome();
            try(Share share=new Share(route.local,temp)){
                next.addProperty("sentAt",now());
                if(!prefs.edit().putString(device+"waiting",next.toString()).commit())throw new IOException();
                say("Передаю "+nextID+". Не начинайте уборку.");
                try{client.install(nextID,share.url,digest,temp.length());}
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
                throw new Problem(share.sent?"Файл передан. Нет подтверждения, нажмите «Проверить связь».":"Жужик не скачал файл. В VPN разрешите локальную сеть или исключите приложение «Жужик». Проверьте, что телефон и робот в одной сети.");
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
                throw new Problem("Идёт проверка прошлой передачи. Подождите пару минут.");
            if(oldPending!=null&&pending==null){
                say("Предыдущая передача подтверждена. Пакет "+r.pack+" активен.");
            }else if(!enableNow||laptop(r.pack)||prev==null||!r.pack.equals(str(prev,"pack"))||pending!=null){
                if(!r.ready())throw new Problem("Дождитесь базы, окончания обслуживания и заряда от 20%.");
                if(laptop(r.pack))prev=r.pack.equals("JZ63")?voice.initial:null;
                else if(!r.pack.equals(str(prev,"pack")))prev=null;
                say("Проверяю готовность базы…");rest(8);
                upload(r,prev);
            }else say("Автосмена включена. Уборку запускайте как обычно.");
            if(enableNow&&!cancel){
                enable(true);
                notices.clear();
            }
        }else say(laptop(r.pack)?"Связь есть. Перед первой сменой закройте MacBook.":pending!=null?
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
        pending(step==Rotation.Step.PENDING||step==Rotation.Step.WAIT||step==Rotation.Step.SETTLE||step==Rotation.Step.UPDATE);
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
                say("Жужик на базе. Повторно проверю готовность через 40 секунд.");return 40;
            case WAIT:
                say("Жду возвращения на базу, зарядки и окончания обслуживания.");return 70;
            case UPDATE:
                upload(r,prev);plan.lost();return 100;
            case SPEAK:
                if(!cancel&&auto()&&prefs.getBoolean("grumble",false)&&prefs.edit().putInt(device+"said",r.count).commit()){
                    client.locate();say("Жужик получил команду поворчать. Уборка продолжается.");
                }
                return 45;
            default:
                say(r.cleaning()?"Жужик убирается. Сменю реплики после уборки.":"Автосмена работает. Жду следующую уборку.");
                return r.cleaning()?40:hour>=8&&hour<22?150:420;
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
        running=true;cancel=false;busy=!"resume".equals(action);
        foreground=foregroundAction(action);
        if(foreground)startForeground(Notices.SERVICE_ID,notices.service(!"manual".equals(action)||auto()));
        listener=new ConnectivityManager.NetworkCallback(){
            @Override public void onAvailable(Network n){
                if(auto()&&!writing&&!busy&&failures>0)commands.offer("resume");
            }
        };
        try{getSystemService(ConnectivityManager.class).registerNetworkCallback(new NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build(),listener);}
        catch(RuntimeException ignored){listener=null;}
        primaryListener=new ConnectivityManager.NetworkCallback(){
            @Override public void onAvailable(Network n){
                if(auto()&&!writing&&!busy&&failures>0)commands.offer("resume");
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
        work.shutdown();super.onDestroy();
    }
}
