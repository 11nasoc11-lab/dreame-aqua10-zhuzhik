package home.zhuzhik.community;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import java.security.*;
import java.nio.charset.StandardCharsets;
import com.google.gson.*;

final class Voice {
    interface Source {InputStream open(String name) throws IOException;}
    final Source source;
    final JsonObject pools,initial,lines,hashes;
    final String expected;
    private static final Random random=new SecureRandom();
    static final int[] ALSO={9,56,57,105,126,129,130,133,134,135,136,280};
    static byte[] read(InputStream is,int limit)throws IOException{
        try(InputStream f=is;ByteArrayOutputStream o=new ByteArrayOutputStream()){
            byte[] buf=new byte[16384];int n;
            while((n=f.read(buf))!=-1){if(o.size()+n>limit)throw new IOException();o.write(buf,0,n);}return o.toByteArray();
        }
    }
    static String hex(byte[] data){
        StringBuilder s=new StringBuilder();for(byte b:data){s.append("0123456789abcdef".charAt((b&255)>>4));s.append("0123456789abcdef".charAt(b&15));}return s.toString();
    }
    static String hash(String algorithm,byte[] data)throws Exception{return hex(MessageDigest.getInstance(algorithm).digest(data));}
    static JsonObject json(InputStream s)throws IOException{return JsonParser.parseString(new String(read(s,500000),StandardCharsets.UTF_8)).getAsJsonObject();}
    static String str(JsonObject j,String k){return j!=null&&j.has(k)&&j.get(k).isJsonPrimitive()?j.get(k).getAsString():"";}
    static int num(JsonObject j,String k){try{return Integer.parseInt(str(j,k));}catch(Exception e){return -1;}}
    Voice(Source src)throws IOException{
        source=src;JsonObject j=json(src.open("approved.json"));pools=j.getAsJsonObject("pools");initial=j.getAsJsonObject("initial");lines=json(src.open("lines.json"));
        expected=str(j,"base_sha256");hashes=j.getAsJsonObject("clip_sha256");
        if(hashes==null||hashes.size()!=107)throw new IOException();
        if(pools.size()!=24||lines.size()!=107||!str(j,"verified_locate").equals("45"))throw new IOException();
    }
    static boolean laptop(String id){return id.matches("JZ6[345]");}
    static boolean phone(String id){return id.matches("JP0[12]");}
    JsonObject next(JsonObject prev,String from,int count){
        JsonObject state=new JsonObject(),selected=new JsonObject();
        for(String event:pools.keySet()){
            JsonArray all=pools.getAsJsonArray(event);
            JsonObject old=prev==null?null:prev.getAsJsonObject("picks").getAsJsonObject(event);
            int last=num(old,"id");List<Integer> bag=new ArrayList<>();
            if(old!=null)for(JsonElement x:old.getAsJsonArray("left"))if(all.contains(x)&&x.getAsInt()!=last)bag.add(x.getAsInt());
            if(bag.isEmpty())for(JsonElement x:all)bag.add(x.getAsInt());
            List<Integer> options=new ArrayList<>(bag);if(options.size()>1)options.remove(Integer.valueOf(last));
            int pick=options.get(random.nextInt(options.size()));bag.remove(Integer.valueOf(pick));
            JsonObject row=new JsonObject();row.addProperty("id",pick);JsonArray left=new JsonArray();for(int i:bag)left.add(i);
            row.add("left",left);selected.add(event,row);
        }
        state.add("picks",selected);state.addProperty("counter",count);state.addProperty("pack",from.equals("JP01")?"JP02":"JP01");
        return state;
    }
    static void oct(byte[] h,int pos,int n,int value)throws IOException{
        String x=Integer.toOctalString(value);if(x.length()>=n)throw new IOException();
        Arrays.fill(h,pos,pos+n-1,(byte)'0');h[pos+n-1]=0;
        System.arraycopy(x.getBytes(StandardCharsets.US_ASCII),0,h,pos+n-1-x.length(),x.length());
    }
    void assemble(JsonObject state,File file)throws Exception{
        Map<String,Integer> ids=new HashMap<>();
        for(String ev:pools.keySet()){
            int id=num(state.getAsJsonObject("picks").getAsJsonObject(ev),"id");
            if(!pools.getAsJsonArray(ev).contains(new JsonPrimitive(id)))throw new IOException();
            ids.put(ev+".ogg",id);
        }
        for(int ev:ALSO)ids.put(ev+".ogg",ids.get("7.ogg"));
        int files=0;MessageDigest dig=MessageDigest.getInstance("SHA-256");
        try(DigestInputStream in=new DigestInputStream(source.open("base.tar.gz"),dig);
            DataInputStream tar=new DataInputStream(new GZIPInputStream(in,32768));
            GZIPOutputStream out=new GZIPOutputStream(new BufferedOutputStream(new FileOutputStream(file)),32768)){
            byte[] head=new byte[512],pad=new byte[1024];
            for(;;){
                tar.readFully(head);if(head[0]==0)break;
                int end=0;while(end<100&&head[end]!=0)end++;
                String key=new String(head,0,end,StandardCharsets.US_ASCII);
                int len=Integer.parseInt(new String(head,124,12,StandardCharsets.US_ASCII).trim(),8);
                if(len<0||len>4000000||++files>622)throw new IOException();
                byte[] content=new byte[len];tar.readFully(content);tar.readFully(pad,0,(-len)&511);
                Integer i=ids.remove(key);
                if(i!=null){
                    content=read(source.open("audio/"+i+".ogg"),500000);
                    if(!hash("SHA-256",content).equals(str(hashes,i.toString()))||content.length<100||!new String(content,0,4,StandardCharsets.US_ASCII).equals("OggS"))throw new IOException();
                    len=content.length;oct(head,124,12,len);Arrays.fill(head,148,156,(byte)32);
                    int sum=0;for(byte b:head)sum+=b&255;oct(head,148,7,sum);
                }
                out.write(head);out.write(content);Arrays.fill(pad,(byte)0);out.write(pad,0,(-len)&511);
            }
            if(files!=622||!ids.isEmpty())throw new IOException();
            while(tar.read(pad)!=-1){}while(in.read(pad)!=-1){}
            if(!hex(dig.digest()).equals(expected))throw new IOException();
            out.write(new byte[1024]);
        }
        if(file.length()<10000000||file.length()>12500000)throw new IOException();
    }
}
