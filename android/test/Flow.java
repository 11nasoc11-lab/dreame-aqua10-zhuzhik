package home.zhuzhik.community;
import com.google.gson.*;
import java.util.*;
import java.io.*;
import java.net.*;
import java.security.cert.Certificate;
import javax.net.ssl.HttpsURLConnection;
import static home.zhuzhik.community.Rotation.Step.*;
import static home.zhuzhik.community.Voice.*;
import static home.zhuzhik.community.Dreame.utf;

class Flow {
    static JsonArray response(String pack,int count,boolean cleaning){
        String[] data={cleaning?"1":"6","0","80",cleaning?"2":"3",cleaning?"18":"6",cleaning?"3":"0","0",pack,""+count,"0","false","[]","0"};
        JsonArray answer=new JsonArray();int i=0;
        for(int[] k:Robot.KEYS){
            JsonObject v=new JsonObject();v.addProperty("did",""+k[0]);v.addProperty("siid",k[1]);v.addProperty("piid",k[2]);
            v.addProperty("code",0);v.addProperty("value",data[i++]);answer.add(v);
        }
        return answer;
    }
    static void ok(boolean b){if(!b)throw new AssertionError();}
    static Robot edit(Robot r,int key,String v){r.props.addProperty(""+key,v);return r;}
    static void logic(){
        Robot ready=new Robot(response("JP01",45,false)), working=new Robot(response("JP01",45,true)),after=new Robot(response("JP01",46,false));
        ok(ready.ready()&&!working.ready()&&working.cleaning()&&working.speakingAllowed(12));
        ok(!working.speakingAllowed(21)&&!working.speakingAllowed(8));
        ok(!edit(working,393,"").speakingAllowed(11));ok(!edit(working,393,"{\"result\":0,\"operType\":\"start\"}").speakingAllowed(13));
        ok(edit(working,393,"{\"result\":0,\"operType\":\"end\"}").speakingAllowed(11));
        ok(!edit(working,76,"true").speakingAllowed(14));edit(working,76,"false");
        for(int[] kv:new int[][]{{1,1},{3,2},{6,7},{12,1},{30,1},{30,2},{147,1}})ok(!edit(new Robot(response("JP01",46,false)),kv[0],""+kv[1]).ready());
        JsonArray low=response("JP01",46,false);low.get(2).getAsJsonObject().addProperty("value",19);ok(!new Robot(low).ready());
        low.remove(9);ok(!new Robot(low).complete());
        Rotation d=new Rotation(new Random(){@Override public int nextInt(int bound){return 1;}});
        JsonObject s=new JsonObject();s.addProperty("counter",45);s.addProperty("pack","JP01");
        ok(d.tick(ready,s,false,-1,true,13,0)==IDLE);
        ok(d.tick(working,s,false,-1,true,13,300)==IDLE);
        ok(d.tick(working,s,false,-1,true,13,302000)==SPEAK);
        ok(d.tick(working,s,false,-1,true,13,403000)==IDLE);
        ok(d.tick(after,s,false,-1,true,13,500000)==SETTLE);
        ok(d.tick(after,s,false,-1,true,13,539999)==SETTLE);
        d.lost();ok(d.tick(after,s,false,-1,true,13,540001)==SETTLE);
        ok(d.tick(after,s,false,-1,true,13,581000)==UPDATE);
        ok(d.tick(after,s,true,-1,true,13,582000)==PENDING);
        ok(d.tick(new Robot(response("RU",46,false)),s,false,-1,true,13,583000)==FOREIGN);
        ok(d.tick(new Robot(response("JZ64",46,false)),s,false,-1,true,13,584000)==FOREIGN);
        ok(d.tick(new Robot(response("JP02",46,false)),s,false,-1,true,13,585000)==NO_HISTORY);
        s.addProperty("counter",46);
        ok(d.tick(after,s,false,-1,true,13,600000)==IDLE);
        ok(d.tick(ready,s,false,-1,true,13,610000)==ROLLBACK);
        Robot skipped=new Robot(response("JP01",53,false));
        ok(d.tick(skipped,s,false,-1,true,13,620000)==SETTLE);
        ok(d.tick(skipped,s,false,-1,true,13,661000)==UPDATE);
        Rotation trip=new Rotation(new Random(5));
        JsonObject st=new JsonObject();st.addProperty("pack","JP01");st.addProperty("counter",46);
        ok(!Rotation.observe(after,st,1000));
        ok(trip.tick(after,st,false,-1,true,13,300)==IDLE);
        Robot lifted=edit(edit(edit(new Robot(response("JP01",46,false)),0,"2"),3,"2"),6,"0");
        ok(Rotation.observe(lifted,st.deepCopy(),500));
        for(int[] kv:new int[][]{{0,3},{1,1},{3,3},{6,1},{12,1},{30,2},{147,1}}){
            int old=lifted.n(kv[0]);
            ok(!Rotation.observe(edit(lifted,kv[0],""+kv[1]),st.deepCopy(),500));
            edit(lifted,kv[0],""+old);
        }
        Robot returning=edit(edit(new Robot(response("JP01",46,false)),3,"5"),6,"3");
        ok(Rotation.observe(returning,st,1000));
        st=JsonParser.parseString(st.toString()).getAsJsonObject();
        ok(trip.tick(returning,st,false,-1,true,13,1000)==WAIT);
        ok(trip.tick(edit(new Robot(response("JP01",46,false)),30,"2"),st,false,-1,true,13,1050)==WAIT);
        ok(trip.tick(after,st,false,-1,true,13,1100)==SETTLE);
        trip.lost();
        ok(trip.tick(after,st,false,-1,true,13,50000)==SETTLE);
        ok(trip.tick(after,st,false,-1,true,13,89999)==SETTLE);
        ok(trip.tick(after,st,false,-1,true,13,90000)==UPDATE);
        JsonObject newer=new JsonObject();newer.addProperty("counter",46);newer.addProperty("pack","JP02");
        Rotation.stamp(after,st,newer,91000);
        Robot late=new Robot(response("JP02",47,false));
        ok(Rotation.observe(late,newer,92000));
        ok(trip.tick(late,newer,false,-1,true,13,92000)==IDLE);
        ok(Rotation.observe(new Robot(response("JP02",47,true)),newer,93000));
        System.out.println("Return at unchanged 46, restart, Wi-Fi lost, delayed count, no duplicate passed");
        System.out.println("State checks passed: off-base, dock, battery, OTA, dry/wash, errors, pause, recovery, grumble, lost acknowledgement, foreign, missed jobs");
    }
    static int calls=0;
    static class Fake extends HttpsURLConnection {
        ByteArrayOutputStream body=new ByteArrayOutputStream();
        Fake(URL u){super(u);}
        public void connect(){}public void disconnect(){}public boolean usingProxy(){return false;}
        public Certificate[] getLocalCertificates(){return null;}
        public Certificate[] getServerCertificates(){return null;}
        public String getCipherSuite(){return "";}
        public OutputStream getOutputStream(){return body;}
        public int getResponseCode(){return 200;}
        public InputStream getInputStream(){
            String data=body.toString(java.nio.charset.StandardCharsets.UTF_8);calls++;
            ok(getRequestMethod().equals("POST")&&!getInstanceFollowRedirects()&&url.toString().startsWith(Dreame.HOST));
            ok(!data.contains("mock-only-pass"));String path=url.getPath();
            if(path.equals("/dreame-auth/oauth/token")){
                ok(calls==1?data.contains("robot%2Bx%40example.invalid"):data.endsWith("rt"));
                return new ByteArrayInputStream(utf("{\"access_token\":\"at\",\"refresh_token\":\"rt\",\"expires_in\":7200,\"region\":\"ru\",\"lang\":\"ru\",\"country\":\"RU\"}"));
            }
            ok("at".equals(getRequestProperty("dreame-auth")));String result;
            String model="{\"model\":\"dreame.vacuum.r9547h\",\"did\":\"fixture\",\"bindDomain\":\"sample.local\"}";
            if(path.endsWith("listV2"))result="{\"page\":{\"records\":["+model+"]}}";
            else{
                JsonObject msg=JsonParser.parseString(data).getAsJsonObject();
                ok(msg.has("timestamp")&&msg.has("sign")&&"fixture".equals(str(msg,"did")));
                if(path.endsWith("info"))result=model;
                else{
                    ok(path.equals("/dreame-iot-com-sample/device/sendCommand"));
                    JsonObject c=msg.getAsJsonObject("data");
                    ok(str(msg,"id").equals(str(c,"id"))&&"fixture".equals(str(c,"did")));
                    switch(str(c,"method")){
                        case "get_properties":
                            JsonArray wanted=c.getAsJsonArray("params"), subset=new JsonArray();
                            ok(wanted.size()<=10);
                            for(JsonElement need:wanted)for(JsonElement value:response("JZ63",45,false)){
                                if(str(need.getAsJsonObject(),"did").equals(str(value.getAsJsonObject(),"did")))subset.add(value);
                            }
                            result="{\"result\":"+subset+"}";break;
                        case "set_properties":
                            JsonObject prop=c.getAsJsonArray("params").get(0).getAsJsonObject();
                            ok(num(prop,"siid")==7&&num(prop,"piid")==4);
                            ok("JP01".equals(str(JsonParser.parseString(str(prop,"value")).getAsJsonObject(),"id")));
                            result="{\"result\":[{\"code\":0}]}";break;
                        case "action":
                            JsonObject a=c.getAsJsonObject("params");ok(num(a,"siid")==7&&num(a,"aiid")==1);result="{\"result\":{\"code\":0}}";break;
                        default:throw new AssertionError();
                    }
                }
            }
            return new ByteArrayInputStream(utf("{\"code\":0,\"data\":"+result+"}"));
        }
    }
    static void protocol()throws Exception{
        JsonObject config=json(new FileInputStream("test/fixture.json"));
        Dreame c=new Dreame(config,new JsonObject(),Fake::new,k->{});
        c.login("robot+x@example.invalid","mock-only-pass");ok(calls==3&&c.snapshot().ready()&&calls==4);
        c=new Dreame(config,c.session,Fake::new,k->{});
        ok(c.snapshot().pack.equals("JZ63")&&calls==6);
        c.install("JP01","http://127.0.0.1/test","fixture",11600000);
        c.locate();ok(calls==8);ok(c.beforeSpeech().props.size()==13&&calls==11);
        System.out.println("Simulated login, device selection, token refresh, get_properties, installation, locate passed (no cloud calls)");
    }
    static void serve()throws Exception{
        File file=new File("build/0.tar.gz");
        try(Share local=new Share(InetAddress.getByName("127.0.0.1"),file)){
            ok(local.stage().equals("Нет входящего соединения"));
            URL url=new URL(local.url);
            HttpURLConnection bad=(HttpURLConnection)new URL(url,"/bad").openConnection(Proxy.NO_PROXY);
            ok(bad.getResponseCode()==404);
            HttpURLConnection head=(HttpURLConnection)url.openConnection(Proxy.NO_PROXY);
            head.setRequestMethod("HEAD");ok(head.getResponseCode()==200&&head.getContentLength()==file.length()&&!local.sent);
            ok(local.head&&!local.get&&local.stage().contains("размер"));
            HttpURLConnection get=(HttpURLConnection)url.openConnection(Proxy.NO_PROXY);
            ok(Arrays.equals(read(get.getInputStream(),12500000),read(new FileInputStream(file),12500000)));
            ok(local.sent && local.bytes==file.length());System.out.println("Local loopback download matches, HEAD, 404 passed");
        }
    }
    static void linkTest()throws Exception{
        URL url;
        try(Share s=new Share(InetAddress.getByName("127.0.0.1"),null)){
            url=new URL(s.url);
            String text=new String(read(url.openConnection(Proxy.NO_PROXY).getInputStream(),256),"UTF-8");
            ok(text.contains("Жужик") && s.sent && s.bytes==0);
        }
        try{url.openConnection(Proxy.NO_PROXY).getInputStream();throw new AssertionError();}
        catch(IOException expected){}
        System.out.println("Local probe only returned test text and closed.");
    }
    public static void main(String[] args)throws Exception{logic();protocol();serve();linkTest();}
}
