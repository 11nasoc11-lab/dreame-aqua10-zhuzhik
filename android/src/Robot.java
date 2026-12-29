package home.zhuzhik.community;
import java.util.*;
import com.google.gson.*;
import static home.zhuzhik.community.Voice.*;
final class Robot {
    static final int[][] KEYS={{0,2,1},{1,2,2},{2,3,1},{3,3,2},{6,4,1},{12,4,7},{30,4,25},{96,7,2},{132,12,3},{147,15,5},{76,5,1},{79,5,4},{393,10001,1}};
    final JsonObject props=new JsonObject();
    final int count,battery;
    final String pack;
    Robot(JsonArray values){
        for(JsonElement el:values){
            JsonObject p=el.getAsJsonObject();if(num(p,"code")!=0||!p.has("value"))continue;
            for(int[] k:KEYS)if((num(p,"siid")==k[1]&&num(p,"piid")==k[2])||(!p.has("siid")&&num(p,"did")==k[0]))props.add(""+k[0],p.get("value"));
        }
        count=n(132);battery=n(2);pack=str(props,"96");
    }
    int n(int id){return num(props,""+id);}
    boolean complete(){return count>=0&&!pack.isEmpty()&&battery>=0&&battery<=100&&n(1)>=0&&n(3)>=0&&n(6)>=0&&n(12)>=0&&n(30)>=0&&n(147)>=0;}
    boolean onBase(){return (n(3)==1||n(3)==3)&&n(12)==0&&(n(6)==0||n(6)==6||n(6)==14);}
    boolean ready(){return complete()&&onBase()&&battery>=20&&n(1)==0&&n(30)==0&&n(147)==0;}
    boolean cleaning(){return n(3)==2&&n(12)>=1&&n(12)<=3&&(n(6)==2||n(6)==18||n(6)==19);}
    boolean quiet(){
        String d=str(props,"76"),list=str(props,"79");
        if(d.equals("true")||d.equals("1"))return true;
        if(!list.isEmpty()&&!list.equals("null")){
            try{
                for(JsonElement e:JsonParser.parseString(list).getAsJsonArray()){
                    String enabled=str(e.getAsJsonObject(),"en");
                    if(!enabled.equals("0")&&!enabled.equals("false"))return true;
                }
                return false;
            }catch(Exception e){return true;}
        }
        return !d.equals("false")&&!d.equals("0");
    }
    boolean speakingAllowed(int hour){
        if(!complete()||hour<9||hour>=21||!cleaning()||n(1)!=0||n(30)!=0||n(147)!=0||quiet())return false;
        String s=str(props,"393");
        if(s.equals("0"))return true;
        if(s.isEmpty()||s.equals("null"))return false;
        try{
            JsonObject t=JsonParser.parseString(s).getAsJsonObject();
            return num(t,"result")==0&&("end".equals(str(t,"operType"))||"end".equals(str(t,"operation")));
        }catch(Exception e){return false;}
    }
    String description(){
        String state=n(1)>0?"Ошибка робота":n(147)==1?"Выгружает пыль":n(30)==1?"Промывка":n(30)==2?"Сушка":onBase()?"На базе":cleaning()?"Уборка":n(3)==5?"На пути к базе":"Ожидание";
        return state+"  ·  "+battery+"%  ·  "+pack+"  ·  Уборок "+count;
    }
    String diagnostic(){
        StringBuilder b=new StringBuilder("Жужик Android 1.3.5 · ");
        for(int id:new int[]{0,1,2,3,6,12,30,132,147})b.append(id).append("=").append(n(id)).append(" ");
        return b+"· "+(phone(pack)||laptop(pack)?pack:"другой пакет")+(props.has("393")?" · тишина "+quiet():"");
    }
}
