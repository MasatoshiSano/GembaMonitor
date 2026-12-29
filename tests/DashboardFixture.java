package jp.skydive.signaltower;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

public final class DashboardFixture {
    public static void main(String[] args)throws Exception{
        DashboardPage.DateWindow day=DashboardPage.DateWindow.parse("2026-12-25","2026-12-25");
        long now=day.end+60*60000L;
        List<DashboardPage.Equipment> machines=Arrays.asList(
            new DashboardPage.Equipment("A","プレス機",new String[]{"赤","黄","緑"},21,now-60000,true,Arrays.asList(new DashboardPage.Change(now-60000,21),new DashboardPage.Change(day.start+60000,9),new DashboardPage.Change(day.start-60000,0))),
            new DashboardPage.Equipment("B","搬送ライン",new String[]{"青","白","青"},17,now-2*60000,true,Arrays.asList(new DashboardPage.Change(now-2*60000,17),new DashboardPage.Change(day.start+2*60000,4),new DashboardPage.Change(day.start-60000,0))),
            new DashboardPage.Equipment("C","包装機",new String[]{"赤","黄","緑","青","白"},177,now-3*60000,true,Arrays.asList(new DashboardPage.Change(now-3*60000,177),new DashboardPage.Change(day.start+3*60000,91),new DashboardPage.Change(day.start-60000,0))));
        List<DashboardPage.PeopleArea> people=Arrays.asList(
            new DashboardPage.PeopleArea("zone-a","プレス機前",2,now-60000,Arrays.asList(new DashboardPage.Change(now-60000,2),new DashboardPage.Change(now-70000,1),new DashboardPage.Change(now-80000,0),new DashboardPage.Change(day.start+4*60000,0),new DashboardPage.Change(day.start+2*60000,2),new DashboardPage.Change(day.start-60000,1)),"A"),
            new DashboardPage.PeopleArea("zone-b","プレス機の作業範囲",0,now-2*60000,Arrays.asList(new DashboardPage.Change(now-2*60000,0),new DashboardPage.Change(day.start+3*60000,1),new DashboardPage.Change(day.start-60000,3)),"A"));
        HttpServer server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/",exchange->{
            String target=exchange.getRequestURI().toString();DashboardPage.DateWindow dates=DashboardPage.DateWindow.fromTarget(target);
            String range=target.startsWith("/?range=")?target.substring(8):"15m";
            byte[] result=DashboardPage.render(machines,people,now,!target.equals("/embedded"),range,dates).getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type","text/html; charset=utf-8");exchange.sendResponseHeaders(200,result.length);exchange.getResponseBody().write(result);exchange.close();
        });
        server.start();System.out.println(server.getAddress().getPort());System.out.flush();
    }
}
