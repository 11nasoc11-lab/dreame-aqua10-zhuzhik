package home.zhuzhik.community;
import android.app.*;
import android.content.*;
import android.os.Build;
import android.provider.Settings;

final class Notices {
    static final String STATUS="monitor", ISSUES="action_required";
    static final int SERVICE_ID=107,ISSUE_ID=108;
    private final Context c;
    private final SharedPreferences prefs;
    private final NotificationManager nm;
    Notices(Context context, SharedPreferences p){
        c=context;prefs=p;nm=c.getSystemService(NotificationManager.class);
        NotificationChannel bg=new NotificationChannel(STATUS,"Фоновая служба",NotificationManager.IMPORTANCE_LOW);
        bg.setDescription("Служебная строка Android. Можно скрыть отдельно от предупреждений.");
        bg.setSound(null,null);bg.enableVibration(false);bg.enableLights(false);bg.setShowBadge(false);
        NotificationChannel issues=new NotificationChannel(ISSUES,"Важные проблемы",NotificationManager.IMPORTANCE_DEFAULT);
        issues.setDescription("Ошибки установки, истёкший вход и проблемы со связью, которые требуют внимания.");
        nm.createNotificationChannel(bg);nm.createNotificationChannel(issues);
    }
    static Intent settings(Context c,String channel){
        return new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE,c.getPackageName())
                .putExtra(Settings.EXTRA_CHANNEL_ID,channel);
    }
    private Notification.Builder base(String id){
        PendingIntent open=PendingIntent.getActivity(c,0,new Intent(c,Main.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(c,id).setSmallIcon(R.drawable.note).setContentIntent(open)
                .setVisibility(Notification.VISIBILITY_PRIVATE).setOnlyAlertOnce(true);
    }
    Notification service(boolean monitor){
        Notification.Builder b=base(STATUS).setContentTitle("Жужик").setContentText(monitor?"Фоновая служба":"Передача озвучки")
                .setCategory(Notification.CATEGORY_SERVICE).setLocalOnly(true).setOngoing(true).setShowWhen(false)
                .setPriority(Notification.PRIORITY_LOW).setSound(null).setVibrate(null);
        if(Build.VERSION.SDK_INT>=31)b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_DEFERRED);
        if(monitor)b.addAction(new Notification.Action.Builder((android.graphics.drawable.Icon)null,"Выключить авто",
            PendingIntent.getService(c,1,new Intent(c,Control.class).setAction("stop"),PendingIntent.FLAG_IMMUTABLE)).build());
        return b.build();
    }
    void warn(Alerts.Kind kind,String text){
        if(kind==Alerts.Kind.NONE)return;
        String old=prefs.getString("issue","");
        boolean sent=prefs.getBoolean("notified",false);
        if(!Alerts.shouldPost(old,kind,sent))return;
        if(!old.equals(kind.name())){
            nm.cancel(ISSUE_ID);
            prefs.edit().putString("issue",kind.name()).putString("issueText",text).putBoolean("notified",false).apply();
        }
        try{
            if(!nm.areNotificationsEnabled()||nm.getNotificationChannel(ISSUES).getImportance()==NotificationManager.IMPORTANCE_NONE)return;
            nm.notify(ISSUE_ID,base(ISSUES).setContentTitle(Alerts.title(kind)).setContentText(text)
                    .setStyle(new Notification.BigTextStyle().bigText(text)).setAutoCancel(true)
                    .setCategory(Notification.CATEGORY_ERROR).build());
            prefs.edit().putBoolean("notified",true).apply();
        }catch(SecurityException ignored){/* In-app details remain available. */}
    }
    void clear(){
        if(!prefs.contains("issue"))return;
        nm.cancel(ISSUE_ID);
        prefs.edit().remove("issue").remove("issueText").remove("notified").apply();
    }
}
