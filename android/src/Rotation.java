package home.zhuzhik.community;
import java.util.Random;
import com.google.gson.JsonObject;
import static home.zhuzhik.community.Voice.*;

// All clocks in this class are monotonic milliseconds. No commands or timers are issued here.
final class Rotation {
    enum Step { FOREIGN, NO_HISTORY, ROLLBACK, PENDING, WAIT, SETTLE, UPDATE, SPEAK, IDLE }
    final Random rand;
    long due=-1, dock=-1;
    int seen=-1;
    String lastPack="";
    boolean planned;
    Rotation(Random r){rand=r;}
    void lost(){dock=-1;due=-1;}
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
        if(r.count>prev){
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
