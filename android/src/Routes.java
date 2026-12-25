package home.zhuzhik.community;
import java.io.IOException;
import java.net.*;
import javax.net.ssl.SSLException;

// Policy for HTTPS only. Package delivery always needs a verified physical home interface.
final class Routes {
    static final int AUTO=0, SYSTEM=1, DIRECT=2;
    static final String[] NAMES={"Автоматически","Сеть Android","Домашний Wi-Fi"};
    static int mode(int raw){return raw>=0&&raw<NAMES.length?raw:AUTO;}
    static boolean systemFirst(int mode,boolean vpn,boolean physical){
        return mode==SYSTEM||(mode==AUTO&&(vpn||!physical));
    }
    static boolean canReadCloud(String action,boolean vpn,boolean viaWifi,int mode){
        return vpn&&viaWifi&&mode!=DIRECT&&("login".equals(action)||"check".equals(action));
    }
    static boolean mayFallback(int mode,boolean vpn,boolean physical,IOException reason){
        if(mode!=AUTO||!vpn||!physical)return false;
        for(Throwable t=reason;t!=null;t=t.getCause())
            if(t instanceof SSLException||t instanceof java.security.GeneralSecurityException||t instanceof ProtocolException)return false;
        return reason instanceof UnknownHostException||reason instanceof SocketException||reason instanceof SocketTimeoutException;
    }
}
