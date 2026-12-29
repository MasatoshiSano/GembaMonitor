package jp.skydive.signaltower;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Calendar;
import java.text.ParseException;

/** Renders the same equipment history for the LAN dashboard and the in-app history view. */
final class DashboardPage {
    private static final long MINUTE = 60000L;
    private static final String[] RANGE_KEYS = {"15m", "1h", "8h", "24h", "all"};
    private static final String[] RANGE_LABELS = {"15分", "1時間", "8時間", "24時間", "直近250件"};
    private static final long[] RANGE_LENGTHS = {15 * MINUTE, 60 * MINUTE, 8 * 60 * MINUTE, 24 * 60 * MINUTE, 0};

    static final class DateWindow {
        final String from,to;
        final long start,end;
        private DateWindow(String from,String to,long start,long end){this.from=from;this.to=to;this.start=start;this.end=end;}
        static DateWindow fromTarget(String target){
            if(target==null||!target.matches("/\\?from=[0-9]{4}-[0-9]{2}-[0-9]{2}&to=[0-9]{4}-[0-9]{2}-[0-9]{2}"))return null;
            String[] parts=target.substring(7).split("&to=");return parse(parts[0],parts[1]);
        }
        static DateWindow parse(String from,String to){
            if(from==null||to==null||!from.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")||!to.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}"))return null;
            SimpleDateFormat format=new SimpleDateFormat("yyyy-MM-dd",Locale.JAPAN);format.setLenient(false);
            try{
                Date first=format.parse(from),last=format.parse(to);if(last.before(first))return null;
                Calendar calendar=Calendar.getInstance();calendar.setTime(last);calendar.add(Calendar.DAY_OF_MONTH,1);
                return new DateWindow(from,to,first.getTime(),calendar.getTimeInMillis());
            }catch(ParseException ex){return null;}
        }
    }

    static final class Change {
        final long time;
        final int state;

        Change(long time, int state) { this.time = time; this.state = state; }
    }

    static final class PeopleArea {
        final String id,name,machineId;
        final int current;
        final long currentSince;
        final List<Change> newestFirst;
        PeopleArea(String id,String name,int current,long currentSince,List<Change> newestFirst){
            this(id,name,current,currentSince,newestFirst,"");
        }
        PeopleArea(String id,String name,int current,long currentSince,List<Change> newestFirst,String machineId){
            this.id=id;this.name=name;this.current=current;this.currentSince=currentSince;this.newestFirst=new ArrayList<>(newestFirst);this.machineId=machineId;
        }
    }

    static final class Equipment {
        final String id, name;
        final String[] colors;
        final int current;
        final int[] lamps;
        final long currentSince;
        final boolean ready;
        final List<Change> newestFirst;

        Equipment(String id, String name, String[] colors, int current, long currentSince,
                  boolean ready, List<Change> newestFirst) {
            this(id,name,colors,current,currentSince,ready,newestFirst,null);
        }
        Equipment(String id,String name,String[] colors,int current,long currentSince,boolean ready,List<Change> newestFirst,int[] partial){
            this.id = id;
            this.name = name;
            this.colors = colors.clone();
            this.current = current;
            this.lamps=new int[colors.length];for(int i=0;i<colors.length;i++)this.lamps[i]=partial==null?Detector.lamp(current,i,colors.length):partial[i];
            this.currentSince = currentSince;
            this.ready = ready;
            this.newestFirst = new ArrayList<>(newestFirst);
        }
    }

    private static final String STYLE =
        "*{box-sizing:border-box} :root{color-scheme:light;--ink:#142d41;--muted:#53687a;--line:#dce5ec;--blue:#067a77;--light:#f3f7fa}" +
        "body{margin:0;background:var(--light);color:var(--ink);font:15px/1.55 system-ui,-apple-system,'Yu Gothic UI',Meiryo,sans-serif}" +
        "header{background:#102a3a;color:#fff;padding:18px 24px;position:sticky;top:0;z-index:3;box-shadow:0 2px 8px #142d4120}" +
        ".top{max-width:1380px;margin:auto;display:flex;align-items:center;justify-content:space-between;gap:14px;flex-wrap:wrap}" +
        ".brand{display:flex;align-items:center;gap:12px}.brand h1{font-size:20px;margin:0;letter-spacing:.02em}.brandmark{display:grid;gap:3px;padding:5px 6px;border:1px solid #ffffff55;border-radius:7px}.brandmark i{height:6px;width:15px;border-radius:2px}.brandmark i:nth-child(1){background:#e85b62}.brandmark i:nth-child(2){background:#f2c34c}.brandmark i:nth-child(3){background:#36b8b1}" +
        ".connection{display:flex;align-items:center;gap:10px;font-size:13px;color:#d6e7ef;flex-wrap:wrap}.connection b{border:1px solid #60cdb1;color:#c2f5e7;padding:4px 9px;border-radius:16px}.connection b.offline{border-color:#ffb4b0;color:#ffd3d0}" +
        "main{max-width:1380px;margin:auto;padding:24px 24px 44px}.section-head{display:flex;align-items:flex-end;justify-content:space-between;gap:12px;margin:0 0 12px;flex-wrap:wrap}" +
        "h2{font-size:20px;margin:0;letter-spacing:.01em}.section-head p,.caption{color:var(--muted);font-size:13px;margin:3px 0 0}.summary{font-size:13px;color:var(--muted);font-variant-numeric:tabular-nums}.summary strong{font-size:18px;color:var(--ink)}" +
        ".equipment-grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(min(100%,285px),1fr));gap:14px;margin-bottom:30px}" +
        ".card{background:white;border:1px solid var(--line);border-radius:13px;box-shadow:0 1px 2px #142d4108;padding:16px;min-width:0}" +
        ".card-title{display:flex;align-items:flex-start;justify-content:space-between;gap:8px;margin-bottom:12px}.card-title h3{margin:0;font-size:17px;overflow-wrap:anywhere}.badge{font-size:12px;font-weight:650;border-radius:16px;background:#e8eef3;color:#53687a;padding:3px 9px;white-space:nowrap}.badge.active{background:#dcf4ef;color:#075c53}" +
        ".lamps{display:grid;grid-template-columns:repeat(auto-fit,minmax(64px,1fr));gap:7px}.lamp{border:1px solid #e0e7ed;background:#f8fafb;padding:8px 4px 7px;border-radius:9px;text-align:center;min-width:0}.lamp small{font-size:11px;color:var(--muted);display:block}.lamp strong{font-size:13px;display:block}.dot{display:block;width:22px;height:22px;border-radius:50%;margin:0 auto 5px;border:1px solid #a4b2bd;background:#e8edf2}.dot.on{background:var(--lamp);border-color:#53687a44}.dot.off{background:#e6ebef;border:2px solid var(--lamp)}.dot.blink{background:repeating-linear-gradient(135deg,var(--lamp) 0 5px,#fff 5px 8px);border-color:#607080}.dot.white.blink{background:repeating-linear-gradient(135deg,#fff 0 5px,#64748b 5px 8px)}.dot.none{background:#d9e0e6;border:1px dashed #82909e}" +
        ".changed{color:var(--muted);font-size:12px;margin:10px 0 0;overflow-wrap:anywhere}.range-picker{display:flex;align-items:center;gap:4px;flex-wrap:wrap;padding:4px;border-radius:9px;background:#e3ebf1}.range-picker button{font:inherit;font-size:13px;font-weight:650;color:#345166;background:transparent;border:0;border-radius:6px;padding:7px 11px;cursor:pointer;white-space:nowrap}.range-picker button[aria-pressed=true]{background:white;color:#0a6463;box-shadow:0 1px 3px #142d4130}.range-picker button:focus-visible,summary:focus-visible{outline:2px solid #087b72;outline-offset:2px}" +
        ".date-picker{display:flex;align-items:flex-end;flex-wrap:wrap;gap:10px;padding:12px 14px;margin:0 0 20px;background:#fff;border:1px solid var(--line);border-radius:12px}.date-picker label{font-size:12px;color:var(--muted);font-weight:650;display:flex;flex-direction:column;gap:4px}.date-picker input{min-height:40px;border:1px solid #b7c7d4;border-radius:7px;padding:6px 10px;font:inherit;color:var(--ink);background:white}.date-picker button{min-height:40px;border:0;background:#087b72;color:white;padding:6px 17px;font:inherit;font-weight:650;border-radius:7px;cursor:pointer}.date-picker small{font-size:12px;color:var(--muted);align-self:center}" +
        ".timeline-stack{display:grid;gap:14px}.timeline{background:#fff;border:1px solid var(--line);border-radius:13px;padding:16px;min-width:0}.timeline h3{font-size:17px;margin:0 0 10px;overflow-wrap:anywhere}.track{display:grid;grid-template-columns:88px minmax(0,1fr);gap:9px;align-items:center;margin:9px 0}.lane-label{font-size:13px;font-weight:650;white-space:nowrap}.bar{display:flex;min-width:0;height:20px;border-radius:5px;overflow:hidden;background:#e5ebf0;box-shadow:0 0 0 1px #d5dfe6}.seg{flex-basis:0;min-width:0;height:100%;border-right:1px solid #ffffff22}.axis{margin:4px 0 9px 97px;display:flex;justify-content:space-between;color:var(--muted);font-size:11px;font-variant-numeric:tabular-nums}.axis span{white-space:nowrap}.axis span:nth-child(2),.axis span:nth-child(4){opacity:.8}" +
        ".legend{display:flex;flex-wrap:wrap;gap:13px;margin:9px 0 16px;color:var(--muted);font-size:12px}.legend span{display:flex;align-items:center;gap:5px}.swatch{display:inline-block;width:18px;height:11px;border-radius:2px;border:1px solid #bbc8d2}.none{background:#e2e8ed}.off{background:#98a5b3}.on{background:#0d8f80}.blink{background:repeating-linear-gradient(135deg,#0d8f80 0 4px,#fff 4px 7px)}.paused{background:#273b4c}" +
        "details{border-top:1px solid var(--line);margin-top:11px;padding-top:4px}summary{font-weight:650;color:#285467;cursor:pointer;padding:10px 0;list-style:none;display:flex;justify-content:space-between;gap:8px}summary::-webkit-details-marker{display:none}summary::after{content:'＋';color:#087b72}details[open] summary::after{content:'−'}.table-wrap{overflow:auto;max-width:100%}table{width:100%;border-collapse:collapse;font-size:13px}th{color:var(--muted);font-weight:650;background:#f4f7f9;text-align:left}th,td{padding:9px 10px;border-bottom:1px solid #e5ebf0;vertical-align:top}td:first-child{white-space:nowrap;font-variant-numeric:tabular-nums;color:#53687a}td:last-child{overflow-wrap:anywhere}.empty{padding:26px;text-align:center;background:white;color:var(--muted);border:1px dashed #b7c7d4;border-radius:13px}.empty p{margin:4px 0}" +
        "@media(max-width:620px){header{padding:12px 14px}.brand h1{font-size:18px}main{padding:16px 12px 30px}.section-head{align-items:flex-start}.equipment-grid{gap:10px;margin-bottom:22px}.card,.timeline{padding:12px}.track{grid-template-columns:66px minmax(0,1fr);gap:6px}.axis{margin-left:72px;font-size:10px}.axis span:nth-child(2),.axis span:nth-child(4){display:none}th,td{padding:7px 6px}td:first-child{white-space:normal;min-width:90px}}";

    private static final String REFRESH =
        "<script>(function(){let query=document.body.dataset.query,busy=false;const controls=document.querySelectorAll('button[data-range]'),form=document.getElementById('calendar-filter'),from=form.elements.from,to=form.elements.to;" +
        "function select(key){query='range='+key;controls.forEach(b=>b.setAttribute('aria-pressed',b.dataset.range===key));history.replaceState(null,'','/?'+query);refresh();}" +
        "controls.forEach(b=>b.addEventListener('click',()=>select(b.dataset.range)));" +
        "from.addEventListener('change',()=>to.setCustomValidity(''));to.addEventListener('change',()=>to.setCustomValidity(''));form.addEventListener('submit',e=>{e.preventDefault();if(from.value>to.value){to.setCustomValidity('終了日は開始日以降にしてください');to.reportValidity();return;}query='from='+encodeURIComponent(from.value)+'&to='+encodeURIComponent(to.value);controls.forEach(b=>b.setAttribute('aria-pressed','false'));history.replaceState(null,'','/?'+query);refresh();});" +
        "async function refresh(){if(busy||document.querySelector('.people-detail:popover-open'))return;busy=true;const requested=query;try{const r=await fetch('/?'+requested,{cache:'no-store'});if(!r.ok)throw Error();" +
        "const incoming=new DOMParser().parseFromString(await r.text(),'text/html');const replacement=incoming.getElementById('live-content');if(!replacement)throw Error();if(requested!==query||document.querySelector('.people-detail:popover-open'))return;" +
        "const open=new Set(Array.from(document.querySelectorAll('details[open]'),d=>d.id));const y=window.scrollY;document.getElementById('live-content').innerHTML=replacement.innerHTML;" +
        "document.querySelectorAll('details').forEach(d=>d.open=open.has(d.id));document.getElementById('updated').textContent=incoming.getElementById('updated').textContent;" +
        "const badge=document.getElementById('connection');badge.textContent='接続中';badge.classList.remove('offline');window.scrollTo(0,y);" +
        "}catch(e){const badge=document.getElementById('connection');badge.textContent='切断・前回の記録を表示';badge.classList.add('offline');}finally{busy=false;if(requested!==query)refresh();}}" +
        "setInterval(refresh,3000);})();</script>";

    // Touch targeting can snap to a wider neighbouring button. Use the actual tap coordinate.
    private static final String PEOPLE_TOUCH =
        "<script>(function(){let start=null;document.addEventListener('touchstart',e=>{const bar=e.target.closest('.people-bar');" +
        "start=bar&&e.touches.length===1?{bar,x:e.touches[0].clientX,y:e.touches[0].clientY}:null;},{passive:true});" +
        "document.addEventListener('touchcancel',()=>{start=null;});document.addEventListener('touchend',e=>{const tap=start;start=null;" +
        "if(!tap||e.changedTouches.length!==1)return;const t=e.changedTouches[0];if(Math.hypot(t.clientX-tap.x,t.clientY-tap.y)>8)return;" +
        "const button=Array.from(tap.bar.querySelectorAll('button.seg')).find(b=>{const r=b.getBoundingClientRect();" +
        "return t.clientX>=r.left&&t.clientX<r.right&&t.clientY>=r.top&&t.clientY<r.bottom;});" +
        "if(button){e.preventDefault();const detail=document.getElementById(button.getAttribute('popovertarget'));if(detail&&!detail.matches(':popover-open'))detail.showPopover();}" +
        "},{passive:false});})();</script>";

    static String date(long value) {
        return new SimpleDateFormat("yyyy/MM/dd HH:mm:ss", Locale.JAPAN).format(new Date(value));
    }

    static String normalizeRange(String value) {
        for (String key : RANGE_KEYS) if (key.equals(value)) return key;
        return RANGE_KEYS[0];
    }

    static String render(List<Equipment> equipment, long now, boolean remote, String requestedRange) {
        return render(equipment,now,remote,requestedRange,null);
    }
    static String render(List<Equipment> equipment, long now, boolean remote, String requestedRange, DateWindow dates) {
        return render(equipment,java.util.Collections.emptyList(),now,remote,requestedRange,dates);
    }

    static String render(List<Equipment> equipment,List<PeopleArea> people,long now,boolean remote,String requestedRange,DateWindow dates) {
        java.util.Map<String,List<PeopleArea>> linked=new java.util.LinkedHashMap<>();
        for(Equipment machine:equipment)linked.put(machine.id,new ArrayList<>());
        List<PeopleArea> unassigned=new ArrayList<>();
        for(PeopleArea zone:people){List<PeopleArea> group=linked.get(zone.machineId);if(group==null)unassigned.add(zone);else group.add(zone);}
        String range = normalizeRange(requestedRange);
        long start = dates==null?startTime(equipment,people,now,range):dates.start;
        long end=dates==null?now:dates.end;
        String today=new SimpleDateFormat("yyyy-MM-dd",Locale.JAPAN).format(new Date(now));
        StringBuilder page = new StringBuilder(32768);
        page.append("<!doctype html><html lang='ja'><head><meta charset='utf-8'><meta name='viewport' content='width=device-width,initial-scale=1'><title>現場モニター</title><style>")
            .append(STYLE).append(".people-number{font-size:31px;font-weight:750;color:#116b83;font-variant-numeric:tabular-nums;line-height:1.1;white-space:nowrap}.people-number small{font-size:13px;margin-left:3px}.people-bar .seg{display:flex;align-items:center;justify-content:center;overflow:hidden;white-space:nowrap;color:white;font-size:11px;font-weight:700}.people-bar{height:23px}.people-bar button.seg{appearance:none;border:0;padding:0;cursor:pointer;container-type:inline-size;font:inherit;font-size:11px;font-weight:700;box-shadow:inset -1px 0 #ffffff22}.people-bar button.seg:focus-visible{outline:2px solid #fff;outline-offset:-2px}.people-segment-label{display:none}@container (min-width:44px){.people-segment-label{display:block}}.people-detail{position:fixed;inset:0;margin:auto;width:min(340px,calc(100% - 24px));max-height:calc(100% - 24px);overflow:auto;border:1px solid var(--line);border-radius:12px;padding:16px;color:var(--ink);background:white;box-shadow:0 5px 30px #142d4150}.people-detail h4{margin:0 0 8px;font-size:18px;overflow-wrap:anywhere}.people-detail p{margin:4px 0;overflow-wrap:anywhere}.people-detail button{margin-top:10px;min-height:44px;width:100%;border:0;border-radius:7px;background:#087b72;color:white;font:inherit;cursor:pointer}.people-card .card-title{margin-bottom:6px}.people-zones{margin-bottom:24px}.people-periods td{font-variant-numeric:tabular-nums}.people-periods td:nth-child(2){white-space:nowrap}"+VISUAL_STYLE)
            .append("</style></head><body data-query='").append(dates==null?"range="+range:"from="+dates.from+"&amp;to="+dates.to).append("'><header><div class='top'><div class='brand'><div class='brandmark' aria-hidden='true'><i></i><i></i><i></i></div><h1>現場モニター</h1></div><div class='connection'>");
        if (remote) page.append("<b id='connection'>接続中</b>");
        page.append("<span id='updated'>最終更新 ").append(date(now)).append("</span></div></div></header><main>");
        // Range controls survive refreshes. All equipment timelines use the same window.
        if (remote) {
            page.append("<div class='section-head'><div><h2>表示期間</h2><p>全設備・人数エリアの時間軸を合わせて表示</p></div><div class='range-picker' role='group' aria-label='タイムラインの表示期間'>");
            for (int i = 0; i < RANGE_KEYS.length; i++) {
                page.append("<button type='button' data-range='").append(RANGE_KEYS[i]).append("' aria-pressed='")
                    .append(dates==null&&RANGE_KEYS[i].equals(range)).append("'>").append(RANGE_LABELS[i]).append("</button>");
            }
            page.append("</div></div><form id='calendar-filter' class='date-picker' method='get' action='/' aria-label='カレンダーで表示期間を指定'>")
                .append("<label>開始日<input type='date' name='from' required value='").append(dates==null?today:dates.from).append("'></label>")
                .append("<label>終了日<input type='date' name='to' required value='").append(dates==null?today:dates.to).append("'></label>")
                .append("<button type='submit'>この期間を表示</button><small>端末の現地時刻で、終了日も含む</small></form>");
        }
        page.append("<div id='live-content'>");
        int confirmed = 0;
        for (Equipment machine : equipment) if (machine.current >= 0) confirmed++;
        page.append("<div class='section-head'><h2>設備の現在状態</h2><span class='summary'>状態確定 <strong>").append(confirmed)
            .append(" / ").append(equipment.size()).append("</strong> 台</span></div>");
        if (equipment.isEmpty()) {
            page.append("<div class='empty'><strong>登録設備がありません</strong><p>Androidアプリで設備を追加してください。</p></div>");
        } else {
            page.append("<div class='equipment-grid'>");
            for (Equipment machine : equipment) currentCard(page, machine,linked.get(machine.id));
            page.append("</div>");
        }
        if(!unassigned.isEmpty()){
            page.append("<div class='section-head'><h2>単独の人数エリア</h2><span class='summary'>登録 <strong>").append(unassigned.size()).append("</strong> エリア</span></div><div class='equipment-grid people-zones'>");
            for(PeopleArea zone:unassigned)peopleCard(page,zone);
            page.append("</div>");
        }
        if(!equipment.isEmpty()||!people.isEmpty()){
            page.append("<div class='section-head'><div><h2>タイムライン・変化履歴</h2><p>").append(date(start)).append(" 〜 ").append(date(dates==null?end:end-1)).append("</p></div></div>")
                .append("<div class='legend'><span><i class='swatch off'></i>消灯</span><span><i class='swatch on'></i>点灯</span><span><i class='swatch blink'></i>点滅</span><span><i class='swatch paused'></i>中断・判定待ち</span><span><i class='swatch none'></i>未記録</span></div><div class='timeline-stack'>");
            for (Equipment machine : equipment) timeline(page, machine,linked.get(machine.id),start,end,Math.min(now,end),dates!=null);
            for (PeopleArea zone : unassigned) peopleTimeline(page,zone,start,end,Math.min(now,end));
            page.append("</div>");
        }
        page.append("</div></main>");
        if(!people.isEmpty())page.append(PEOPLE_TOUCH);
        if (remote) page.append(REFRESH);
        return page.append("</body></html>").toString();
    }

    private static long startTime(List<Equipment> equipment,List<PeopleArea> people,long now,String range) {
        for (int i = 0; i < RANGE_KEYS.length - 1; i++) {
            if (RANGE_KEYS[i].equals(range)) return now - RANGE_LENGTHS[i];
        }
        long start = now;
        for (Equipment machine : equipment) {
            for (Change change : machine.newestFirst) start = Math.min(start, change.time);
        }
        for(PeopleArea zone:people)for(Change change:zone.newestFirst)start=Math.min(start,change.time);
        return start == now ? now - 15 * MINUTE : Math.min(start, now - MINUTE);
    }

    private static final String VISUAL_STYLE=
        ".equipment-grid{grid-template-columns:repeat(auto-fit,minmax(min(100%,330px),1fr));align-items:start}.timeline{scroll-margin-top:82px}.timeline-link{display:inline-block;margin-top:9px;font-size:13px;font-weight:700;color:#076b62;text-decoration:none}.timeline-link:hover{text-decoration:underline}"+
        ".group-body{display:grid;gap:16px;align-items:start}.group-body.paired{grid-template-columns:minmax(138px,1fr) minmax(145px,1fr)}"+
        ".tower-stack{display:grid;gap:0}.tower-row{display:grid;grid-template-columns:57px minmax(0,1fr);align-items:center;column-gap:9px;min-height:40px}.tower-case{height:40px;background:#203a48;display:grid;place-items:center;padding:4px 5px;border-left:2px solid #152a35;border-right:2px solid #152a35}.tower-row:first-child .tower-case{border-radius:9px 9px 0 0;border-top:2px solid #152a35}.tower-row:last-child .tower-case{border-radius:0 0 9px 9px;border-bottom:2px solid #152a35}.tower-row:only-child .tower-case{border-radius:9px}.tower-lens{width:100%;height:29px;border-radius:7px;display:block;border:2px solid var(--lamp);background:#344c58}.tower-lens.on{background:var(--lamp);box-shadow:inset 0 0 0 2px #ffffff55,0 0 7px var(--lamp)}.tower-lens.blink{background:repeating-linear-gradient(135deg,var(--lamp) 0 6px,#e9eff4 6px 9px)}.tower-lens.white.blink{background:repeating-linear-gradient(135deg,#fff 0 6px,#607589 6px 9px)}.tower-lens.off{background:#344c58;border-color:var(--lamp);opacity:.75}.tower-lens.none{border-color:#718996;border-style:dashed;background:#304652}.tower-label small{font-size:12px;color:var(--muted);display:block}.tower-label strong{font-size:14px;display:block}.tower-base{width:57px;height:6px;background:#516c79;border-radius:0 0 5px 5px;margin:0 0 2px}"+
        ".linked-zones{display:grid;gap:10px;border-left:1px solid #dce5ec;padding-left:12px;min-width:0}.zone-visual{min-width:0}.zone-heading{display:flex;align-items:center;justify-content:space-between;gap:8px;margin:0 0 6px;font-size:13px;font-weight:700}.zone-heading span:first-child{overflow-wrap:anywhere}.person-frame{display:flex;align-items:center;justify-content:center;gap:5px;flex-wrap:wrap;min-height:53px;border:2px solid #5fa6ba;background:#eaf5f8;border-radius:7px;padding:9px}.person-frame.empty-frame{background:#f3f7f9;border-color:#8fa8b3}.person-frame.unknown-frame{background:#f4f7f9;border-color:#aab9c3;border-style:dashed}.person-mark{display:inline-block;width:16px;height:28px;position:relative;color:#207e9a;flex:none}.person-mark:before{content:'';position:absolute;left:4px;top:0;width:8px;height:8px;border-radius:50%;background:currentColor}.person-mark:after{content:'';position:absolute;left:0;top:9px;width:16px;height:19px;background:currentColor;clip-path:polygon(27% 0,73% 0,100% 45%,81% 55%,69% 34%,69% 56%,90% 100%,59% 100%,50% 66%,41% 100%,10% 100%,31% 56%,31% 34%,19% 55%,0 45%)}.frame-text{font-size:12px;color:var(--muted)}.zone-time{font-size:11px;color:var(--muted);margin:4px 0 0}.track{grid-template-columns:126px minmax(0,1fr)}.axis{margin-left:135px}.lane-label{overflow:hidden;text-overflow:ellipsis}.people-track .lane-label{color:#116b83;font-weight:700;white-space:normal;overflow-wrap:anywhere;overflow:visible;text-overflow:clip;line-height:1.2}.group-divider{border:0;border-top:1px solid #dce5ec;margin:10px 0}.group-title{display:flex;align-items:center;justify-content:space-between;gap:8px}.group-title .badge{font-size:11px;white-space:nowrap}@media(max-width:620px){.track{grid-template-columns:96px minmax(0,1fr)}.axis{margin-left:102px}.group-body.paired{grid-template-columns:minmax(112px,1fr) minmax(111px,1fr);gap:9px}.linked-zones{padding-left:8px}.person-mark{width:16px}}@media(max-width:420px){.group-body.paired{grid-template-columns:minmax(0,1fr)}.linked-zones{border-left:0;border-top:1px solid #dce5ec;padding:10px 0 0}.track{grid-template-columns:78px minmax(0,1fr)}.axis{margin-left:84px}.lane-label{white-space:normal;overflow-wrap:anywhere}.group-title{flex-wrap:wrap}.table-wrap{overflow-x:auto}table{min-width:280px}.date-picker label{min-width:0;max-width:100%}.date-picker input{max-width:100%}}";

    private static void currentCard(StringBuilder page, Equipment machine,List<PeopleArea> zones) {
        page.append("<section class='card' data-current-equipment='").append(safe(machine.id)).append("'><div class='card-title'><h3>").append(safe(machine.name)).append("</h3><span class='badge")
            .append(machine.current >= 0 ? " active'>状態確定" : machine.ready ? "'>判定待ち" : "'>設定途中")
            .append("</span></div><div class='group-body").append(zones.isEmpty()?"":" paired").append("'><div class='tower-stack' aria-label='信号灯'>");
        for (int i = 0; i < machine.colors.length; i++) {
            int state = machine.lamps[i];
            String color = Detector.colorHex(machine.colors[i]);
            String type = state == Detector.OFF ? "off" : state == Detector.ON ? "on" : state == Detector.BLINK ? "blink" : "none";
            page.append("<div class='tower-row'><div class='tower-case'><i aria-hidden='true' class='tower-lens ").append(type);
            if ("#ffffff".equals(color)) page.append(" white");
            page.append("' style='--lamp:").append(color).append("'></i></div><div class='tower-label'><small>")
                .append(safe(Detector.lampLabel(machine.colors, i))).append("</small><strong>")
                .append(state < 0 ? "判定待ち" : Detector.STATES[state]).append("</strong></div></div>");
        }
        page.append("<div class='tower-base' aria-hidden='true'></div></div>");
        if(!zones.isEmpty()){page.append("<div class='linked-zones'>");for(PeopleArea zone:zones)peopleVisual(page,zone);page.append("</div>");}
        page.append("</div><p class='changed'>").append(machine.currentSince > 0 ? "信号灯の状態確定 " + date(machine.currentSince) : "信号灯の状態確定待ち").append("</p><a class='timeline-link' href='#timeline-").append(safe(machine.id)).append("'>時間軸を見る ↓</a></section>");
    }

    private static void timeline(StringBuilder page, Equipment machine,List<PeopleArea> zones,long start,long end,long observedEnd,boolean calendar) {
        page.append("<section class='timeline' id='timeline-").append(safe(machine.id)).append("' data-equipment-id='").append(safe(machine.id)).append("'><h3 class='group-title'>")
            .append(safe(machine.name));if(!zones.isEmpty())page.append(" <span class='badge active'>信号灯 ＋ 人数 ").append(zones.size()).append("エリア</span>");page.append("</h3>");
        for (int i = 0; i < machine.colors.length; i++) {
            page.append("<div class='track'><span class='lane-label'>").append(safe(Detector.lampLabel(machine.colors, i)))
                .append("</span><div class='bar' role='img' aria-label='").append(safe(Detector.lampLabel(machine.colors, i))).append(" の時間軸'>");
            long cursor = start;
            String color = Detector.colorHex(machine.colors[i]);
            for (int j = machine.newestFirst.size() - 1; j >= 0; j--) {
                Change change = machine.newestFirst.get(j);
                long entryEnd = j == 0 ? observedEnd : machine.newestFirst.get(j - 1).time;
                long from = Math.max(cursor, Math.max(start, change.time));
                long to = Math.min(observedEnd, entryEnd);
                if (to <= from) continue;
                if (from > cursor) segment(page, cursor, from, "#e2e8ed", "未記録", false);
                int state = Detector.lamp(change.state, i, machine.colors.length);
                String stripe = "#ffffff".equals(color) ? "#64748b" : "#fff";
                String background = state == Detector.OFF ? "#98a5b3" : state == Detector.ON ? color : state == Detector.BLINK
                    ? "repeating-linear-gradient(135deg," + color + " 0 6px," + stripe + " 6px 11px)" : "#273b4c";
                segment(page, from, to, background, state < 0 ? "中断・判定待ち" : Detector.STATES[state], state == Detector.ON && "#ffffff".equals(color));
                cursor = to;
            }
            if (cursor < end) segment(page, cursor, end, "#e2e8ed", "未記録", false);
            page.append("</div></div>");
        }
        ArrayList<String> peopleHistories=new ArrayList<>();
        if(!zones.isEmpty())page.append("<hr class='group-divider'>");
        for(PeopleArea zone:zones)peopleHistories.add(peopleTrack(page,zone,start,end,observedEnd));
        axis(page,start,end);
        List<Change> displayed=new ArrayList<>();for(Change change:machine.newestFirst)if(!calendar||(change.time>=start&&change.time<end))displayed.add(change);
        page.append("</div><details id='history-").append(safe(machine.id)).append("'><summary>信号灯の変化履歴 <span>").append(displayed.size())
            .append(calendar?"件（指定期間）</span></summary>":"件（直近250件）</span></summary>");
        if (displayed.isEmpty()) page.append("<p class='caption'>この期間の変化履歴はありません。</p>");
        else {
            page.append("<div class='table-wrap'><table><thead><tr><th>日時</th><th>状態</th></tr></thead><tbody>");
            for (Change change : displayed) {
                page.append("<tr><td>").append(date(change.time)).append("</td><td>")
                    .append(change.state < 0 ? "監視中断・判定待ち" : safe(Detector.label(change.state, machine.colors))).append("</td></tr>");
            }
            page.append("</tbody></table></div>");
        }
        page.append("</details>");for(String history:peopleHistories)page.append(history);page.append("</section>");
    }

    private static void axis(StringBuilder page,long start,long end){
        page.append("<div class='axis' aria-label='全設備共通の時間軸'>");
        String format=end-start>=24*60*MINUTE?"MM/dd HH:mm":"HH:mm";
        SimpleDateFormat clock=new SimpleDateFormat(format,Locale.JAPAN);
        for(int i=0;i<=4;i++)page.append("<span>").append(clock.format(new Date(start+(end-start)*i/4))).append("</span>");
    }

    private static String countLabel(int count){return count<0?"中断・判定待ち":count+"人";}

    private static void peopleCard(StringBuilder page,PeopleArea zone){
        page.append("<section class='card people-card'>");peopleVisual(page,zone);page.append("</section>");
    }

    private static void peopleVisual(StringBuilder page,PeopleArea zone){
        page.append("<div class='zone-visual' data-zone-current='").append(safe(zone.id)).append("'><div class='zone-heading'><span>")
            .append(safe(zone.name)).append("</span><strong class='people-number'>");
        if(zone.current>=0)page.append(zone.current).append("<small>人</small>");else page.append("—<small>人</small>");
        page.append("</strong></div><div class='person-frame").append(zone.current==0?" empty-frame":zone.current<0?" unknown-frame":"")
            .append("' aria-label='").append(zone.current<0?"判定待ち":zone.current+"人").append("'>");
        if(zone.current>0){for(int i=0;i<Math.min(12,zone.current);i++)page.append("<span class='person-mark' aria-hidden='true'></span>");if(zone.current>12)page.append("<span class='frame-text'>＋").append(zone.current-12).append("人</span>");}
        else page.append("<span class='frame-text'>").append(zone.current==0?"人がいません":"判定待ち").append("</span>");
        page.append("</div><p class='zone-time'>").append(zone.currentSince>0?"人数確定 "+date(zone.currentSince):"人数確定待ち").append("</p></div>");
    }

    private static void peopleTimeline(StringBuilder page,PeopleArea zone,long start,long end,long observedEnd){
        page.append("<section class='timeline'><h3>").append(safe(zone.name)).append(" <span class='badge'>人数</span></h3>");
        String history=peopleTrack(page,zone,start,end,observedEnd);axis(page,start,end);page.append("</div>").append(history).append("</section>");
    }

    private static String peopleTrack(StringBuilder page,PeopleArea zone,long start,long end,long observedEnd){
        page.append("<div class='track people-track' data-people-id='").append(safe(zone.id)).append("'><span class='lane-label' title='").append(safe(zone.name)).append("'>人数 · ").append(safe(zone.name)).append("</span><div class='bar people-bar' role='group' aria-label='").append(safe(zone.name)).append(" の人数時間軸'>");
        StringBuilder rows=new StringBuilder(),popovers=new StringBuilder();long cursor=start;int periods=0;
        for(int j=zone.newestFirst.size()-1;j>=0;j--){
            Change change=zone.newestFirst.get(j);
            long from=Math.max(cursor,Math.max(start,change.time));
            long to=Math.min(observedEnd,j==0?observedEnd:zone.newestFirst.get(j-1).time);
            if(to<=from)continue;
            if(from>cursor)segment(page,cursor,from,"#e2e8ed","未記録",false);
            int count=change.state;
            String background=count<0?"#273b4c":count==0?"#98a5b3":count==1?"#2585a4":count==2?"#176f99":count==3?"#235da5":"#4746a6";
            String segmentId="people-detail-"+safe(zone.id)+"-"+periods;
            String label=countLabel(count),elapsed=duration(to-from);
            String description=label+" ｜ "+date(from)+" – "+date(to)+" ｜ "+elapsed;
            page.append("<button type='button' class='seg' popovertarget='").append(segmentId)
                .append("' aria-label='").append(description).append("' title='").append(description)
                .append("' style='background:").append(background).append(";flex-grow:").append(to-from).append(";'>")
                .append("<span class='people-segment-label'>").append(count<0?"—":count+"人").append("</span></button>");
            popovers.append("<div class='people-detail' id='").append(segmentId).append("' popover>")
                .append("<h4>").append(safe(zone.name)).append(" · ").append(label).append("</h4>")
                .append("<p>開始：").append(date(from)).append("</p><p>終了：").append(date(to))
                .append("</p><p>継続時間：").append(elapsed).append("</p><button type='button' popovertarget='")
                .append(segmentId).append("' popovertargetaction='hide'>閉じる</button></div>");
            rows.append("<tr><td>").append(date(from)).append("</td><td>").append(date(to)).append("</td><td>").append(countLabel(count)).append("</td><td>").append(duration(to-from)).append("</td></tr>");
            cursor=to;periods++;
        }
        if(cursor<end)segment(page,cursor,end,"#e2e8ed","未記録",false);
        page.append("</div></div>").append(popovers);
        StringBuilder history=new StringBuilder().append("<details id='people-history-").append(safe(zone.id)).append("'><summary>").append(safe(zone.name)).append(" · 人数の滞在履歴 <span>").append(periods).append("区間</span></summary>");
        if(periods==0)history.append("<p class='caption'>この期間の人数記録はありません。</p>");
        else history.append("<div class='table-wrap people-periods'><table><thead><tr><th>開始</th><th>終了</th><th>人数</th><th>時間</th></tr></thead><tbody>").append(rows).append("</tbody></table></div>");
        return history.append("</details>").toString();
    }

    private static String duration(long millis){
        long seconds=millis/1000;
        return (seconds>=3600?(seconds/3600)+"時間":"")+(seconds>=60?(seconds/60%60)+"分":"")+(seconds%60)+"秒";
    }

    private static void segment(StringBuilder page, long from, long to, String background, String label, boolean outline) {
        page.append("<span class='seg' title='").append(date(from)).append(" – ").append(date(to)).append(" ｜ ").append(label)
            .append("' style='background:").append(background).append(";flex-grow:").append(Math.max(1, to - from)).append(';');
        if (outline) page.append("box-shadow:inset 0 0 0 1px #738394;");
        page.append("'></span>");
    }

    private static String safe(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;");
    }

    private DashboardPage() { }
}
