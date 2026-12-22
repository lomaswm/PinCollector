'use strict';
const $=id=>document.getElementById(id);
const bridge=window.chrome.webview, calls=new Map();
let seq=0;
function rpc(op,fields={}) {
  return new Promise((ok,fail)=>{
    const id=++seq;
    calls.set(id,{ok,fail});
    bridge.postMessage({id,op,...fields});
  });
}
bridge.addEventListener('message',({data:{id,result,error}})=>{
  const c=calls.get(id);
  if(!c)return;
  calls.delete(id);
  if(error)c.fail(Error(error));else c.ok(result);
});
const statusText=s=>$('status').textContent=s;
const action=(id,fn)=>$(id).onclick=()=>Promise.resolve().then(fn).catch(e=>statusText(e.message));
const sleep=n=>new Promise(r=>setTimeout(r,n));
let busy=false,stop=false,boards=[],pins=[],page=0,folder='',running=false,paused=true,cancelling=false;
let jobs=[],logs=[],db;
const state=()=>({jobs,logs,folder});
function store(key,value){
  return new Promise((ok,fail)=>{
    const tx=db.transaction('state','readwrite');
    tx.objectStore('state').put(value,key);
    tx.oncomplete=ok;
    tx.onabort=()=>fail(Error('任务记录写入失败，请检查磁盘空间'));
  });
}
async function init(){
  folder=await rpc('folder');
  $('path').textContent=folder;
  db=await new Promise((ok,fail)=>{
    const req=indexedDB.open('PinCollector',1);
    req.onupgradeneeded=()=>req.result.createObjectStore('state');
    req.onsuccess=()=>ok(req.result);
    req.onerror=()=>fail(req.error);
  });
  const read=k=>new Promise((ok,fail)=>{
    const req=db.transaction('state').objectStore('state').get(k);
    req.onsuccess=()=>ok(req.result);
    req.onerror=()=>fail(req.error);
  });
  const saved=await read('batch');
  if(saved){
    logs=saved.logs;
    const progress=await read('progress');
    if(progress?.batch===saved.batch)logs=progress.logs;
    if(saved.folder===folder){
      jobs=saved.jobs;
      if(progress?.batch===saved.batch){
        logs=progress.logs;
        for(const [i,s] of progress.done)jobs[i].s=s;
      }
      batch=saved.batch;
      if(pending())statusText('有未完成的下载，可在「任务」继续。');
    }
  }
  show('connect');stats();
}
const screens={connect:'home',preview:'gallery',tasks:'queue',history:'logs'};
function show(id){
  if(busy&&id!=='connect')return statusText('请等待读取完成或先停止读取');
  for(const [key,screen] of Object.entries(screens)){
    $(screen).hidden=key!==id;
    $(key).classList.toggle('on',key===id);
  }
  rpc('layout',{path:id==='connect'?'split':'wide'});
  if(id==='preview')gallery();
  if(id==='tasks')stats();
  if(id==='history')rows('log',logs);
  window.scrollTo(0,0);
}
for(const key of Object.keys(screens))action(key,()=>show(key));
for(const op of ['open','back','reload'])action(op,()=>rpc(op));
action('choose',async()=>{
  if(pending()||running)return statusText('请先完成或取消当前任务。');
  const next=await rpc('choose');
  if(next!==folder){folder=next;$('path').textContent=folder;jobs=[];await newBatch();stats();}
});
action('stop',()=>{stop=true;statusText('正在结束读取…')});
function card(parent,item,caption){
  const label=document.createElement('label'),check=document.createElement('input'),img=new Image();
  check.type='checkbox';check.checked=item.checked;
  check.onchange=()=>{item.checked=check.checked;selection()};
  img.loading='lazy';
  if(item.thumb?.startsWith('https://i.pinimg.com/'))img.src=item.thumb;
  label.append(check,img,document.createTextNode(caption));parent.append(label);
}
function boardList(){
  $('boardTools').hidden=!boards.length;
  $('boardList').replaceChildren();
  for(const b of boards)card($('boardList'),b,b.name);
}
function selection(){
  const n=pins.filter(p=>p.checked).length;
  $('selection').textContent='已选 '+n+' / '+pins.length;
  $('start').disabled=!n||running||!!pending();
}
function gallery(){
  selection();
  $('grid').replaceChildren();
  for(const p of pins.slice(page*120,(page+1)*120))card($('grid'),p,[p.board,p.section,p.pin].filter(Boolean).join(' / '));
  $('page').textContent=(page+1)+' / '+Math.max(1,Math.ceil(pins.length/120));
  $('prev').disabled=!page;$('next').disabled=(page+1)*120>=pins.length;
}
for(const [key,delta] of [['prev',-1],['next',1]])action(key,()=>{page+=delta;gallery();window.scrollTo(0,0)});
for(const key of ['all','none','allBoards','noBoards'])action(key,()=>{
  const b=key.endsWith('Boards');
  for(const p of b?boards:pins)p.checked=key.startsWith('all');
  if(b)boardList();else gallery();
});
const clean=p=>new URL(p,'https://www.pinterest.com').pathname.replace(/\/$/,'');
async function scan(mode,target,group,section='',expected=''){
  if(expected){await rpc('go',{path:expected});await sleep(1800);}
  const sections=new Map();
  let quiet=0,last='',path=clean(expected),ready=false;
  for(let i=0;i<1500&&!stop;i++){
    const d=await rpc('read');
    if(d?.blocked)throw Error('遇到登录或验证，请在右侧完成后重试。');
    if(!d?.href?.startsWith('https://www.pinterest.com/')||(path&&clean(d.href)!==path)){
      if(!ready&&i<12){await sleep(900);continue;}
      throw Error('页面发生跳转，已停止。请核对当前网页。');
    }
    ready=true;path=clean(d.href);
    if(!path||/^\/(pin|search|ideas|today|settings|explore)(\/|$)/.test(path))throw Error('请先进入自己的「已保存」、画板或分区。');
    const board=group||d.title||'我的画板';
    if(mode==='boards'){
      for(const [url,name,thumb] of d.boards)if(!target.has(url))target.set(url,{url,name:name||url.split('/')[2],thumb,checked:false});
    }else{
      const list=mode==='loose'?d.loose:d.pins;
      for(const [pin,url,thumb] of list){
        if(!/^\d+$/.test(pin)||!url.startsWith('https://i.pinimg.com/'))continue;
        const key=JSON.stringify([group||path,pin]);
        if(!target.has(key)||section)target.set(key,{pin,url,thumb,board,section,checked:true});
      }
      if(mode==='sync'&&!section)for(const [url,name] of d.sections)
        if(url.startsWith(path+'/')&&clean(url).split('/').length===4)sections.set(url,name||url.split('/')[3]);
    }
    statusText((mode==='boards'?'画板':board+(section?' / '+section:''))+' · 已读取 '+target.size+' 项');
    const signature=[target.size,sections.size,d.pins.length,d.pins.at(-1)?.[0]].join(',');
    quiet=d.bottom&&signature===last?quiet+1:0;last=signature;
    if(d.end||quiet>=5)return sections;
    await sleep(1050);
  }
  if(!stop)throw Error('达到本次滚动上限。');
  return sections;
}
async function collect(mode){
  if(busy)return;
  const chosen=boards.filter(b=>b.checked);
  if(mode==='sync'&&!chosen.length)return statusText('请先勾选画板。');
  busy=true;stop=false;
  const controls=['saved','current','boards','sync','back','reload'];
  controls.forEach(k=>$(k).disabled=true);$('stop').disabled=false;
  const result=new Map();
  let note='';
  try{
    if(mode==='sync'){
      for(const b of chosen){
        if(stop)break;
        const one=new Map();
        try{
          const subs=await scan(mode,one,b.name,'',b.url);
          for(const [url,name] of subs){if(stop)break;await scan(mode,one,b.name,name,url);}
        }finally{for(const [k,p] of one)result.set(b.url+k,p);}
      }
    }else await scan(mode,result,mode==='all'?'个人收藏':['loose','dedicated'].includes(mode)?'未整理':'');
  }catch(e){note=e.message;}
  finally{
    busy=false;controls.forEach(k=>$(k).disabled=false);$('stop').disabled=true;
    if(mode==='boards'){boards=[...result.values()];boardList();}
    else {pins=[...result.values()];page=0;if(pins.length)show('preview');}
    statusText((stop?'已停止。':note)+' 读取到 '+result.size+(mode==='boards'?' 个画板':' 张图片')+
      (!result.size?'。请打开目标页面，等图片出现后重试。':''));
  }
}
for(const k of ['boards','current','sync'])action(k,()=>collect(k));
action('saved',()=>collect($('mode').value));
let batch='';
const pending=()=>jobs.filter(p=>!p.s).length;
async function newBatch(){
  batch=crypto.randomUUID();
  await store('batch',{...state(),batch});
}
async function checkpoint(){
  const done=[];
  jobs.forEach((p,i)=>{if(p.s)done.push([i,p.s]);});
  await store('progress',{batch,done,logs});
}
function rows(id,items){
  $(id).replaceChildren(...items.map(item=>{
    const p=document.createElement('p');p.textContent=item;return p;
  }));
}
function stats(){
  const left=pending(),fail=jobs.filter(p=>p.s?.startsWith('失败')),skip=jobs.filter(p=>p.s==='跳过').length;
  $('count').textContent=jobs.length?'成功 '+(jobs.length-left-fail.length-skip)+'　跳过 '+skip+'　失败 '+fail.length+'　剩余 '+left:'暂无任务';
  $('bar').max=jobs.length||1;$('bar').value=jobs.length-left;
  $('pause').disabled=!running||paused;$('resume').disabled=running||!left;
  $('cancel').disabled=!left||cancelling;$('retry').disabled=running||!fail.length;
  $('choose').disabled=running||!!left;$('clear').disabled=running;
  rows('errors',fail.slice(0,100).map(p=>p.board+' / '+p.pin+' · '+p.s));
  selection();
}
async function run(){
  if(running||!jobs.length)return;
  paused=false;running=true;cancelling=false;
  show('tasks');
  try{
    for(const p of jobs){
      if(paused)break;
      if(p.s)continue;
      $('detail').textContent='正在保存 '+p.board+' / '+p.pin;
      try{
        p.s=await rpc('save',p);
        logs.unshift([new Date().toLocaleString(),p.s,folder,p.board,p.section,p.pin].filter(Boolean).join(' / '));
        logs.length=Math.min(500,logs.length);
      }catch(e){if(cancelling)break;p.s='失败 · '+e.message;}
      stats();await checkpoint();
    }
    if(cancelling){jobs=jobs.filter(p=>p.s);await newBatch();}
    statusText(cancelling?'已取消剩余任务，已保存的文件会保留。':pending()?'任务已暂停。':'任务结束，请核对成功、跳过及失败数量。');
  }finally{
    running=false;paused=true;cancelling=false;$('detail').textContent='';stats();
  }
}
action('start',async()=>{
  if(running||pending())return;
  jobs=pins.filter(p=>p.checked).map(({pin,url,board,section})=>({pin,url,board,section}));
  stats();await newBatch();await run();
});
action('pause',()=>{paused=true;statusText('当前图片完成后暂停。');stats()});
action('resume',run);
action('cancel',async()=>{
  if(running){paused=cancelling=true;stats();await rpc('cancel');}
  else {jobs=jobs.filter(p=>p.s);await newBatch();stats();statusText('剩余任务已取消。');}
});
action('retry',async()=>{
  for(const p of jobs)if(p.s?.startsWith('失败'))delete p.s;
  await newBatch();await run();
});
action('clear',async()=>{logs=[];await newBatch();rows('log',logs)});
init().catch(e=>statusText(e.message));
