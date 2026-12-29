package home.zhuzhik.community;
import java.util.Random;
import com.google.gson.JsonObject;
import static home.zhuzhik.community.Voice.*;

// Durable evidence belongs to the confirmed package. Timers use elapsedRealtime.
final class Rotation {
    enum Step { FOREIGN, NO_HISTORY, ROLLBACK, PENDING, WAIT, SETTLE, UPDATE, SPEAK, IDLE }
    final Random rand;
    long due=-1, dock=-1;
    int seen=-1;
    String lastPack="";
    boolean planned;
    Rotation(Random r){rand=r;}
    void lost(){dock=-1;due=-1;}
    static boolean observed(JsonObject s){return "true".equals(str(s,"trip"));}
    static boolean linked(Robot r, JsonObject s){
        return r.complete() && phone(r.pack) && s!=null && r.pack.equals(str(s,"pack"))
            && num(s,"counter")>=0 && r.count>=num(s,"counter");
    }
    // Never infer a trip simply from reconnecting, a missing sensor, a pause, or dock maintenance.
    static boolean observe(Robot r, JsonObject s, long wall){
        if(!linked(r,s))return false;
        int previous=num(s,"counter");
        // A manual lift can be followed by an idle period off the base and a short voice return.
        boolean offBase=r.n(3)==2 && r.n(0)==2 && r.n(6)==0 && r.n(12)==0 && r.n(30)==0 && r.n(147)==0;
        boolean returning=r.n(3)==5 || (r.n(3)==2 && (r.n(6)==3 || r.n(0)==5));
        boolean away=r.n(1)==0 && (r.cleaning()||returning||offBase);
        if(away){
            if(observed(s))return false;
            s.addProperty("trip",true);
            s.remove("lateUntil");
            return true;
        }
        // Some robots report the completed count just after the voice write.
        if(!observed(s) && r.onBase() && r.count==previous+1 && s.has("lateUntil")){
            long until=s.get("lateUntil").getAsLong();
            if(wall<=until && wall>=until-180000){
                s.addProperty("counter",r.count);
                s.remove("lateUntil");
                return true;
            }
        }
        return false;
    }
    static void stamp(Robot before,JsonObject previous,JsonObject next,long wall){
        if(previous!=null && observed(previous) && before.count==num(previous,"counter"))
            next.addProperty("lateUntil",wall+180000);
    }
    Step tick(Robot r, JsonObject state, boolean pending, int said, boolean speak, int hour,long now){
        if(!r.complete()||!phone(r.pack))return Step.FOREIGN;
        if(pending)return Step.PENDING;
        if(state==null||!r.pack.equals(str(state,"pack"))||num(state,"counter")<0)return Step.NO_HISTORY;
        if(!lastPack.equals(r.pack)||seen!=r.count){
            lost();planned=false;seen=r.count;lastPack=r.pack;
        }
        int prev=num(state,"counter");
        if(prev>r.count)return Step.ROLLBACK;
        if(!r.ready())dock=-1;
        if(r.count>prev || (observed(state)&& !r.cleaning())){
            due=-1;
            if(!r.ready())return Step.WAIT;
            if(dock<0)dock=now;
            return now-dock<40000?Step.SETTLE:Step.UPDATE;
        }
        if(!r.cleaning()){due=-1;return Step.IDLE;}
        if(!planned){
            planned=true;
            if(speak&&said!=prev&&rand.nextInt(3)!=0)due=now+(300+rand.nextInt(601))*1000L;
        }
        if(due>=0&&now>=due){
            long late=now-due;due=-1;
            if(late<90000&&speak&&said!=prev&&r.speakingAllowed(hour))return Step.SPEAK;
        }
        return Step.IDLE;
    }
}
