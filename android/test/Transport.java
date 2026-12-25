package home.zhuzhik.community;
import java.io.*;
import java.net.*;
import javax.net.ssl.*;
import com.google.gson.JsonObject;
import static home.zhuzhik.community.Alerts.Kind.*;
import static home.zhuzhik.community.Routes.*;
import static home.zhuzhik.community.Flow.ok;

class Transport {
    static class Conn extends HttpsURLConnection {
        final String fail;
        int written=0;
        Conn(URL url,String fail){super(url);this.fail=fail;}
        public void connect(){}public void disconnect(){}public boolean usingProxy(){return false;}
        public java.security.cert.Certificate[] getLocalCertificates(){return null;}
        public java.security.cert.Certificate[] getServerCertificates(){return null;}
        public String getCipherSuite(){return "";}
        public OutputStream getOutputStream()throws IOException {
            if(fail.equals("dns"))throw new UnknownHostException();
            if(fail.equals("tls"))throw new SSLHandshakeException("fixture");
            return new OutputStream(){public void write(int v)throws IOException{
                written++;if(fail.equals("sent"))throw new SocketException();
            }};
        }
        public int getResponseCode()throws IOException{
            if(fail.equals("lost"))throw new SocketTimeoutException();
            if(fail.equals("forbidden"))return 403;
            if(fail.equals("rate"))return 429;
            if(fail.equals("password"))return 400;
            return 200;
        }
        public InputStream getInputStream(){
            return new ByteArrayInputStream(Dreame.utf("{\"ok\":true}"));
        }
    }
    static void attempt(JsonObject config,String fail,int mode,int count,boolean success)throws Exception{
        class Switch implements Dreame.Connect {
            int opens=0;Conn first;
            public HttpsURLConnection open(URL url)throws IOException{
                opens++;if(opens==1){first=new Conn(url,fail);return first;}
                if(fail.equals("again"))throw new ConnectException();
                return new Conn(url,"");
            }
            public boolean alternate(IOException e){return mayFallback(mode,true,true,e);}
        }
        Switch sw=new Switch();Dreame d=new Dreame(config,new JsonObject(),sw,session->{});
        try{ok("true".equals(Voice.str(d.post("dreame-auth/oauth/token","demo",true),"ok")));ok(success);}
        catch(IOException e){ok(!success);}
        ok(sw.opens==count);if(count==2)ok(sw.first.written==0);
    }
    public static void main(String[] args)throws Exception{
        JsonObject cfg=Voice.json(new FileInputStream("test/fixture.json"));
        ok(systemFirst(AUTO,true,true));ok(!systemFirst(AUTO,false,true));
        ok(systemFirst(SYSTEM,false,true));ok(!systemFirst(DIRECT,true,true));
        ok(!mayFallback(AUTO,false,true,new ConnectException()));
        ok(!mayFallback(AUTO,true,false,new ConnectException()));
        ok(!mayFallback(AUTO,true,true,(IOException)new SocketException().initCause(new SSLHandshakeException("x"))));
        for(String a:new String[]{"manual","auto","resume","poll","bind"})ok(!canReadCloud(a,true,true,AUTO));
        ok(canReadCloud("login",true,true,AUTO)&&canReadCloud("check",true,true,SYSTEM));
        ok(!canReadCloud("check",true,false,AUTO)&&!canReadCloud("login",true,true,DIRECT));
        attempt(cfg,"",AUTO,1,true);
        attempt(cfg,"dns",AUTO,2,true);
        for(int mode:new int[]{SYSTEM,DIRECT})attempt(cfg,"dns",mode,1,false);
        for(String fail:new String[]{"sent","lost","tls","password","forbidden","rate"})attempt(cfg,fail,AUTO,1,false);
        System.out.println("Routes: VPN policy, Wi-Fi-only writes, DNS fallback, TLS failure, no replay after write or HTTP error passed");
        for(int i=1;i<=200;i++){
            ok(Alerts.decide(false,false,false,true,false,false,true,i)==NONE);
            ok(!Alerts.shouldPost("UPLOAD",UPLOAD,true));
            ok(!Alerts.shouldPost("NETWORK",NETWORK,true));
            ok(!Alerts.shouldPost("UPLOAD",NETWORK,true));
        }
        ok(Alerts.decide(false,false,false,false,false,false,true,2)==NONE);
        ok(Alerts.decide(false,false,false,false,false,false,true,3)==SERVICE);
        ok(Alerts.decide(false,false,false,true,true,false,true,2)==NETWORK);
        ok(Alerts.decide(false,false,false,true,false,true,false,1)==NETWORK);
        ok(Alerts.decide(false,false,true,false,true,false,true,1)==UPLOAD);
        ok(Alerts.decide(true,false,true,true,false,true,true,1)==AUTH);
        ok(Alerts.shouldPost("",UPLOAD,false)&&Alerts.shouldPost("NETWORK",AUTH,true));
        System.out.println("Alerts: no idle or duplicate prompts, serious and persistent issues only");
    }
}
