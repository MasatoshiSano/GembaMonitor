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
const java=spawn(join(process.env.JAVA_HOME,'bin','java.exe'),['-cp',join(workspace,'classes'),'jp.skydive.signaltower.DashboardFixture'],{windowsHide:true});
let edge,ws;
try{
    const [serverOutput]=await once(java.stdout,'data');
    const port=Number(String(serverOutput).trim());if(!port)throw Error('fixture port missing');
    const exe=join(process.env['ProgramFiles(x86)'],'Microsoft','Edge','Application','msedge.exe');
    edge=spawn(exe,['--headless=new','--disable-gpu','--no-first-run','--no-default-browser-check','--remote-debugging-port=0','--user-data-dir='+profile,'--window-size=1366,900','about:blank'],{windowsHide:true,stdio:'ignore'});
    const debugPort=await waitFor(async()=>Number((await readFile(join(profile,'DevToolsActivePort'),'utf8')).split(/\r?\n/)[0]),'Edge debugging port');
    const target=await waitFor(async()=>{const list=await (await fetch('http://127.0.0.1:'+debugPort+'/json/list')).json();return list.find(x=>x.type==='page');},'page target');
    ws=new WebSocket(target.webSocketDebuggerUrl);await once(ws,'open');
    let id=0;const pending=new Map();ws.addEventListener('message',event=>{const packet=JSON.parse(event.data);if(packet.id&&pending.has(packet.id)){const fn=pending.get(packet.id);pending.delete(packet.id);fn(packet);}});
    const command=(method,params={})=>new Promise((resolve,reject)=>{const key=++id;pending.set(key,packet=>packet.error?reject(Error(JSON.stringify(packet.error))):resolve(packet.result));ws.send(JSON.stringify({id:key,method,params}));});
    const evaluate=async expression=>{const result=await command('Runtime.evaluate',{expression,returnByValue:true,awaitPromise:true});if(result.exceptionDetails)throw Error(result.exceptionDetails.text);return result.result.value;};
    await command('Page.enable');await command('Page.navigate',{url:'http://127.0.0.1:'+port+'/'});
    await waitFor(()=>evaluate("document.querySelectorAll('.card').length===3"),'dashboard load');
    check(await evaluate("document.querySelectorAll('.timeline').length===3&&document.querySelectorAll('.bar').length===11"),'3 independent equipment timelines and 11 lamp lanes');
    await evaluate("document.getElementById('history-A').open=true;document.querySelector('button[data-range=\"1h\"]').click()");
    await waitFor(()=>evaluate("location.search==='?range=1h'&&document.querySelector('button[data-range=\"1h\"]').getAttribute('aria-pressed')==='true'"),'quick range');
    check(await evaluate("document.getElementById('history-A').open"),'quick range keeps expanded history');
    await evaluate("{const f=document.getElementById('calendar-filter');f.elements.from.value='2026-12-25';f.elements.to.value='2026-12-25';f.requestSubmit();}");
    await waitFor(()=>evaluate("document.querySelectorAll('details summary span').length===3&&Array.from(document.querySelectorAll('details summary span')).every(x=>x.textContent.includes('1件（指定期間）'))"),'calendar response');
    check(await evaluate("location.search==='?from=2026-12-25&to=2026-12-25'&&document.querySelectorAll('.bar').length===11"),'calendar query and correct per-machine histories');
    await delay(3400);
    check(await evaluate("document.getElementById('history-A').open&&document.querySelector('input[name=from]').value==='2026-12-25'&&document.querySelector('input[name=to]').value==='2026-12-25'"),'calendar and history disclosure survive automatic refresh');
    const screenshot=await command('Page.captureScreenshot',{format:'png',captureBeyondViewport:false});await writeFile(join(workspace,'calendar-dashboard.png'),Buffer.from(screenshot.data,'base64'));
    await evaluate("{const f=document.getElementById('calendar-filter');f.elements.from.value='2026-12-26';f.elements.to.value='2026-12-25';f.requestSubmit();}");
    check(await evaluate("document.querySelector('input[name=to]').validationMessage.includes('終了日')&&location.search==='?from=2026-12-25&to=2026-12-25'"),'reversed calendar dates rejected in browser');
}finally{if(ws)ws.close();if(edge)edge.kill();java.kill();}
