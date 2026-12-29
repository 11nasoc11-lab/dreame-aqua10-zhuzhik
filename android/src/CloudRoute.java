package home.zhuzhik.community;
import android.content.*;
import android.net.*;
import java.io.IOException;
import java.net.*;
import java.util.*;
import javax.net.ssl.HttpsURLConnection;
import static home.zhuzhik.community.Voice.*;

final class CloudRoute implements Dreame.Connect {
    final ConnectivityManager cm;
    final SharedPreferences prefs;
    Network wifi,active;
    InetAddress local;
    boolean vpn,system,readOnly;
    String key="",action="";
    int mode;
    private Network lastWifi,lastActive;
    private int lastMode=-1;
    private boolean lastVPN;
    private long useOtherUntil;
    CloudRoute(Context ctx,SharedPreferences p){
        cm=ctx.getSystemService(ConnectivityManager.class);prefs=p;
    }
    static boolean has(NetworkCapabilities c,int transport){return c!=null&&c.hasTransport(transport);}
    static boolean vpn(Context ctx){
        try{
            ConnectivityManager cm=ctx.getSystemService(ConnectivityManager.class);
            return has(cm.getNetworkCapabilities(cm.getActiveNetwork()),NetworkCapabilities.TRANSPORT_VPN);
        }catch(RuntimeException ignored){return false;}
    }
    private void update(String text,boolean home){
        if("probe".equals(action)||"update".equals(action))return;
        if(!text.equals(prefs.getString("net",""))||prefs.getBoolean("localReady",false)!=home)
            prefs.edit().putString("net",text).putBoolean("localReady",home).apply();
    }
    private void show(){
        String name=system?"Сеть Android":"Wi-Fi напрямую";
        update(name+(readOnly?" · Только просмотр":" · Wi-Fi виден"),!readOnly);
    }
    void select(boolean pairing)throws Exception{
        Network current=cm.getActiveNetwork();
        NetworkCapabilities cap=current==null?null:cm.getNetworkCapabilities(current);
        vpn=has(cap,NetworkCapabilities.TRANSPORT_VPN);
        boolean viaWifi=has(cap,NetworkCapabilities.TRANSPORT_WIFI);
        LinkedHashSet<Network> visible=new LinkedHashSet<>();
        if(current!=null)visible.add(current);
        visible.addAll(Arrays.asList(cm.getAllNetworks()));
        active=current;wifi=null;local=null;key="";readOnly=false;
        mode=Routes.mode(prefs.getInt("routing",Routes.AUTO));
        String expected=prefs.getString("home","");
        boolean wrong=false;
        for(Network n:visible){
            NetworkCapabilities nc=cm.getNetworkCapabilities(n);
            if(!has(nc,NetworkCapabilities.TRANSPORT_WIFI)||has(nc,NetworkCapabilities.TRANSPORT_VPN))continue;
            LinkProperties lp=cm.getLinkProperties(n);
            if(lp==null)continue;
            ArrayList<String> routes=new ArrayList<>();
            for(RouteInfo route:lp.getRoutes())if(route.isDefaultRoute()&&route.getGateway() instanceof Inet4Address)routes.add(route.getGateway().getHostAddress());
            if(routes.isEmpty())continue;
            Collections.sort(routes);
            for(LinkAddress la:lp.getLinkAddresses()){
                InetAddress a=la.getAddress();
                if(!(a instanceof Inet4Address)||!a.getHostAddress().startsWith("192.168.1.")||la.getPrefixLength()!=24)continue;
                // Keep the 1.0/1.1 home marker so an in-place update preserves the pairing.
                String marker=a.getHostAddress();
                for(LinkAddress ad:lp.getLinkAddresses())if(ad.getAddress() instanceof Inet6Address&&ad.getAddress().isLinkLocalAddress()){
                    marker=hex(ad.getAddress().getAddress());break;
                }
                String id=hash("SHA-256",Dreame.utf(routes.toString()+"|"+marker));
                if(!pairing&&!expected.equals(id)){wrong=true;continue;}
                wifi=n;local=a;key=id;break;
            }
            if(wifi!=null)break;
        }
        if(wifi==null){
            readOnly=Routes.canReadCloud(action,vpn,viaWifi,mode);
            if(!readOnly){
                update(wrong?"Сеть не совпадает":vpn?"VPN · Домашняя сеть недоступна":"Ожидание Wi-Fi",false);
                if(wrong)throw new Dreame.Problem("Телефон в другой сети. Если вы дома, нажмите «Это мой Wi-Fi».");
                if(vpn)throw new Dreame.Problem("Не видна домашняя сеть. В VPN разрешите локальную сеть или добавьте «Жужик» в исключения.");
                throw new Dreame.Problem("Жду домашний Wi-Fi Жужика (192.168.1.x).");
            }
        }
        if(mode==Routes.SYSTEM&&(current==null||!viaWifi&&!vpn)){
            update("Системный маршрут вне Wi-Fi",false);
            throw new Dreame.Problem("Android не использует Wi-Fi. Выберите «Автоматически» в разделе «Сеть и VPN».");
        }
        if(!Objects.equals(lastWifi,wifi)||!Objects.equals(lastActive,current)||lastMode!=mode||lastVPN!=vpn)useOtherUntil=0;
        lastWifi=wifi;lastActive=current;lastMode=mode;lastVPN=vpn;
        system=Routes.systemFirst(mode,vpn,wifi!=null);
        if(android.os.SystemClock.elapsedRealtime()<useOtherUntil&&wifi!=null&&vpn&&mode==Routes.AUTO)system=!system;
        show();
    }
    @Override public HttpsURLConnection open(URL url)throws IOException{
        if(system){
            if(active==null||!active.equals(cm.getActiveNetwork()))throw new Dreame.Problem("Сеть Android изменилась. Повторите проверку связи.");
            return (HttpsURLConnection)url.openConnection();
        }
        if(wifi==null)throw new Dreame.Problem("Домашний Wi-Fi недоступен.");
        return (HttpsURLConnection)wifi.openConnection(url);
    }
    @Override public boolean alternate(IOException ex){
        if(!Routes.mayFallback(mode,vpn,wifi!=null,ex))return false;
        system=!system;
        useOtherUntil=system?0:android.os.SystemClock.elapsedRealtime()+600000;
        show();return true;
    }
    void requireHome()throws Dreame.Problem{
        if(readOnly||wifi==null||local==null||key.isEmpty()||!key.equals(prefs.getString("home","")))
            throw new Dreame.Problem("Для передачи нужен подтверждённый домашний Wi-Fi.");
        NetworkCapabilities caps=cm.getNetworkCapabilities(wifi);
        LinkProperties lp=cm.getLinkProperties(wifi);
        if(lp!=null && has(caps,NetworkCapabilities.TRANSPORT_WIFI) && !has(caps,NetworkCapabilities.TRANSPORT_VPN))
            for(LinkAddress la:lp.getLinkAddresses())if(la.getPrefixLength()==24 && local.equals(la.getAddress()))return;
        update("Домашний Wi-Fi изменился",false);
        throw new Dreame.Problem("Wi-Fi изменился. Проверьте домашнюю сеть и доступ к ней в VPN.");
    }
}
