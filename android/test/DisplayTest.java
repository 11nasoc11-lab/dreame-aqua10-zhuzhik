package home.zhuzhik.community;
public class DisplayTest {
    public static void main(String[] args) {
        for(boolean pack:new boolean[]{true,false})for(boolean count:new boolean[]{true,false}){
            String s=HomeDisplay.message("Установлен JP02 · 46 уборок. Готово!",pack,count);
            assert s.contains("JP02")==pack && s.contains("46")==count;
            assert !s.contains(" · .");
            String last=HomeDisplay.last("JP01 · 29.12 в 19:40",pack);
            assert last.contains("JP01")==pack && last.endsWith("29.12 в 19:40");
            for(String msg:new String[]{"Передаю JP01. Не начинайте уборку.","Предыдущая передача подтверждена. Пакет JP01 активен.","Связь есть. Жужик использует JP01."})
                assert HomeDisplay.message(msg,pack,count).contains("JP01")==pack;
            assert HomeDisplay.message("Нет связи.",pack,count).equals("Нет связи.");
        }
        Eyes e=new Eyes();
        for(int k=0;k<3;k++)for(int dir:new int[]{1,-1}){
            float min=0,max=0;
            int closed=0;
            for(int t=0;t<=Eyes.duration(k);t++){
                e.pose(t,k,dir);
                min=Math.min(min,e.gaze);max=Math.max(max,e.gaze);
                if(e.shut>0.95f)closed++;
                assert e.shut>=0 && e.shut<=1 && Math.abs(e.gaze)<1.1 && e.suspicion>=-0.001f && e.suspicion<1.01;
            }
            assert closed>=30 && (k!=0 || min<=-1 && max>=1);
            assert Math.abs(e.gaze)<0.001f && e.shut<.1f;
        }
        System.out.println("OK: 4 display combinations, messages, dates, blinks and gaze.");
    }
}
