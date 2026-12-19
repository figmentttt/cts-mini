package local.ctsgesture;

import java.util.ArrayList;
import java.util.List;
import local.ctsgesture.GestureTemplate.Pt;

public final class SwipeDetectorTest {
    private static int matches;
    private static void abs(SwipeDetector d,String label,int v,long t) {
        d.accept("EV_ABS "+label+" "+String.format("%08x",v),t);
    }
    private static void syn(SwipeDetector d,long t) { d.accept("EV_SYN SYN_REPORT 00000000",t); }
    private static void pos(SwipeDetector d,Pt p,long t) {
        abs(d,"ABS_MT_POSITION_X",(int)Math.round(p.x*4095),t);
        abs(d,"ABS_MT_POSITION_Y",(int)Math.round(p.y*4095),t);
        syn(d,t);
    }
    private static void gesture(SwipeDetector d,List<Pt> path,long time,long duration,boolean multi,boolean release) {
        abs(d,"ABS_MT_TRACKING_ID",123,time);
        for(int i=0;i<path.size();i++) {
            long t=time+duration*i/Math.max(1,path.size()-1);
            pos(d,path.get(i),t);
            if(multi&&i==0) {
                abs(d,"ABS_MT_SLOT",1,t+1);abs(d,"ABS_MT_TRACKING_ID",124,t+1);
                abs(d,"ABS_MT_TRACKING_ID",-1,t+2);abs(d,"ABS_MT_SLOT",0,t+2);
            }
        }
        if(release) abs(d,"ABS_MT_TRACKING_ID",-1,time+duration+10);
    }
    private static void expect(int n) {
        if(matches!=n)throw new AssertionError("Expected "+n+", got "+matches);
    }
    private static Pt p(double x,double y){return new Pt(x,y);}
    public static void main(String[] args) {
        GestureTemplate up=GestureTemplate.stroke(List.of(p(.52,.92),p(.5,.80),p(.5,.65)));
        up=GestureTemplate.decode(up.encode());
        SwipeDetector d=new SwipeDetector(4095,4095,up,1,()->matches++);
        gesture(d,List.of(p(.53,.925),p(.51,.80),p(.51,.66)),1000,300,false,true);expect(1);
        gesture(d,List.of(p(.9,.92),p(.9,.65)),2000,300,false,true);expect(1);
        gesture(d,List.of(p(.52,.92),p(.52,.99)),3000,200,false,true);expect(1);
        gesture(d,List.of(p(.52,.92),p(.78,.92)),4000,200,false,true);expect(1);
        gesture(d,List.of(p(.52,.92),p(.5,.80)),5000,200,false,true);expect(1);
        gesture(d,List.of(p(.52,.92),p(.50,.65)),6000,2800,false,true);expect(1);
        gesture(d,List.of(p(.52,.92),p(.50,.65)),10000,300,true,true);expect(1);
        GestureTemplate l=GestureTemplate.stroke(List.of(p(.5,.4),p(.5,.65),p(.72,.65)));
        SwipeDetector ld=new SwipeDetector(4095,4095,l,1,()->matches++);
        gesture(ld,List.of(p(.51,.41),p(.51,.66),p(.73,.66)),12000,350,false,true);expect(2);
        gesture(ld,List.of(p(.5,.4),p(.72,.65)),13000,350,false,true);expect(2);
        gesture(ld,List.of(p(.5,.4),p(.5,.65),p(.72,.65)),14000,350,false,false);expect(2);
        GestureTemplate tap=GestureTemplate.decode(GestureTemplate.tap(p(.5,.5)).encode());
        SwipeDetector td=new SwipeDetector(4095,4095,tap,1,()->matches++);
        gesture(td,List.of(p(.5,.5)),15000,80,false,true);expect(2);
        gesture(td,List.of(p(.508,.503)),15200,80,false,true);expect(3);
        gesture(td,List.of(p(.5,.5)),16000,80,false,true);expect(3);
        gesture(td,List.of(p(.5,.5)),17000,80,false,true);expect(3);
        gesture(td,List.of(p(.8,.5)),17200,80,false,true);expect(3);
        System.out.println("Custom gesture recognizer: 15 tests passed.");
    }
}
