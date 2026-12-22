from playwright.sync_api import sync_playwright
from pathlib import Path
import os
js=Path('app/src/main/assets/read.js').read_text()
with sync_playwright() as p:
 b=p.chromium.launch(executable_path=os.environ.get("CHROME","/usr/bin/chromium"),args=['--no-sandbox'])
 page=b.new_page()
 page.route('**/*',lambda r:r.fulfill(content_type='text/html; charset=utf-8',body='<main></main>') if r.request.resource_type=='document' else r.abort())
 def pin(n):
  return f'<a href="/pin/{n}/"><img src="https://i.pinimg.com/{n}.jpg"></a>'
 for path in ['demo/','demo/_saved/','demo/_pins/']:
  page.goto('https://www.pinterest.com/'+path)
  page.set_content(f'<main><h1>所有 Pin 图</h1>{pin(1)}{pin(2)}<h2>为你推荐</h2>{pin(3)}</main>')
  data=page.evaluate(js)
  assert [x[0] for x in data['pins']]==['1','2'] and not data['boards'] and not data['loose'],data
 for title in ['未整理的点子','未整理的 Pin 图','Unorganized ideas','Quick saves','未整理的點子']:
  page.set_content(f'<main><div data-test-id="board-card">{pin(3)}</div><section><h2>{title}</h2>{pin(4)}</section><h2>Other</h2>{pin(5)}</main>')
  data=page.evaluate(js)
  assert [x[0] for x in data['pins']]==['4','5'] and [x[0] for x in data['loose']]==['4'],data
 page.set_content(f'<main><section><h2>未整理</h2>{pin(21)}</section>{pin(22)}</main>')
 assert [x[0] for x in page.evaluate(js)['loose']]==['21']
 page.set_content(f'<main style="overflow:auto;height:250px">{pin(10)}<div style="height:800px"></div>{pin(11)}</main>')
 assert not page.evaluate(js)['bottom']
 assert page.evaluate('document.querySelector("main").scrollTop')>0
 page.set_content('<main><div data-pin-id="678"><img src="https://i.pinimg.com/test.jpg"></div></main>')
 assert page.evaluate(js)['pins'][0][0]=='678'
 page.set_content('<input type="password">'+pin(72))
 assert page.evaluate(js)['blocked']
 print("PASS synthetic saved views without boards, unorganized scope, mixed modules, embedded scroll and login guard")
 b.close()
