from playwright.sync_api import sync_playwright
from pathlib import Path
js=Path('app/src/main/assets/read.js').read_text()
with sync_playwright() as p:
 b=p.chromium.launch(executable_path=__import__('os').getenv('CHROME','/usr/bin/chromium'),args=['--no-sandbox'])
 page=b.new_page()
 page.route('**/*',lambda r:r.fulfill(content_type='text/html; charset=utf-8',body="""<main>
 <a href="/artist/wolves/"><img src="https://i.pinimg.com/a.jpg">狼</a>
 <a href="/pin/123/"><img src="https://i.pinimg.com/t.jpg" srcset="https://i.pinimg.com/large.jpg 1200w, https://i.pinimg.com/s.jpg 160w"></a>
 <a href="/pin/name--345/"><img src="https://i.pinimg.com/w.jpg"></a>
 <a href="/artist/wolves/ref/">参考</a><h2>More ideas</h2><a href="/pin/678/"><img src="https://i.pinimg.com/other.jpg"></a></main>""") if r.request.resource_type=='document' else r.abort())
 page.goto('https://www.pinterest.com/artist/wolves/')
 data=page.evaluate(js)
 assert data["sections"]==[["/artist/wolves/ref/","参考"]]
 assert data['boards'][0][:2]==['/artist/wolves/','狼'],data
 assert [t[0] for t in data['pins']]==['123','345'],data
 assert data['pins'][0][1].endswith('/large.jpg'),data
 page.set_content('<input type=password>')
 assert page.evaluate(js)['blocked']
 page.goto('https://example.com/')
 assert page.evaluate(js)['pins']==[]
 print('PASS synthetic DOM: board, pin IDs, srcset, recommendations, password, foreign origin')
 b.close()
