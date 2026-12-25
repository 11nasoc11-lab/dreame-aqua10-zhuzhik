package home.zhuzhik.community;
import java.io.*;
import java.net.*;
import java.util.UUID;
import java.nio.charset.StandardCharsets;

final class Share implements Closeable {
    private final ServerSocket server;
    private final File archive;
    private final String path="/"+UUID.randomUUID()+"/voice.tar.gz";
    private final Thread worker;
    final String url;
    volatile boolean sent;
    Share(InetAddress addr,File file)throws IOException{
        archive=file;server=new ServerSocket(0,3,addr);
        url="http://"+addr.getHostAddress()+":"+server.getLocalPort()+path;
        worker=new Thread(this::run,"Zhuzhik local upload");worker.setDaemon(true);worker.start();
    }
    void run(){
        while(!server.isClosed()){
            try(Socket client=server.accept()){
                if(!client.getInetAddress().isSiteLocalAddress()&&!client.getInetAddress().isLoopbackAddress())continue;
                client.setSoTimeout(2500);InputStream in=client.getInputStream();StringBuilder head=new StringBuilder();int ch;
                while(head.length()<10000&&(ch=in.read())!=-1){
                    head.append((char)ch);int len=head.length();
                    if(len>=4&&head.substring(len-4).equals("\r\n\r\n"))break;
                }
                String line=head.toString().split("\r\n",2)[0];boolean get=line.startsWith("GET "+path+" HTTP/");
                OutputStream out=client.getOutputStream();
                if(!get&&!line.startsWith("HEAD "+path+" HTTP/")){
                    out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".getBytes(StandardCharsets.US_ASCII));continue;
                }
                out.write(("HTTP/1.1 200 OK\r\nContent-Type: application/gzip\r\nContent-Length: "+archive.length()+"\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                if(get)try(InputStream src=new FileInputStream(archive)){
                    byte[] buf=new byte[32768];int n;
                    while((n=src.read(buf))!=-1)out.write(buf,0,n);
                    out.flush();sent=true;
                }
            }catch(IOException ignored){}
        }
    }
    public void close()throws IOException{server.close();}
}
