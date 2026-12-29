package jp.skydive.signaltower;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

public final class DashboardAcceptance {
    private static final long NOW = 1798290000000L;
    private static final long MINUTE = 60000L;

    private static void check(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
    }

    private static int count(String text, String needle) {
        int total = 0;
        for (int index = 0; (index = text.indexOf(needle, index)) >= 0; index += needle.length()) total++;
        return total;
    }

    public static void main(String[] args) throws Exception {
        DashboardPage.Equipment a = new DashboardPage.Equipment("A", "Press <1>", new String[]{"赤","黄","緑"}, 21, NOW - MINUTE, true,
            Arrays.asList(new DashboardPage.Change(NOW - MINUTE, 21), new DashboardPage.Change(NOW - 20 * MINUTE, 0)));
        DashboardPage.Equipment b = new DashboardPage.Equipment("B", "B", new String[]{"青","白","青"}, 17, NOW - 2 * MINUTE, true,
            Arrays.asList(new DashboardPage.Change(NOW - 2 * MINUTE, 17), new DashboardPage.Change(NOW - 5 * MINUTE, 0)));
        DashboardPage.Equipment c = new DashboardPage.Equipment("C", "C", new String[]{"赤","黄","緑","青","白"}, -1, 0, false,
            Collections.emptyList());
        List<DashboardPage.Equipment> machines = Arrays.asList(a,b,c);
        String html = DashboardPage.render(machines, NOW, true, "15m");
        check(count(html,"class='card'") == 3,"three current-state cards");
        check(count(html,"class='timeline'") == 3,"three independent timelines");
        check(count(html,"class='bar'") == 11,"three, three and five lanes");
        check(count(html,"id='history-") == 3,"three separate histories");
        check(html.contains("Press &lt;1&gt;") && !html.contains("Press <1>"),"equipment name escaped");
        check(html.contains("1段 青") && html.contains("3段 青"),"repeated blue position labels");
        check(html.contains("白点滅") && html.contains("青点滅"),"history contains individual state labels");
        check(html.contains("状態確定 <strong>2 / 3</strong> 台"),"confirmed vs not ready count");
        check(html.contains("repeating-linear-gradient(135deg,"),"blink style");
        check(html.contains("id='live-content'") && html.contains("window.scrollTo") && !html.contains("document.write"),"refresh preserves viewport and disclosure state");
        check(html.contains("new Set(Array.from(document.querySelectorAll('details[open]')"),"expanded histories maintained");
        check(html.contains("data-range='15m' aria-pressed='true'"),"default range selected");
        check(html.contains("flex-grow:840000;"),"previous OFF state clipped to shared 15 minute window");
        check(html.contains("未記録"),"unrecorded time remains distinguishable");
        String longer = DashboardPage.render(machines,NOW,true,"1h");
        check(longer.contains("data-range='1h' aria-pressed='true'"),"range selection");
        check(longer.contains("flex-grow:2400000;"),"longer range shows unrecorded gap");
        check(DashboardPage.render(machines,NOW,false,"15m").contains("id='history-A'"),"embedded history still rendered");
        check(!DashboardPage.render(machines,NOW,false,"15m").contains("<script>"),"native static history requires no JavaScript");
        check(DashboardPage.render(Collections.emptyList(),NOW,true,"15m").contains("登録設備がありません"),"empty state");
        DashboardPage.Equipment partial=new DashboardPage.Equipment("partial","Partial",new String[]{"赤","黄"},-1,0,true,Collections.emptyList(),new int[]{2,-1});
        String partialPage=DashboardPage.render(Collections.singletonList(partial),NOW,true,"15m");
        check(partialPage.contains("<small>1段 赤</small><strong>点滅</strong>")&&partialPage.contains("<small>2段 黄</small><strong>判定待ち</strong>"),"confirmed lamp remains visible despite another unknown lamp");
        check("15m".equals(DashboardPage.normalizeRange("bad")),"invalid range fallback");
        DashboardPage.DateWindow day=DashboardPage.DateWindow.parse("2026-12-25","2026-12-25");
        check(day!=null&&day.end>day.start,"valid inclusive calendar date");
        check(DashboardPage.DateWindow.parse("2026-02-30","2026-03-01")==null,"reject invalid calendar dates");
        check(DashboardPage.DateWindow.parse("2026-12-26","2026-12-25")==null,"reject reversed dates");
        check(DashboardPage.DateWindow.fromTarget("/?from=2026-12-25&to=2026-12-25")!=null,"HTTP calendar query accepted");
        check(DashboardPage.DateWindow.fromTarget("/?from=2026-12-25&to=2026-12-25&other=x")==null,"unexpected query parameters rejected");
        DashboardPage.Equipment dated=new DashboardPage.Equipment("dated","Date test",new String[]{"青"},1,day.end+MINUTE,true,
            Arrays.asList(new DashboardPage.Change(day.end+MINUTE,1),new DashboardPage.Change(day.start+MINUTE,2),new DashboardPage.Change(day.start-MINUTE,0)));
        String calendar=DashboardPage.render(Collections.singletonList(dated),day.end+2*MINUTE,true,"15m",day);
        check(calendar.contains("type='date' name='from' required value='2026-12-25'")&&calendar.contains("type='date' name='to'"),"calendar input controls");
        check(calendar.contains("data-query='from=2026-12-25&amp;to=2026-12-25'"),"filter is carried through refresh");
        check(calendar.contains("1件（指定期間）")&&calendar.contains("<td>"+Detector.label(2,new String[]{"青"})+"</td>"),"only changes from selected dates shown");
        check(calendar.contains("flex-grow:60000;"),"preceding state crosses the start boundary");
        check(!calendar.contains("<td>"+DashboardPage.date(day.start-MINUTE)+"</td>"),"preceding state excluded from change table");
        check(!calendar.contains("<td>"+DashboardPage.date(day.end+MINUTE)+"</td>"),"following day excluded from change table");
        check(DashboardPage.render(Collections.singletonList(dated),day.start+2*MINUTE,true,"15m",day).contains("未記録"),"future portion of today stays unrecorded");
        DashboardPage.PeopleArea peopleA=new DashboardPage.PeopleArea("zone-a","作業エリア <A>",2,NOW-2*MINUTE,
            Arrays.asList(new DashboardPage.Change(NOW-2*MINUTE,2),new DashboardPage.Change(NOW-4*MINUTE,1),new DashboardPage.Change(NOW-7*MINUTE,0),new DashboardPage.Change(NOW-20*MINUTE,-1)));
        DashboardPage.PeopleArea peopleB=new DashboardPage.PeopleArea("zone-b","作業エリア B",0,NOW-MINUTE,
            Arrays.asList(new DashboardPage.Change(NOW-MINUTE,0),new DashboardPage.Change(NOW-3*MINUTE,3)));
        String combined=DashboardPage.render(machines,Arrays.asList(peopleA,peopleB),NOW,true,"15m",null);
        check(count(combined,"class='timeline'")==5&&count(combined,"data-people-id=")==2,"three signal towers and two occupancy tracks share timeline");
        check(count(combined,"aria-label='全設備共通の時間軸'")==5,"every track shares identical axis");
        check(combined.contains("作業エリア &lt;A&gt;")&&combined.contains("id='people-history-zone-a'")&&combined.contains("id='people-history-zone-b'"),"independent escaped area names and histories");
        check(combined.contains("<td>2人</td><td>2分0秒</td>")&&combined.contains("<td>0人</td><td>3分0秒</td>"),"start/end and accurate occupancy durations");
        check(combined.contains("popovertarget='people-detail-zone-a-3'")&&combined.contains("継続時間：2分0秒"),"occupancy segment exposes a tap-accessible detail with duration");
        String nativePeople=DashboardPage.render(machines,Arrays.asList(peopleA,peopleB),NOW,false,"15m",null);
        check(nativePeople.contains("popovertargetaction='hide'")&&nativePeople.contains("touchend"),"native history supports accurate touch targeting and closing details");
        check(combined.contains("<td>中断・判定待ち</td>")&&combined.contains("<td>3人</td>"),"unknown distinct from zero and 3 people");
        DashboardPage.PeopleArea pairedA=new DashboardPage.PeopleArea(peopleA.id,peopleA.name,peopleA.current,peopleA.currentSince,peopleA.newestFirst,"A");
        DashboardPage.PeopleArea pairedB=new DashboardPage.PeopleArea(peopleB.id,peopleB.name,peopleB.current,peopleB.currentSince,peopleB.newestFirst,"A");
        DashboardPage.PeopleArea orphan=new DashboardPage.PeopleArea("orphan","未登録設備の人数",-1,0,Collections.emptyList(),"removed-machine");
        String grouped=DashboardPage.render(machines,Arrays.asList(pairedA,pairedB,orphan),NOW,true,"15m",null);
        String group=grouped.substring(grouped.indexOf("data-equipment-id='A'"),grouped.indexOf("data-equipment-id='B'"));
        check(group.contains("data-people-id='zone-a'")&&group.contains("data-people-id='zone-b'")&&group.contains("id='people-history-zone-a'")&&group.contains("id='people-history-zone-b'"),"two people areas and histories belong to the selected equipment");
        check(count(group,"aria-label='全設備共通の時間軸'")==1&&count(group,"class='bar people-bar'")==2&&count(grouped,"data-people-id=")==3,"combined lanes share a single ruler and no duplicate zone");
        check(grouped.contains("単独の人数エリア")&&grouped.contains("data-people-id='orphan'"),"removed or unlinked machine preserves standalone people area");
        String currentGroup=grouped.substring(grouped.indexOf("data-current-equipment='A'"),grouped.indexOf("data-current-equipment='B'"));
        check(count(currentGroup,"class='tower-row'")==3&&count(currentGroup,"class='person-mark'")==2&&currentGroup.contains("empty-frame")&&currentGroup.contains("data-zone-current='zone-b'"),"current card renders vertical tower, two people icons and empty area");
        check(count(grouped,"class='tower-row'")==11&&grouped.contains("tower-lens blink")&&grouped.contains("unknown-frame"),"tower order, blink and unavailable occupancy visuals");
        DashboardPage.PeopleArea dateZone=new DashboardPage.PeopleArea("date-zone","人数期間",3,day.start+MINUTE,
            Arrays.asList(new DashboardPage.Change(day.start+MINUTE,3),new DashboardPage.Change(day.start-MINUTE,1)));
        String filtered=DashboardPage.render(Collections.emptyList(),Collections.singletonList(dateZone),day.start+3*MINUTE,true,"15m",day);
        check(filtered.contains("<td>"+DashboardPage.date(day.start)+"</td><td>"+DashboardPage.date(day.start+MINUTE)+"</td><td>1人</td><td>1分0秒</td>"),"occupancy before date range carried to left boundary");
        check(filtered.contains("<td>3人</td><td>2分0秒</td>")&&filtered.contains("未記録"),"current count stops at observed time and future is unrecorded");
        if(args.length>0){
            DashboardPage.Equipment press=new DashboardPage.Equipment("press-1","プレス1号機",new String[]{"赤","黄","緑"},21,NOW-2*MINUTE,true,
                Arrays.asList(new DashboardPage.Change(NOW-2*MINUTE,21),new DashboardPage.Change(NOW-7*MINUTE,9),new DashboardPage.Change(NOW-15*MINUTE,0)));
            DashboardPage.Equipment line=new DashboardPage.Equipment("line-2","搬送ライン2号",new String[]{"青","白","青"},17,NOW-MINUTE,true,
                Arrays.asList(new DashboardPage.Change(NOW-MINUTE,17),new DashboardPage.Change(NOW-9*MINUTE,4),new DashboardPage.Change(NOW-15*MINUTE,0)));
            DashboardPage.Equipment packing=new DashboardPage.Equipment("packing-3","包装3号機",new String[]{"赤","黄","緑","青","白"},177,NOW-3*MINUTE,true,
                Arrays.asList(new DashboardPage.Change(NOW-3*MINUTE,177),new DashboardPage.Change(NOW-11*MINUTE,91),new DashboardPage.Change(NOW-15*MINUTE,0)));
            DashboardPage.PeopleArea pressPeople=new DashboardPage.PeopleArea(peopleA.id,"プレス機前",peopleA.current,peopleA.currentSince,peopleA.newestFirst,press.id);
            DashboardPage.PeopleArea packPeople=new DashboardPage.PeopleArea(peopleB.id,"包装エリア",peopleB.current,peopleB.currentSince,peopleB.newestFirst,packing.id);
            Files.write(Paths.get(args[0]),DashboardPage.render(Arrays.asList(press,line,packing),Arrays.asList(pressPeople,packPeople),NOW,false,"15m",null).getBytes(StandardCharsets.UTF_8));
        }
        System.out.println("PASS: dashboard cards, 11 aligned timeline lanes, histories, calendar range, date boundaries, refresh preservation, empty and escaped content");
    }
}
