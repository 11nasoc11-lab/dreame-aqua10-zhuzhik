package home.zhuzhik.community;
import java.io.*;
import java.util.*;
import java.util.zip.GZIPInputStream;
import java.net.*;
import javax.net.ssl.HttpsURLConnection;
import javax.crypto.*;
import javax.crypto.spec.*;
import java.nio.charset.StandardCharsets;
import com.google.gson.*;
import static home.zhuzhik.community.Voice.*;

final class Dreame {
    static final String HOST="https://ru.iot.dreame.tech:13267/";
    static final String MODEL="dreame.vacuum.r9547h";
    static final Gson JSON=new GsonBuilder().disableHtmlEscaping().create();
    static class Problem extends IOException {Problem(String msg){super(msg);}}
    interface Connect {
        HttpsURLConnection open(URL url)throws IOException;
        default boolean alternate(IOException error){return false;}
    }
    static class Expired extends Problem {Expired(){super("Сеанс Dreame истёк. Войдите заново.");}}
    static class Limited extends Problem {Limited(){super("Dreame ограничил частоту запросов. Сделайте перерыв.");}}
    interface Vault {void save(JsonObject session)throws Exception;}
    final JsonObject config;
    JsonObject session;
    final Connect connect;
    final Vault vault;
    private String access="";
    private long expire;
    int serial=10+new Random().nextInt(80);
    Dreame(JsonObject cfg,JsonObject s,Connect c,Vault v){config=cfg;session=s;connect=c;vault=v;}
    static byte[] utf(String s){return s.getBytes(StandardCharsets.UTF_8);}
    static String md(String str)throws Exception{return hash("MD5",utf(str));}
    static String escape(String s)throws Exception{return URLEncoder.encode(s,"UTF-8").replace("+","%20").replace("%7E","~");}
    String cfg(int i){return str(config,""+i);}
    static JsonElement sorted(JsonElement e){
        if(e.isJsonObject()){JsonObject t=new JsonObject();for(String k:new TreeSet<>(e.getAsJsonObject().keySet())) t.add(k,sorted(e.getAsJsonObject().get(k)));return t;}
        if(e.isJsonArray()){JsonArray a=new JsonArray();for(JsonElement item:e.getAsJsonArray())a.add(sorted(item));return a;}
        return e;
    }
    static String canonical(JsonObject obj,boolean top){
        List<String> list=new ArrayList<>();
        for(String key:new TreeSet<>(obj.keySet())){
            JsonElement value=obj.get(key);String v;
            if(value.isJsonObject()){String inner=canonical(value.getAsJsonObject(),false);v=inner.isEmpty()?"]":"["+inner+"]";}
            else if(value.isJsonArray()){if(!top)continue;v=JSON.toJson(sorted(value));}
            else if(value.isJsonNull())v="null";
            else v=top?value.getAsString():JSON.toJson(value);
            list.add(key+"="+v);
        }
        return String.join("&",list);
    }
    JsonObject post(String path,String content,boolean login)throws Exception{
        URL dest=new URL(HOST+path);
        if(!dest.getHost().equals("ru.iot.dreame.tech")||dest.getPort()!=13267||!dest.getProtocol().equals("https"))throw new IOException();
        return send(dest,content,login,true);
    }
    // A second transport is allowed only before the first byte of a request body.
    private JsonObject send(URL dest,String content,boolean login,boolean maySwitch)throws Exception{
        HttpsURLConnection con=null;
        boolean started=false;
        try{
            con=connect.open(dest);
            con.setInstanceFollowRedirects(false);con.setRequestMethod("POST");con.setConnectTimeout(8000);con.setReadTimeout(12000);con.setUseCaches(false);
            con.setDoOutput(true);con.setRequestProperty("User-Agent",cfg(79));
            String username=str(session,"email");
            con.setRequestProperty("dreame-meta","cv=a_"+cfg(65)+cfg(71)+md(username+"c").substring(0,8)+cfg(72)+md(username+"w").substring(0,8)+cfg(73)+str(session,"client"));
            con.setRequestProperty("Accept-Encoding","gzip");
            String region=str(session,"region"),lang=str(session,"lang"),country=str(session,"country"),tenant=str(session,"tenant_id");
            if(!region.isEmpty()&&!lang.isEmpty()&&!country.isEmpty()){
                // Compatibility field required by the existing Dreame protocol.
                Cipher aes=Cipher.getInstance("AES/ECB/PKCS5Padding");
                aes.init(Cipher.ENCRYPT_MODE,new SecretKeySpec(utf(cfg(55)),"AES"));
                con.setRequestProperty("dreame-rlc",Base64.getEncoder().encodeToString(aes.doFinal(utf(region+"|"+lang+"|"+country))));
            }
            con.setRequestProperty("tenant-id",tenant.isEmpty()?cfg(5):tenant);
            con.setRequestProperty("Authorization","Basic "+cfg(4).substring(cfg(4).lastIndexOf(' ')+1));
            if(!login)con.setRequestProperty("dreame-auth",access);
            con.setRequestProperty("Content-Type",login?"application/x-www-form-urlencoded":"application/json");
            byte[] data=utf(content);con.setFixedLengthStreamingMode(data.length);
            try(OutputStream out=con.getOutputStream()){started=true;out.write(data);}
            int status=con.getResponseCode();
            if(status==403)throw new Problem("Сервер отклонил доступ (403). Проверьте регион и режим в «Сеть и VPN».");
            if(status==401&&!login)throw new Expired();
            if(login&&(status==400||status==401)){
                if(!str(session,"refresh_token").isEmpty())throw new Expired();
                throw new Problem("Dreame отклонил вход. Проверьте почту, пароль Dreamehome и регион Россия.");
            }
            if(status==429)throw new Limited();
            if(status!=200)throw new Problem("Сервер Dreame ответил кодом "+status+". Проверьте связь.");
            try(InputStream input=con.getInputStream()){
                byte[] result=read("gzip".equalsIgnoreCase(con.getContentEncoding())?new GZIPInputStream(input):input,2000000);
                return JsonParser.parseString(new String(result,StandardCharsets.UTF_8)).getAsJsonObject();
            }
        }catch(IOException ex){
            if(maySwitch&&!started&&connect.alternate(ex)){
                if(con!=null){con.disconnect();con=null;}
                return send(dest,content,login,false);
            }
            throw ex;
        }finally{if(con!=null)con.disconnect();}
    }
    void login(String email,String pass)throws Exception{
        session=new JsonObject();session.addProperty("email",email);session.addProperty("client",UUID.randomUUID().toString().replace("-",""));
        token(cfg(74)+escape(email)+"&password="+md(pass+cfg(2)));
        JsonObject data=api("dreame-user-iot/iotuserbind/device/listV2",null);
        JsonArray devices=data.getAsJsonObject("page").getAsJsonArray("records");
        JsonObject found=null;int cnt=0,named=0;
        for(JsonElement el:devices){
            JsonObject d=el.getAsJsonObject();
            if(!MODEL.equals(str(d,"model")))continue;
            cnt++;if(found==null)found=d;
            if("Жужик".equalsIgnoreCase(str(d,"customName").trim())){found=d;named++;}
        }
        if(found==null||cnt>1&&named!=1)throw new Problem("В этом аккаунте не удалось однозначно определить Жужика модели R9547H.");
        String did=str(found,"did");
        if(did.isEmpty())throw new Problem("Не получен номер устройства.");
        JsonObject req=new JsonObject();req.addProperty("did",did);
        JsonObject info=api("dreame-user-iot/iotuserbind/device/info",req);
        if(!MODEL.equals(str(info,"model"))||!did.equals(str(info,"did")))throw new Problem("Dreame не подтвердил модель робота.");
        session.addProperty("did",did);
        String domain=str(info,"bindDomain");if(domain.isEmpty())domain=str(found,"bindDomain");
        String prefix=domain.isEmpty()?"":"-"+domain.split("[.]")[0];
        if(!prefix.matches("(-[a-zA-Z0-9_-]+)?"))throw new Problem("Неизвестный регион устройства.");
        session.addProperty("prefix",prefix);
    }
    private void token(String form)throws Exception{
        JsonObject data=post("dreame-auth/oauth/token",form,true);
        access=str(data,"access_token");if(access.isEmpty()||(str(data,"refresh_token").isEmpty()&&str(session,"refresh_token").isEmpty()))throw new Problem("Вход не подтверждён. Проверьте Dreamehome.");
        for(String k:new String[]{"refresh_token","tenant_id","lang","region","country"})if(!str(data,k).isEmpty())session.addProperty(k,str(data,k));
        expire=System.currentTimeMillis()+1000L*Math.max(60,num(data,"expires_in")-90);
    }
    JsonObject api(String path,JsonObject params)throws Exception{
        if(System.currentTimeMillis()>=expire){
            if(str(session,"refresh_token").isEmpty())throw new Problem("Нужен повторный вход в Dreamehome.");
            token(cfg(77)+str(session,"refresh_token"));vault.save(session);
        }
        String body="";
        if(params!=null){
            long ts=System.currentTimeMillis();String signature=md(canonical(params,true)+ts+cfg(55));
            params.addProperty("sign",signature);params.addProperty("timestamp",ts);body=JSON.toJson(params);
        }
        JsonObject result=post(path,body,false);
        boolean success=num(result,"code")==0||(!result.has("code")&&path.endsWith("/sendCommand")&&"true".equals(str(result,"success")));
        if(!success||!result.has("data")||!result.get("data").isJsonObject())
            throw new Problem("Нет ответа от Dreame. Код "+num(result,"code")+". Проверьте регион и связь.");
        return result.getAsJsonObject("data");
    }
    String did(){return str(session,"did");}
    JsonElement rpc(String method,JsonElement params)throws Exception{
        int id=++serial;
        JsonObject body=new JsonObject();body.addProperty("did",did());body.addProperty("id",id);
        JsonObject cmd=body.deepCopy();cmd.addProperty("method",method);cmd.add("params",params);body.add("data",cmd);
        JsonObject response=api("dreame-iot-com"+str(session,"prefix")+"/device/sendCommand",body);
        if(!response.has("result")||response.get("result").isJsonNull())throw new Problem("Робот не ответил на команду. Проверьте Dreamehome.");
        return response.get("result");
    }
    private JsonArray properties(int from,int end)throws Exception{
        JsonArray req=new JsonArray();
        for(int i=from;i<end;i++){
            int[] key=Robot.KEYS[i];
            JsonObject p=new JsonObject();p.addProperty("did",""+key[0]);p.addProperty("siid",key[1]);p.addProperty("piid",key[2]);req.add(p);
        }
        return rpc("get_properties",req).getAsJsonArray();
    }
    Robot snapshot()throws Exception{return new Robot(properties(0,10));}
    Robot beforeSpeech()throws Exception{
        // DND and call status can have large values. Query them separately, then recheck the actual cleaning state.
        JsonArray result=properties(10,12);
        result.addAll(properties(12,13));
        result.addAll(properties(0,10));
        return new Robot(result);
    }
    void install(String id,String url,String digest,long length)throws Exception{
        if(!phone(id)||length>12500000||length<10000000)throw new IOException();
        JsonObject data=new JsonObject();data.addProperty("id",id);data.addProperty("url",url);data.addProperty("md5",digest);data.addProperty("size",length);
        JsonObject req=new JsonObject();req.addProperty("did",did());req.addProperty("siid",7);req.addProperty("piid",4);req.addProperty("value",JSON.toJson(data));
        JsonArray batch=new JsonArray();batch.add(req);JsonArray result=rpc("set_properties",batch).getAsJsonArray();
        if(result.size()!=1||num(result.get(0).getAsJsonObject(),"code")!=0)throw new Problem("Жужик отклонил запрос обновления озвучки.");
    }
    void locate()throws Exception{
        JsonObject p=new JsonObject();p.addProperty("did",did());p.addProperty("siid",7);p.addProperty("aiid",1);p.add("in",new JsonArray());
        if(num(rpc("action",p).getAsJsonObject(),"code")!=0)throw new Problem("Робот не подтвердил команду поиска.");
    }
}
