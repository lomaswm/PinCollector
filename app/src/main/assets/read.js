(()=>{
 const href=location.href, path=location.pathname;
 const result={href,title:(document.querySelector("h1")?.innerText||document.title).slice(0,90),pins:[],boards:[],sections:[]};
 if(location.origin!=="https://www.pinterest.com")return result;
 if(document.querySelector('input[type=password],iframe[src*="recaptcha"][width="304"],iframe[src*="hcaptcha"]')||/\/(login|challenge|signup|captcha)\//.test(path)){result.blocked=true;return result}
 const root=document.querySelector('main,[role=main]')||document.body;
 const cutoff=[...root.querySelectorAll('h2,h3,[role=heading]')].find(x=>/more (ideas|like this)|更多灵感|更多想法|类似内容|更多點子/i.test(x.innerText));
 for(const a of root.querySelectorAll('a[href]')){
   if(cutoff && cutoff.compareDocumentPosition(a)&4)continue;
   if(a.origin!==location.origin)continue;
   const im=a.querySelector('img[src*="i.pinimg.com"]')||a.closest('[data-test-id="pin"]')?.querySelector('img[src*="i.pinimg.com"]');
   if(a.pathname.startsWith(path)&&path.split('/').filter(Boolean).length===2&&/^[^/]+\/$/.test(a.pathname.slice(path.length))&&!a.pathname.endsWith('/more_ideas/')){
     result.sections.push([a.pathname,(a.innerText||a.getAttribute('aria-label')||'').trim().split('\n')[0].slice(0,90)]);
   }
   if(!im)continue;
   const id=a.pathname.match(/^\/pin\/(?:[^/]*--)?(\d+)\/?$/);
   if(id){
     let best=im.currentSrc||im.src,max=0;
     for(const entry of im.srcset.split(',')){
       const [u,d]=entry.trim().split(/\s+/);
       if(!u.startsWith('https://i.pinimg.com/'))continue;
       let width=parseFloat(d)||1;if(d?.endsWith('x'))width*=im.clientWidth||200;
       if(width>max){max=width;best=u}
     }
     if(im.naturalWidth>max)best=im.currentSrc||im.src;
     result.pins.push([id[1],best,im.currentSrc||im.src]);
   }else if(/^\/[^/]+\/[^/]+\/$/.test(a.pathname)&&!/^\/(pin|ideas|search|business|settings|today|explore|shopping)\//.test(a.pathname)&&!a.pathname.includes('/_')){
     const label=(a.innerText||a.getAttribute('aria-label')||im.alt||decodeURIComponent(a.pathname.split('/')[2])).trim().split('\n')[0];
     result.boards.push([a.pathname,label.slice(0,90),im.currentSrc||im.src])
   }
 }
 result.bottom=scrollY+innerHeight>=document.documentElement.scrollHeight-8;
 if(cutoff&&cutoff.getBoundingClientRect().top<innerHeight)result.end=true;
 if(!result.bottom&&!result.end)scrollBy(0,Math.max(180,innerHeight*.76));
 return result
})()
