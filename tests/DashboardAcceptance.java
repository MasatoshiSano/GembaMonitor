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
        check("15m".equals(DashboardPage.normalizeRange("bad")),"invalid range fallback");
        if(args.length>0){
            DashboardPage.Equipment press=new DashboardPage.Equipment("press-1","プレス1号機",new String[]{"赤","黄","緑"},21,NOW-2*MINUTE,true,
                Arrays.asList(new DashboardPage.Change(NOW-2*MINUTE,21),new DashboardPage.Change(NOW-7*MINUTE,9),new DashboardPage.Change(NOW-15*MINUTE,0)));
            DashboardPage.Equipment line=new DashboardPage.Equipment("line-2","搬送ライン2号",new String[]{"青","白","青"},17,NOW-MINUTE,true,
                Arrays.asList(new DashboardPage.Change(NOW-MINUTE,17),new DashboardPage.Change(NOW-9*MINUTE,4),new DashboardPage.Change(NOW-15*MINUTE,0)));
            DashboardPage.Equipment packing=new DashboardPage.Equipment("packing-3","包装3号機",new String[]{"赤","黄","緑","青","白"},177,NOW-3*MINUTE,true,
                Arrays.asList(new DashboardPage.Change(NOW-3*MINUTE,177),new DashboardPage.Change(NOW-11*MINUTE,91),new DashboardPage.Change(NOW-15*MINUTE,0)));
            Files.write(Paths.get(args[0]),DashboardPage.render(Arrays.asList(press,line,packing),NOW,false,"15m").getBytes(StandardCharsets.UTF_8));
        }
        System.out.println("PASS: dashboard equipment cards, 11 aligned timeline lanes, histories, range clipping, refresh preservation, empty and escaped content");
    }
}
