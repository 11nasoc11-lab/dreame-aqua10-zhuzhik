package home.zhuzhik.community;
import android.content.*;
public final class Boot extends BroadcastReceiver {
    @Override public void onReceive(Context c,Intent intent){
        if(!Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())&&!Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction()))return;
        // A player-only update may retain an earlier network build's preferences.
        try(java.io.InputStream profile=c.getAssets().open("api.json")){}
        catch(java.io.IOException absent){return;}
        SharedPreferences p=new Safe(c).prefs;
        if(p.getBoolean("auto",false)&&p.contains("auth")){
            try{c.startForegroundService(new Intent(c,Control.class).setAction("resume"));}
            catch(RuntimeException e){p.edit().putString("message","Откройте приложение, чтобы возобновить автосмену.").apply();}
        }
    }
}
