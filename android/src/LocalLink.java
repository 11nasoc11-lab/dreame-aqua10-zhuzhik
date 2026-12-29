package home.zhuzhik.community;
import android.app.*;
import android.content.*;
import android.os.*;
import java.io.*;
final class LocalLink {
    private final Main a;
    private final SharedPreferences p;
    private final Handler h=new Handler(Looper.getMainLooper());
    private volatile Share session;
    private volatile boolean done;
    private AlertDialog dialog;
    private volatile long end;
    private static final long WINDOW_MS=300000L;
    LocalLink(Main activity,SharedPreferences prefs){a=activity;p=prefs;}
    static Share open(CloudRoute r,File file)throws Exception{
        r.requireHome();
        try{return new Share(r.local,file,new WifiListener(r.wifi,r.local,file==null?Share.TEST_PORT:0),r.wifi!=null);}
        catch(IOException|SecurityException ex){
            // Preserve the previous Wi-Fi-address-only listener when Android refuses network binding.
            r.requireHome();return new Share(r.local,file);
        }
    }
    private void close(){
        Share s=session;session=null;
        if(s!=null)try{s.close();}catch(IOException ignored){}
    }
    void stop(){
        done=true;h.removeCallbacksAndMessages(null);close();
        if(dialog!=null&&dialog.isShowing())dialog.dismiss();
    }
    void start(){
        dialog=new AlertDialog.Builder(a).setTitle("Проверка с Mac").setMessage("Проверяю домашнюю сеть…")
              .setPositiveButton("Закрыть",null).setNeutralButton("Копировать адрес",null).create();
        dialog.setCanceledOnTouchOutside(false);
        dialog.setOnDismissListener(d->{done=true;close();h.removeCallbacksAndMessages(null);});dialog.show();
        dialog.getButton(-3).setEnabled(false);
        dialog.getButton(-3).setOnClickListener(v->{
            Share s=session;
            if(!done && s!=null && !s.sent && SystemClock.elapsedRealtime()<end){
                a.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Проверка Жужика",s.url));
            }
        });
        new Thread(()->{
            try{
                if(!p.contains("home"))throw new IOException();
                CloudRoute r=new CloudRoute(a,p);r.action="probe";r.select(false);r.requireHome();
                session=open(r,null);
                if(done){close();return;}
                end=SystemClock.elapsedRealtime()+WINDOW_MS;h.post(this::tick);
            }catch(Exception e){h.post(()->{if(!done)dialog.setMessage("Телефон не смог открыть проверку. Убедитесь, что он в домашней сети.");});}
        },"LAN check").start();
    }
    private void tick(){
        Share s=session;if(done||s==null)return;
        long left=(end-SystemClock.elapsedRealtime()+999)/1000;
        if(s.sent||left<=0){
            String msg=s.sent?"Страница отправлена. Если Mac её открыл, входящее соединение работает. Доступ робота проверяется отдельно.":"Время вышло. "+s.stage()+".";
            p.edit().putString("probe",Control.stamp()+" · "+msg).apply();
            dialog.getButton(-3).setEnabled(false);
            dialog.setMessage(msg);close();return;
        }
        dialog.getButton(-3).setEnabled(true);
        dialog.setMessage("Откройте на Mac в домашней сети\n\n"+s.url+"\n\nОсталось "+left+" с. Можно свернуть Жужика. Откройте адрес в браузере другого устройства в этой сети. Кнопка «Закрыть» завершит проверку. Робот не участвует.");
        h.postDelayed(this::tick,1000);
    }
}
