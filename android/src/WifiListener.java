package home.zhuzhik.community;
import android.net.Network;
import android.system.*;
import java.io.*;
import java.net.*;
import static android.system.OsConstants.*;

// Bind only the listening socket. Never change the network for the rest of the process.
final class WifiListener implements Share.Listener {
    private final FileDescriptor fd;
    private final int port;
    private volatile boolean closed;
    WifiListener(Network wifi,InetAddress addr,int preferred)throws IOException{
        FileDescriptor socket=null;
        try{
            socket=Os.socket(AF_INET,SOCK_STREAM,0);
            if(wifi!=null)wifi.bindSocket(socket);
            if(preferred!=0)Os.setsockoptInt(socket,SOL_SOCKET,SO_REUSEADDR,1);
            try{Os.bind(socket,addr,preferred);}
            catch(ErrnoException e){
                if(preferred==0||e.errno!=EADDRINUSE)throw e;
                Os.bind(socket,addr,0);
            }
            Os.listen(socket,4);
            port=((InetSocketAddress)Os.getsockname(socket)).getPort();
            fd=socket;socket=null;
        }catch(ErrnoException e){throw new IOException(e);}
        finally{drop(socket);}
    }
    public int port(){return port;}
    public Share.Peer accept()throws IOException{
        FileDescriptor peer=null;
        try{
            peer=Os.accept(fd,null);
            Os.setsockoptTimeval(peer,SOL_SOCKET,SO_RCVTIMEO,StructTimeval.fromMillis(4000));
            Os.setsockoptTimeval(peer,SOL_SOCKET,SO_SNDTIMEO,StructTimeval.fromMillis(12000));
            InetAddress ip=((InetSocketAddress)Os.getpeername(peer)).getAddress();
            FileDescriptor handle=peer;
            Share.Peer conn=new Share.Peer(ip,new FileInputStream(handle),new FileOutputStream(handle),()->drop(handle));
            peer=null;return conn;
        }catch(ErrnoException e){throw new IOException(e);}
        finally{drop(peer);}
    }
    private static void drop(FileDescriptor f){
        if(f==null||!f.valid())return;
        try{Os.shutdown(f,SHUT_RDWR);}catch(ErrnoException ignored){}
        try{Os.close(f);}catch(ErrnoException ignored){}
    }
    public synchronized void close(){if(!closed){closed=true;drop(fd);}}
}
