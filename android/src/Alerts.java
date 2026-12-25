package home.zhuzhik.community;

// No "alive", progress, battery or success notifications. A missing phone at idle is normal.
final class Alerts {
    enum Kind { NONE, NETWORK, UPLOAD, AUTH, MISMATCH, SERVICE }
    static Kind decide(boolean expired,boolean mismatch,boolean transfer,boolean network,boolean pending,
                       boolean manual,boolean auto,int failures){
        if(expired)return Kind.AUTH;
        if(mismatch&&auto)return Kind.MISMATCH;
        if(transfer)return Kind.UPLOAD;
        if(network&&(pending||manual))return Kind.NETWORK;
        if(!network&&auto&&failures>=3)return Kind.SERVICE;
        return Kind.NONE;
    }
    static boolean shouldPost(String previous,Kind next,boolean visible){
        if(visible&&"UPLOAD".equals(previous)&&(next==Kind.NETWORK||next==Kind.SERVICE))return false;
        return next!=Kind.NONE&&(!next.name().equals(previous)||!visible);
    }
    static String title(Kind k){
        switch(k){
            case AUTH:return "Войдите в Dreamehome заново";
            case MISMATCH:return "Автосмена остановлена";
            case NETWORK:return "Для смены реплик нужен Wi-Fi";
            case UPLOAD:return "Смена реплик не подтверждена";
            default:return "Нет связи с Жужиком";
        }
    }
}
