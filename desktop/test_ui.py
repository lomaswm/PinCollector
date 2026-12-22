"""Offline test of desktop UI with a simulated WebView2 bridge and no external network."""
from pathlib import Path
from playwright.sync_api import sync_playwright
import os
root=Path(__file__).parent/'ui'
with sync_playwright() as pw:
    b=pw.chromium.launch(executable_path=os.environ.get("CHROME"),args=['--no-sandbox'])
    p=b.new_page()
    errors=[]
    p.on('pageerror',lambda err:errors.append(str(err)))
    def route(r):
        name=r.request.url.split('/')[-1]
        if name in ['app.js','index.html','style.css']:r.fulfill(path=root/name)
        else:r.abort()
    p.route('**/*',route)
    p.add_init_script("""
    window.chrome=window.chrome||{};
    window.callsMade=[];
    const originURL='https://www.pinterest.com';
    let path='/me/_saved/', callback;
    const realTimeout=window.setTimeout;
    window.setTimeout=(f,n)=>realTimeout(f,n>900?10:n);
    window.chrome.webview={
      addEventListener:(key,f)=>callback=f,
      postMessage:({id,op,path:dest,pin})=>{
        let result,error;
        if(op==='folder')result='C:/Pictures';
        if(op==='go')path=dest;
        if(op==='read'){
          const pins=Array.from({length:122},(_,i)=>[String(i+1),'https://i.pinimg.com/a.jpg','']);
          result={href:originURL+path,boards:[['/me/a/','甲',''],['/me/b/','乙','']],
            pins:path==='/me/a/s/'?pins.slice(0,2):pins,loose:pins.slice(0,3),end:true,
            sections:path==='/me/a/'?[[path+'s/','子目录']]:[]};
        }
        if(op==='save'){
          callsMade.push(pin);
          if(pin==='2'&&callsMade.filter(p=>p==='2').length===1)error='network';
          else result='已保存';
        }
        realTimeout(()=>callback({data:{id,result,error}}),op==='save'?220:0);
      }
    };
    """)
    p.goto('https://collector.invalid/index.html')
    click=lambda key:p.locator('#'+key).click(timeout=3000)
    def wait(expr):
        for _ in range(100):
            if p.evaluate(expr):return
            p.wait_for_timeout(50)
        raise AssertionError((expr,errors,p.locator('#status').text_content()))
    wait("db && !paused===false && document.querySelector('#connect').classList.contains('on')")
    click('saved')
    wait('pins.length===122')
    click('next')
    assert p.locator('#grid label').count()==2
    click('none')
    assert not p.evaluate('pins.some(p=>p.checked)')
    click('all')
    assert p.evaluate('pins.every(p=>p.checked)')
    click('connect');click('boards');click('allBoards');click('sync')
    wait('pins.length===244')
    assert p.evaluate("pins.filter(p=>p.section==='子目录').length")==2
    click('connect')
    p.select_option('#mode','loose');click('saved')
    wait('pins.length===3')
    click('start');click('pause')
    wait('!running && pending()===2')
    p.reload()
    wait('db && pending()===2')
    click('tasks');click('resume')
    wait('!running && pending()===0')
    assert p.evaluate('callsMade')==['2','3']
    click('retry');wait('!running && logs.length===3')
    assert p.evaluate('callsMade')==['2','3','2']
    click('connect');click('saved');click('start');click('cancel')
    wait('!running && !pending() && jobs.length<=1')
    assert not errors,errors
    print('PASS preview, cross-page selection, multiple boards, sections, unorganized, pause, reload, resume, retry, cancel')
    b.close()
