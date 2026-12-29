package home.zhuzhik.community;
import java.io.*;
import java.net.*;
import java.util.UUID;
import java.nio.charset.StandardCharsets;

final class Share implements Closeable {
    interface Listener extends Closeable {int port();Peer accept()throws IOException;}
    static final class Peer implements Closeable {
        final InetAddress ip;
        final InputStream in;
        final OutputStream out;
        final Closeable socket;
        Peer(InetAddress addr,InputStream input,OutputStream output,Closeable owner){
            ip=addr;in=input;out=output;socket=owner;
        }
        public void close()throws IOException{socket.close();}
    }
    static final int TEST_PORT=36655;
    static Listener standard(InetAddress addr,int preferred)throws IOException{
        ServerSocket server=new ServerSocket();
        try{
            if(preferred!=0)server.setReuseAddress(true);
            try{server.bind(new InetSocketAddress(addr,preferred),4);}
            catch(BindException e){
                if(preferred==0)throw e;
                server.bind(new InetSocketAddress(addr,0),4);
            }
        }catch(IOException e){server.close();throw e;}
        return new Listener(){
            public int port(){return server.getLocalPort();}
            public Peer accept()throws IOException{
                Socket s=server.accept();
                try{s.setSoTimeout(4000);return new Peer(s.getInetAddress(),s.getInputStream(),s.getOutputStream(),s);}
                catch(IOException ex){s.close();throw ex;}
            }
            public void close()throws IOException{server.close();}
        };
    }
    private final Listener server;
    private final InetAddress local;
    private final File archive;
    private final String path;
    private final Thread worker;
    final String url;
    final boolean bound;
    volatile boolean sent,closed,head,get,connected,otherNetwork;
    volatile int failures;
    volatile long bytes;
    private volatile Peer current;
    Share(InetAddress addr,File file)throws IOException{this(addr,file,standard(addr,file==null?TEST_PORT:0),false);}
    Share(InetAddress addr,File file,Listener listener,boolean boundWifi){
        local=addr;archive=file;server=listener;bound=boundWifi;
        path=file==null?"/":"/"+UUID.randomUUID()+"/voice.tar.gz";
        url="http://"+addr.getHostAddress()+":"+server.port()+path;
        worker=new Thread(this::run,"Zhuzhik local upload");worker.setDaemon(true);worker.start();
    }
    String stage(){
        if(sent)return "Файл отправлен";
        if(get)return "Скачивание прервано";
        if(head)return "Запрошен только размер";
        if(connected)return "Есть соединение без запроса файла";
        if(otherNetwork)return "Соединение извне домашней подсети отклонено";
        if(failures>0)return "Ошибка при приёме соединения";
        return "Нет входящего соединения";
    }
    String summary(){
        return stage()+" · "+bytes+" из "+(archive==null?0:archive.length())+" байт · "+
            (bound?"привязка Wi-Fi":"адрес Wi-Fi")+" · ошибок "+failures;
    }
    private void run(){
        while(!closed){
            try(Peer client=server.accept()){
                current=client;if(closed)return;
                byte[] peer=client.ip.getAddress(),here=local.getAddress();
                if((!client.ip.isSiteLocalAddress()&&!client.ip.isLoopbackAddress())||peer.length!=4||here.length!=4||
                        peer[0]!=here[0]||peer[1]!=here[1]||peer[2]!=here[2]){otherNetwork=true;continue;}
                connected=true;
                BufferedReader request=new BufferedReader(new InputStreamReader(client.in,StandardCharsets.US_ASCII));
                StringBuilder h=new StringBuilder();int ch;
                while(h.length()<10000&&(ch=request.read())!=-1){
                    h.append((char)ch);int len=h.length();
                    if(len>=4&&h.charAt(len-1)=='\n'&&h.substring(len-4).equals("\r\n\r\n"))break;
                }
                String line=h.toString().split("\r\n",2)[0];
                boolean fetch=line.startsWith("GET "+path+" HTTP/");
                OutputStream out=client.out;
                if(!fetch&&!line.startsWith("HEAD "+path+" HTTP/")){
                    out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".getBytes(StandardCharsets.US_ASCII));continue;
                }
                if(fetch)get=true;else head=true;
                byte[] demo="Жужик · Соединение с телефоном установлено. Можно закрыть страницу.".getBytes(StandardCharsets.UTF_8);
                long length=archive==null?demo.length:archive.length();
                String mime=archive==null?"text/plain; charset=utf-8":"application/gzip";
                out.write(("HTTP/1.1 200 OK\r\nContent-Type: "+mime+"\r\nContent-Length: "+length+"\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                if(fetch){
                    if(archive==null){out.write(demo);out.flush();sent=true;return;}
                    try(InputStream src=new FileInputStream(archive)){
                        byte[] buf=new byte[32768];int n;long total=0;
                        while(!closed&&(n=src.read(buf))!=-1){out.write(buf,0,n);total+=n;bytes=Math.max(bytes,total);}
                        out.flush();if(total==length)sent=true;
                    }
                }
            }catch(IOException e){
                if(!closed){failures++;try{Thread.sleep(120);}catch(InterruptedException ignored){return;}}
            }finally{current=null;}
        }
    }
    public void close()throws IOException{closed=true;server.close();Peer c=current;if(c!=null)c.close();}
}
