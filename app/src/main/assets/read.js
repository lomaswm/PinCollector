(()=>{
 const href=location.href, path=location.pathname;
 const result={href,title:(document.querySelector("h1")?.innerText||document.title).slice(0,90),pins:[],loose:[],boards:[],sections:[]};
 if(location.origin!=="https://www.pinterest.com")return result;
 if(document.querySelector('input[type=password],iframe[src*="recaptcha"][width="304"],iframe[src*="hcaptcha"]')||/\/(login|challenge|signup|captcha)\//.test(path)){result.blocked=true;return result}
 const root=document.querySelector('main,[role=main]')||document.body;
 const looseName=/^(?:未整理\s*(?:的)?\s*(?:点子|點子|灵感|靈感|pin\s*图|pin\s*圖|pins?|收藏)?|未分类|未分類|unorgani[sz]ed(?: ideas| pins)?|quick saves)(?:\s*[(（]?\d+[)）]?)?$/i;
 const heads=[...root.querySelectorAll('h1,h2,h3,[role=heading]')].filter(h=>h.getClientRects().length>0);
 const looseHead=heads.find(x=>looseName.test(x.innerText.trim()));

 const cutoff=heads.find(x=>/more (ideas|like this)|recommended for you|ideas for you|为你推荐|為你推薦|猜你喜欢|猜你喜歡|更多灵感|更多想法|类似内容|更多點子/i.test(x.innerText));
 const anchors=[...root.querySelectorAll('a[href], [data-pin-id]')];
 for(const a of anchors){
   const cardId=a.getAttribute('data-pin-id');
   const card=cardId&&/^\d+$/.test(cardId)&&!a.matches('a[href]');
   if(cutoff && cutoff.compareDocumentPosition(a)&4)continue;
   if((!card&&a.origin!==location.origin) || a.closest('[hidden],[aria-hidden="true"],nav,[role=navigation]'))continue;
   const im=a.querySelector('img[src*="i.pinimg.com"]')||a.closest('[data-test-id="pin"]')?.querySelector('img[src*="i.pinimg.com"]');
   if(!card&&a.pathname.startsWith(path)&&path.split('/').filter(Boolean).length===2&&/^[^/]+\/$/.test(a.pathname.slice(path.length))&&!a.pathname.endsWith('/more_ideas/')){
     result.sections.push([a.pathname,(a.innerText||a.getAttribute('aria-label')||'').trim().split('\n')[0].slice(0,90)]);
   }
   if(!im)continue;
   const id=card?[null,cardId]:a.pathname.match(/^\/pin\/(?:[^/]*--)?(\d+)\/?$/);
   if(id){
     if(a.closest('[data-test-id="board-card"],[data-test-id="board-section-card"],[data-test-id="board-cover"]')||a.querySelector('video'))continue;
     let best=im.currentSrc||im.src,max=0;
     for(const entry of im.srcset.split(',')){
       const [u,d]=entry.trim().split(/\s+/);
       if(!u.startsWith('https://i.pinimg.com/'))continue;
       let width=parseFloat(d)||1;if(d?.endsWith('x'))width*=im.clientWidth||200;
       if(width>max){max=width;best=u}
     }
     if(im.naturalWidth>max)best=im.currentSrc||im.src;
     if(!best.startsWith('https://i.pinimg.com/'))continue;
     const item=[id[1],best,im.currentSrc||im.src];
     result.pins.push(item);
     const module=a.closest('section,[role=region]');
     const localHeading=module?.querySelector('h1,h2,h3,[role=heading]');
     if(localHeading && looseName.test(localHeading.innerText.trim()))result.loose.push(item);
     else if(looseHead && !looseHead.closest('section,[role=region]') && (looseHead.compareDocumentPosition(a)&4)){
       const following=heads.slice(heads.indexOf(looseHead)+1).find(h=>h.tagName===looseHead.tagName);
       if(!following || (following.compareDocumentPosition(a)&2))result.loose.push(item);
     }
   }else if(/^\/[^/]+\/[^/]+\/$/.test(a.pathname)&&!/^\/(pin|ideas|search|business|settings|today|explore|shopping)\//.test(a.pathname)&&!a.pathname.includes('/_')){
     const label=(a.innerText||a.getAttribute('aria-label')||im.alt||decodeURIComponent(a.pathname.split('/')[2])).trim().split('\n')[0];
     result.boards.push([a.pathname,label.slice(0,90),im.currentSrc||im.src])
   }
 }
 let viewport=root;
 while(viewport&&viewport!==document.body&&!(viewport.scrollHeight>viewport.clientHeight+8&&/auto|scroll/.test(getComputedStyle(viewport).overflowY)))viewport=viewport.parentElement;
 const nested=viewport&&viewport!==document.body;
 const height=nested?viewport.clientHeight:innerHeight;
 result.bottom=nested?viewport.scrollTop+height>=viewport.scrollHeight-8:scrollY+height>=document.documentElement.scrollHeight-8;
 if(cutoff&&cutoff.getBoundingClientRect().top<innerHeight)result.end=true;
 if(!result.bottom&&!result.end)(nested?viewport:window).scrollBy(0,Math.max(120,height*.76));
 return result
})()
