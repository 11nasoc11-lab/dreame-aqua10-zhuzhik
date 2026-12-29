package home.zhuzhik.community;

// Key poses in milliseconds. One glance, a longer double take, or a blink at rest.
final class Eyes {
    float gaze, suspicion, shut;
    private static float ease(float t,float start,float end) {
        float f=Math.max(0,Math.min(1,(t-start)/(end-start)));
        return f*f*(3-2*f);
    }
    private static float blink(float t){
        return ease(t,0,72)-ease(t,102,238);
    }
    static int duration(int kind){return kind==0?2440:kind==1?1520:490;}
    void pose(float t,int kind,int side){
        if(kind==2){
            gaze=suspicion=0;
            shut=blink(t)+blink(t-244);
            return;
        }
        // Lids narrow before the eyes move. The glance overshoots, then settles.
        gaze=1.07f*ease(t,145,307)-.07f*ease(t,307,420);
        suspicion=ease(t,0,315);
        shut=blink(t-625);
        if(kind==0){
            gaze-=2.07f*ease(t,1030,1255)-.05f*ease(t,1255,1370);
            gaze+=1.02f*ease(t,2030,2290);
            suspicion-=.42f*ease(t,940,1120)-.42f*ease(t,1120,1390)+ease(t,2080,2440);
            shut+=blink(t-1920);
        }else{
            gaze-=ease(t,1110,1375);
            suspicion-=ease(t,1160,1520);
        }
        gaze*=side;
    }
}
