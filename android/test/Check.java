package home.zhuzhik.community;
import java.io.*;
import java.util.*;
import com.google.gson.*;
class Check{
 public static void main(String[] args)throws Exception{
    Voice voice=new Voice(s->new FileInputStream("assets/"+s));
    JsonObject p=voice.initial;
    Map<String,Set<Integer>> seen=new HashMap<>();
    for(int r=0;r<120;r++){
        if(r==0||r==1||r==9){
           voice.assemble(p,new File("build/"+r+".tar.gz"));
           try(FileWriter out=new FileWriter("build/"+r+".json")){out.write(p.toString());}
        }
        JsonObject n=voice.next(p,Voice.str(p,"pack"),r+46);
        for(String k:voice.pools.keySet()){
            int before=Voice.num(p.getAsJsonObject("picks").getAsJsonObject(k),"id"),now=Voice.num(n.getAsJsonObject("picks").getAsJsonObject(k),"id");
            if(before==now)throw new Error();
            if(r%voice.pools.getAsJsonArray(k).size()==0)seen.put(k,new HashSet<>());
            if(!seen.get(k).add(before))throw new Error();
        }
        p=n;
    }
    System.out.println("120 full draws OK, 3 archives ready");
 }
}
