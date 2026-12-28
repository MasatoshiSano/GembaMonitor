package jp.skydive.signaltower;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.LinkProperties;
import android.net.LinkAddress;
import java.net.*;
import java.io.*;
import java.util.*;
import java.nio.charset.StandardCharsets;

final class BrowserServer {
    static final int PORT=8080;
    private final Store store;
    private final Context context;
    private volatile ServerSocket socket;
    private volatile boolean running;
    BrowserServer(Context context,Store store){this.context=context;this.store=store;}
    String address(){InetAddress ip=wifiAddress();return ip==null?"Wi-Fi 未接続": "http://"+ip.getHostAddress()+":"+PORT+"/";}
    private InetAddress wifiAddress(){
        ConnectivityManager manager=(ConnectivityManager)context.getSystemService(Context.CONNECTIVITY_SERVICE);
        for(Network network:manager.getAllNetworks()){
            NetworkCapabilities caps=manager.getNetworkCapabilities(network);if(caps==null||!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI))continue;
            LinkProperties props=manager.getLinkProperties(network);if(props!=null)for(LinkAddress address:props.getLinkAddresses())if(address.getAddress() instanceof Inet4Address)return address.getAddress();
        }return null;
    }
    void start(){running=true;new Thread(()->{
        while(running){
            InetAddress ip=wifiAddress();
            if(ip==null){try{Thread.sleep(1000);}catch(InterruptedException ignored){}continue;}
            try(ServerSocket listener=new ServerSocket()){
                socket=listener;listener.setReuseAddress(true);listener.bind(new InetSocketAddress(ip,PORT));listener.setSoTimeout(1000);
                while(running&&ip.equals(wifiAddress())){try(Socket client=listener.accept()){client.setSoTimeout(1500);serve(client);}catch(SocketTimeoutException ignored){}}
            }catch(IOException ex){try{Thread.sleep(1000);}catch(InterruptedException ignored){}}
        }
    },"signals-browser").start();}
    void close(){running=false;if(socket!=null)try{socket.close();}catch(IOException ignored){}}
    private void serve(Socket client)throws IOException{
        BufferedReader br=new BufferedReader(new InputStreamReader(client.getInputStream(),StandardCharsets.US_ASCII));String request=br.readLine();if(request==null)return;
        String[] pieces=request.split(" ");boolean get=pieces.length==3&&pieces[0].equals("GET");
        String target=get?pieces[1]:"";
        DashboardPage.DateWindow dates=DashboardPage.DateWindow.fromTarget(target);
        boolean ok=target.equals("/")||target.matches("/\\?range=(15m|1h|8h|24h|all)")||dates!=null;
        String range=target.startsWith("/?range=")?target.substring(8):"15m";
        String html=ok?html(store,true,range,dates):"Not found";byte[] body=html.getBytes(StandardCharsets.UTF_8);
        OutputStream out=client.getOutputStream();out.write(((ok?"HTTP/1.1 200 OK":"HTTP/1.1 404 Not Found")+"\r\nContent-Type: text/html; charset=utf-8\r\nCache-Control: no-store\r\nContent-Length: "+body.length+"\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));out.write(body);out.flush();
    }
    static String date(long value){return DashboardPage.date(value);}
    static String html(Store store,boolean remote){return html(store,remote,"15m",null);}
    static String html(Store store,boolean remote,String range,DashboardPage.DateWindow dates){
        return html(store,remote,range,dates,null);
    }
    static String html(Store store,boolean remote,String range,DashboardPage.DateWindow dates,String machineId){
        ArrayList<DashboardPage.Equipment> equipment=new ArrayList<>();
        ArrayList<DashboardPage.PeopleArea> people=new ArrayList<>();
        synchronized(store){
            for(Store.Machine m:store.machines){
                if(machineId!=null&&!machineId.equals(m.id))continue;
                boolean ready=!m.area.isEmpty();
                for(int i=0;i<m.lampCount();i++){
                    ready &= !m.lamps[i].isEmpty()&&m.area.contains(m.lamps[i])&&!m.off[i].isEmpty()&&!m.on[i].isEmpty();
                }
                ArrayList<DashboardPage.Change> changes=new ArrayList<>();
                List<Store.Entry> entries=dates==null?store.history(m.id,250):store.historyBetween(m.id,dates.start,dates.end);
                for(Store.Entry e:entries)changes.add(new DashboardPage.Change(e.time,e.state));
                equipment.add(new DashboardPage.Equipment(m.id,m.name,m.colors,m.current,m.currentSince,ready,changes,m.latestLamps));
            }
            for(Store.PeopleZone zone:store.peopleZones){
                if(machineId!=null&&!machineId.equals(zone.machineId))continue;
                ArrayList<DashboardPage.Change> changes=new ArrayList<>();
                List<Store.Entry> entries=dates==null?store.history(zone.id,250):store.historyBetween(zone.id,dates.start,dates.end);
                for(Store.Entry entry:entries)changes.add(new DashboardPage.Change(entry.time,entry.state));
                people.add(new DashboardPage.PeopleArea(zone.id,zone.name,zone.current,zone.currentSince,changes,zone.machineId));
            }
        }
        return DashboardPage.render(equipment,people,System.currentTimeMillis(),remote,range,dates);
    }
}
