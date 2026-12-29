import {spawn} from 'node:child_process';
import {once} from 'node:events';
import {resolve,join} from 'node:path';
import {readFile,writeFile,mkdir} from 'node:fs/promises';

const delay=ms=>new Promise(resolve=>setTimeout(resolve,ms));
const waitFor=async(test,label)=>{
    for(let i=0;i<80;i++){try{const value=await test();if(value)return value;}catch{}await delay(200);}
    throw Error('Timed out: '+label);
};
const check=(value,label)=>{if(!value)throw Error(label);console.log('PASS: '+label);};
const workspace=resolve('build/browser-test');
const profile=join(workspace,'edge-profile-'+process.pid);
await mkdir(profile,{recursive:true});
const java=spawn(join(process.env.JAVA_HOME,'bin',process.platform==='win32'?'java.exe':'java'),['-cp',join(workspace,'classes'),'jp.skydive.signaltower.DashboardFixture'],{windowsHide:true});
let edge,ws;
try{
    const [serverOutput]=await once(java.stdout,'data');
    const port=Number(String(serverOutput).trim());if(!port)throw Error('fixture port missing');
    const exe=process.platform==='darwin'?'/Applications/Google Chrome.app/Contents/MacOS/Google Chrome':join(process.env['ProgramFiles(x86)'],'Microsoft','Edge','Application','msedge.exe');
    edge=spawn(exe,['--headless=new','--disable-gpu','--no-first-run','--no-default-browser-check','--remote-debugging-port=0','--user-data-dir='+profile,'--window-size=1366,900','about:blank'],{windowsHide:true,stdio:'ignore'});
    const debugPort=await waitFor(async()=>Number((await readFile(join(profile,'DevToolsActivePort'),'utf8')).split(/\r?\n/)[0]),'Edge debugging port');
    const target=await waitFor(async()=>{const list=await (await fetch('http://127.0.0.1:'+debugPort+'/json/list')).json();return list.find(x=>x.type==='page');},'page target');
    ws=new WebSocket(target.webSocketDebuggerUrl);await once(ws,'open');
    let id=0;const pending=new Map();ws.addEventListener('message',event=>{const packet=JSON.parse(event.data);if(packet.id&&pending.has(packet.id)){const fn=pending.get(packet.id);pending.delete(packet.id);fn(packet);}});
    const command=(method,params={})=>new Promise((resolve,reject)=>{const key=++id;pending.set(key,packet=>packet.error?reject(Error(JSON.stringify(packet.error))):resolve(packet.result));ws.send(JSON.stringify({id:key,method,params}));});
    const evaluate=async expression=>{const result=await command('Runtime.evaluate',{expression,returnByValue:true,awaitPromise:true});if(result.exceptionDetails)throw Error(result.exceptionDetails.text);return result.result.value;};
    await command('Page.enable');await command('Page.navigate',{url:'http://127.0.0.1:'+port+'/'});
    await waitFor(()=>evaluate("document.querySelectorAll('.card').length===3"),'dashboard load');
    check(await evaluate("document.querySelectorAll('.timeline').length===3&&document.querySelectorAll('.bar:not(.people-bar)').length===11&&document.querySelectorAll('.people-bar').length===2"),'3 equipment groups with 11 signal and 2 occupancy lanes');
    check(await evaluate("{const g=document.querySelector('[data-equipment-id=A]');g.querySelectorAll('.people-track').length===2&&g.querySelectorAll('.axis').length===1&&document.querySelector('[data-equipment-id=B]').querySelectorAll('.people-track').length===0}"),'selected tower and both people areas in one timeline, single ruler');
    check(await evaluate("{const g=document.querySelector('[data-current-equipment=A]');g.querySelectorAll('.tower-row').length===3&&g.querySelectorAll('[data-zone-current]').length===2&&g.querySelectorAll('.person-mark').length===2&&g.querySelector('.empty-frame')!==null}"),'current state shows the signal tower and matching person icons inside area frames');
    check(await evaluate("{const rows=Array.from(document.querySelectorAll('[data-current-equipment=A] .tower-row'));let boxes=rows.map(r=>r.getBoundingClientRect());boxes[0].y<boxes[1].y&&boxes[1].y<boxes[2].y&&rows[0].textContent.includes('赤')&&rows[1].textContent.includes('黄')&&rows[2].textContent.includes('緑')}"),'lamp colors are ordered vertically as a physical tower');
    const currentShot=await command('Page.captureScreenshot',{format:'png',captureBeyondViewport:false});await writeFile(join(workspace,'group-current.png'),Buffer.from(currentShot.data,'base64'));
    check(await evaluate("{const bars=Array.from(document.querySelectorAll('.bar,.people-bar'),e=>e.getBoundingClientRect());bars.every(r=>Math.abs(r.x-bars[0].x)<1&&Math.abs(r.width-bars[0].width)<1)}"),'signal towers and people are horizontally aligned on the same time scale');
    const occupancyDetail = async (width,height,label) => {
        await command('Emulation.setDeviceMetricsOverride',{width,height,deviceScaleFactor:1,mobile:true});
        await command('Emulation.setTouchEmulationEnabled',{enabled:true});
        const selector="[data-people-id=zone-a] button.seg[aria-label^='1人']";
        const rect=await evaluate(`{const b=[...document.querySelectorAll(${JSON.stringify(selector)})].find(e=>e.getAttribute('aria-label').endsWith('10秒'));b.scrollIntoView({block:'center'});const r=b.getBoundingClientRect();({x:r.x+r.width/2,y:r.y+r.height/2,width:r.width,hidden:getComputedStyle(b.firstElementChild).display==='none'})}`);
        check(rect.width>0&&rect.width<44&&rect.hidden,label+' short segment shows color without text');
        check(await evaluate("[...document.querySelectorAll('[data-people-id=zone-a] button.seg')].some(b=>b.getBoundingClientRect().width>=44&&getComputedStyle(b.firstElementChild).display!=='none')"),label+' wide segment keeps count');
        await command('Input.dispatchTouchEvent',{type:'touchStart',touchPoints:[{x:rect.x,y:rect.y}]});
        await command('Input.dispatchTouchEvent',{type:'touchEnd',touchPoints:[]});
        await waitFor(()=>evaluate("!!document.querySelector('.people-detail:popover-open')"),label+' touch opens detail');
        check(await evaluate("{const p=document.querySelector('.people-detail:popover-open'),r=p.getBoundingClientRect();p.textContent.includes('1人')&&p.textContent.includes('開始：')&&p.textContent.includes('終了：')&&p.textContent.includes('継続時間：10秒')&&r.left>=0&&r.right<=innerWidth&&r.top>=0&&r.bottom<=innerHeight}"),label+' detail shows exact count, start, end and duration inside viewport');
        if(label==='portrait remote'){
            await delay(3400);
            check(await evaluate("!!document.querySelector('.people-detail:popover-open')"),'open detail survives scheduled refresh');
        }
        const shot=await command('Page.captureScreenshot',{format:'png',captureBeyondViewport:false});
        await writeFile(join(workspace,label.replaceAll(' ','-')+'-detail.png'),Buffer.from(shot.data,'base64'));
        const close=await evaluate("{const r=document.querySelector('.people-detail:popover-open button').getBoundingClientRect();({x:r.x+r.width/2,y:r.y+r.height/2})}");
        await command('Input.dispatchTouchEvent',{type:'touchStart',touchPoints:[close]});
        await command('Input.dispatchTouchEvent',{type:'touchEnd',touchPoints:[]});
        check(await evaluate("!document.querySelector('.people-detail:popover-open')"),label+' detail closes by touch');
    };
    await occupancyDetail(390,844,'portrait remote');
    await occupancyDetail(844,390,'landscape remote');
    await command('Emulation.clearDeviceMetricsOverride');
    await command('Emulation.setTouchEmulationEnabled',{enabled:false});
    await evaluate("document.getElementById('history-A').open=true;document.getElementById('people-history-zone-a').open=true;document.querySelector('button[data-range=\"1h\"]').click()");
    await waitFor(()=>evaluate("location.search==='?range=1h'&&document.querySelector('button[data-range=\"1h\"]').getAttribute('aria-pressed')==='true'"),'quick range');
    check(await evaluate("document.getElementById('history-A').open"),'quick range keeps expanded history');
    await evaluate("{const f=document.getElementById('calendar-filter');f.elements.from.value='2026-12-25';f.elements.to.value='2026-12-25';f.requestSubmit();}");
    await waitFor(()=>evaluate("document.querySelectorAll('details[id^=history-] summary span').length===3&&Array.from(document.querySelectorAll('details[id^=history-] summary span')).every(x=>x.textContent.includes('1件（指定期間）'))"),'calendar response');
    check(await evaluate("location.search==='?from=2026-12-25&to=2026-12-25'&&document.querySelectorAll('.bar:not(.people-bar)').length===11&&document.querySelectorAll('.people-bar').length===2"),'calendar query and correct machine/people histories');
    check(await evaluate("document.querySelector('#people-history-zone-a tbody').textContent.includes('2人')&&document.querySelector('#people-history-zone-a tbody').textContent.includes('2分0秒')&&document.querySelector('#people-history-zone-b tbody').textContent.includes('3人')"),'independent occupancy counts and interval duration');
    await delay(3400);
    check(await evaluate("document.getElementById('history-A').open&&document.getElementById('people-history-zone-a').open&&document.querySelector('input[name=from]').value==='2026-12-25'&&document.querySelector('input[name=to]').value==='2026-12-25'"),'calendar and history disclosure survive automatic refresh');
    const screenshot=await command('Page.captureScreenshot',{format:'png',captureBeyondViewport:false});await writeFile(join(workspace,'calendar-dashboard.png'),Buffer.from(screenshot.data,'base64'));
    await evaluate("document.querySelector('[data-equipment-id=A]').scrollIntoView({block:'start'})");
    const peopleShot=await command('Page.captureScreenshot',{format:'png',captureBeyondViewport:false});await writeFile(join(workspace,'people-dashboard.png'),Buffer.from(peopleShot.data,'base64'));
    await command('Emulation.setDeviceMetricsOverride',{width:620,height:850,deviceScaleFactor:1,mobile:false});
    check(await evaluate("Array.from(document.querySelectorAll('.people-track .lane-label')).every(e=>getComputedStyle(e).whiteSpace==='normal'&&e.scrollWidth<=e.clientWidth+1)"),'names remain legible on narrow screens');
    await command('Emulation.setDeviceMetricsOverride',{width:390,height:844,deviceScaleFactor:1,mobile:true});
    check(await evaluate("{const group=document.querySelector('.group-body.paired');getComputedStyle(group).gridTemplateColumns.split(' ').length===1&&document.documentElement.scrollWidth<=innerWidth+1&&Array.from(document.querySelectorAll('.timeline,.card')).every(e=>e.getBoundingClientRect().right<=innerWidth+1)}"),'portrait phone: paired cards stack and page has no horizontal overflow');
    check(await evaluate("document.getElementById('history-A').open&&document.getElementById('people-history-zone-a').open"),'portrait retains expanded history');
    await command('Emulation.setDeviceMetricsOverride',{width:844,height:390,deviceScaleFactor:1,mobile:true});
    check(await evaluate("{const g=document.querySelector('[data-equipment-id=A]');const bars=[...g.querySelectorAll('.bar')].map(e=>e.getBoundingClientRect());document.getElementById('history-A').open&&bars.every(r=>Math.abs(r.x-bars[0].x)<1&&Math.abs(r.width-bars[0].width)<1)}"),'landscape rotation retains history and common time axis');
    await command('Emulation.clearDeviceMetricsOverride');
    await evaluate("{const f=document.getElementById('calendar-filter');f.elements.from.value='2026-12-26';f.elements.to.value='2026-12-25';f.requestSubmit();}");
    check(await evaluate("document.querySelector('input[name=to]').validationMessage.includes('終了日')&&location.search==='?from=2026-12-25&to=2026-12-25'"),'reversed calendar dates rejected in browser');
    await command('Page.navigate',{url:'http://127.0.0.1:'+port+'/embedded'});
    await waitFor(()=>evaluate("!document.querySelector('#calendar-filter')&&!!document.querySelector('.people-detail')"),'embedded history load');
    await occupancyDetail(390,844,'portrait embedded');
    await occupancyDetail(844,390,'landscape embedded');
}finally{if(ws)ws.close();if(edge)edge.kill();java.kill();}
