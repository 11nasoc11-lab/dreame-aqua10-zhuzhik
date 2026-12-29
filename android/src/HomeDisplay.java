package home.zhuzhik.community;

// The service and history keep the original values even when the dashboard hides them.
final class HomeDisplay {
    static String last(String value,boolean pack){
        int split=value.indexOf('·');
        return pack || value.isEmpty()?value:split<0?"подтверждена":value.substring(split+1).trim();
    }
    static String message(String text,boolean pack,boolean count){
        if(pack && count)return text;
        if(text.startsWith("Установлен ") && text.endsWith(" уборок. Готово!")){
            int at=text.indexOf(" · ");
            if(at>=0){
                String result=pack?text.substring(0,at):"Голос обновлён";
                return count?result+text.substring(at):result+". Готово!";
            }
        }
        if(!pack){
            if(text.startsWith("Связь есть. Жужик использует "))return "Жужик на связи.";
            if(text.startsWith("Передаю "))return "Передаю озвучку. Не начинайте уборку.";
            if(text.startsWith("Предыдущая передача подтверждена. Пакет "))return "Предыдущая передача подтверждена.";
        }
        return text;
    }
}
