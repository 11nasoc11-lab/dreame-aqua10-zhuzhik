package home.zhuzhik.community;
import android.content.Context;
import android.animation.*;
import android.view.animation.LinearInterpolator;
import java.util.Random;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.View;

final class ConsoleArt extends View {
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect=new RectF();
    private int level=-1;
    private final Shader rim=coat(0xff171b1c,0xff586164,0xff191e21,0);
    private final Shader shell=coat(0xfffbfaf4,0xffaeb9b9,0xff657274,31);
    private final Eyes eyes=new Eyes();
    private final Rect visiblePart=new Rect();
    private final Random random=new Random();
    private final ValueAnimator motion=ValueAnimator.ofFloat(0,1);
    private boolean active,visible,scheduled;
    private int kind,side=1,sequence;
    private final Runnable nextLook=()->{
        scheduled=false;
        if(!visible || !ValueAnimator.areAnimatorsEnabled())return;
        int n=sequence++%4;
        kind=n==0?0:n==2?1:random.nextBoolean()?2:1;
        side=-side;
        if(n==0 && sequence>1)side=random.nextBoolean()?1:-1;
        motion.setDuration(Eyes.duration(kind));
        motion.start();
    };
    ConsoleArt(Context c){
        super(c);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        motion.setInterpolator(new LinearInterpolator());
        motion.addUpdateListener(a->{
            eyes.pose(a.getAnimatedFraction()*Eyes.duration(kind),kind,side);
            invalidate();
        });
        motion.addListener(new AnimatorListenerAdapter(){
            @Override public void onAnimationEnd(Animator a){
                eyes.pose(0,0,1);invalidate();
                if(visible)schedule(1250+random.nextInt(1950));
            }
        });
    }
    private void schedule(int delay){
        if(!scheduled && ValueAnimator.areAnimatorsEnabled()){
            scheduled=true;postDelayed(nextLook,delay);
        }
    }
    void setActive(boolean on){active=on;checkVisibility();}
    void checkVisibility(){
        boolean on=active && isAttachedToWindow() && isShown() && hasWindowFocus()
                && getWindowVisibility()==VISIBLE && getLocalVisibleRect(visiblePart);
        if(on==visible)return;
        visible=on;
        if(on)schedule(480);
        else{removeCallbacks(nextLook);scheduled=false;motion.cancel();}
    }
    @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);checkVisibility();}
    @Override public void onVisibilityAggregated(boolean on){super.onVisibilityAggregated(on);checkVisibility();}
    @Override protected void onLayout(boolean changed,int l,int t,int r,int b){super.onLayout(changed,l,t,r,b);checkVisibility();}
    @Override protected void onDetachedFromWindow(){setActive(false);super.onDetachedFromWindow();}
    void charge(int n){if(n!=level){level=n;invalidate();}}
    void oval(Canvas c,int color,float l,float t,float r,float b){
        p.setColor(color);rect.set(l,t,r,b);c.drawOval(rect,p);
    }
    void pill(Canvas c,int color,float l,float t,float r,float b,float radius){
        p.setColor(color);rect.set(l,t,r,b);c.drawRoundRect(rect,radius,radius,p);
    }
    private static Shader coat(int a,int b,int d,float h){
        return new LinearGradient(-57,-h,49,h,new int[]{a,b,d},new float[]{0,.58f,1},Shader.TileMode.CLAMP);
    }
    @Override public void onDraw(Canvas c){
        float s=Math.min(getWidth(),getHeight())/168f;
        c.translate(getWidth()/2f,getHeight()/2f);c.scale(s,s);
        p.setStyle(Paint.Style.FILL);p.setColor(0x2BBAD3D3);
        for(int i=-8;i<=8;i++)for(int j=-7;j<=7;j++)if(i*i+j*j>35)c.drawCircle(11*i,11*j,.8f,p);
        p.setStrokeWidth(1.2f);p.setStyle(Paint.Style.STROKE);
        oval(c,0x44455759,-69,-69,69,69);
        p.setStrokeWidth(3.2f);p.setStrokeCap(Paint.Cap.ROUND);rect.set(-74,-74,74,74);
        for(int k=0;k<40;k++){
            p.setColor(level<0? (k<10?0xffffb765:0xff435154) : (k*2.5<level?(level<20?0xffff866a:0xff9bebcf):0xff435154));
            c.drawArc(rect,-88+9*k,3.8f,false,p);
        }
        p.setStyle(Paint.Style.FILL);
        oval(c,0x71000000,-59,-31,59,50);
        c.rotate(-9);
        p.setShader(rim);
        for(int i=14;i>0;i--)oval(c,Color.WHITE,-57,i-43,57,i+39);
        p.setShader(null);
        pill(c,0xff0a0e10,-26,34,26,50,8);
        pill(c,0xffb3cac9,-11,43,11,45,1);
        oval(c,0xff171d20,-58,-46,58,40);
        p.setShader(shell);
        oval(c,Color.WHITE,-57,-46,57,38);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1);
        oval(c,0xfff8fbf1,-56,-45,56,37);
        oval(c,0xff747f7c,-52,-42,52,34);
        p.setStyle(Paint.Style.FILL);
        oval(c,0x72000000,-22,-37,22,-11);
        pill(c,0xff384344,-19,-34,19,-16,8);
        oval(c,0xff404749,-19,-45,19,-23);
        oval(c,0xfff7a94b,-19,-47,19,-26);
        oval(c,0xffffd699,-18,-47,18,-28);
        oval(c,0xffffb765,-14,-45,14,-30);
        pill(c,0xffd7e0dd,-40,-10,40,23,17);
        pill(c,0xff465156,-40,-12,40,21,17);
        pill(c,0xff101617,-38,-10,38,19,15);
        eye(c,-1);
        eye(c,1);
    }
    private void eye(Canvas c,int sign){
        float lead=sign*eyes.gaze, open=1-eyes.shut;
        float narrow=eyes.suspicion;
        float x=sign*(15.4f-1.6f*narrow)+7.1f*eyes.gaze;
        float y=5.1f+eyes.shut-.95f*lead;
        float width=9.9f-1.05f*narrow-.7f*lead;
        float height=1.05f+open*(3.65f-1.05f*narrow+.78f*lead);
        float tilt=sign*(-15+5*eyes.shut-9*narrow+6*lead);
        c.save();c.translate(x,y);c.rotate(tilt);
        pill(c,0x33ff9b27,-width-1.9f,-height-1.8f,width+1.9f,height+1.8f,5);
        pill(c,0xffffb765,-width,-height,width,height,Math.min(3,height));
        c.restore();
    }
    static class Symbol extends Drawable {
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        final int index;
        Symbol(int n,int color,int size){index=n;p.setColor(color);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.9f);
            p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);setBounds(0,0,size,size);}
        public void draw(Canvas c){
            c.save();float k=getBounds().width()/24f;c.translate(getBounds().left,getBounds().top);c.scale(k,k);
            if(index==0){Path h=new Path();h.moveTo(3,10);h.lineTo(12,3);h.lineTo(21,10);h.lineTo(21,20);h.lineTo(3,20);h.close();c.drawPath(h,p);c.drawLine(10,15,14,15,p);}
            if(index==1){for(int i=0;i<5;i++){int y=new int[]{3,7,10,5,2}[i];c.drawLine(3+4.5f*i,12-y,3+4.5f*i,12+y,p);}}
            if(index==2){for(int i=0;i<3;i++){int a=i==1?16:8,b=5+7*i;c.drawLine(3,b,a-3,b,p);c.drawLine(a+3,b,21,b,p);c.drawCircle(a,b,2.4f,p);}}
            if(index==3){c.drawArc(3,3,21,21,-70,270,false,p);c.drawLine(3,5,3,11,p);c.drawLine(3,11,8,11,p);c.drawLine(12,8,12,12,p);c.drawLine(12,12,15,14,p);}
            c.restore();
        }
        public void setAlpha(int a){p.setAlpha(a);}
        public void setColorFilter(ColorFilter f){p.setColorFilter(f);}
        public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    }
}
