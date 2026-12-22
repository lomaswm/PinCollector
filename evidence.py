import glob,zipfile,struct,hashlib,re,sys
for f in sorted(glob.glob(sys.argv[1]+"/*.apk")):
 z=zipfile.ZipFile(f)
 print(f,hashlib.sha256(open(f,'rb').read()).hexdigest(),len(z.namelist()),'res/',sum(n.startswith('res/') for n in z.namelist()),'arsc',sum(i.file_size for i in z.infolist() if i.filename.endswith('.arsc')))
 for n in z.namelist():
  if n.endswith('.so'): print(n,struct.unpack_from('<H',z.read(n),18)[0])
  if not n.endswith('.dex'): continue
  b=z.read(n)
  def pair(i):return struct.unpack_from('<II',b,i)
  def u(i):return struct.unpack_from('<I',b,i)[0]
  def string(i):
   while b[i]&128:i+=1
   return b[i+1:b.index(b'\0',i+1)].decode(errors='replace')
  k,o=pair(56);s=[string(u(o+i*4)) for i in range(k)]
  m,t=pair(96);types=pair(64)[1]
  print(n,k,m,[s[u(types+4*u(t+32*i))] for i in range(m) if re.search(r'/(BoardFeed|BoardSectionFeed|PinFeed|BoardSectionDeserializer|PinDeserializer|ImageDeserializer|.*DownloadImageWorker|.*DownloadPinWorker|.*LoginActivity);$',s[u(types+4*u(t+32*i))])])
  print([v for v in s if re.fullmatch('(?i)(bookmark|next_bookmark|page_size|image_original_url|images|image_signature|orig|originals|pin_count|section_count|download_image|pin_download|oauth|access_token|refresh_token|login|board_section_id|boards/[^ ]{1,55}/pins/)',v)])
  # Resolve const-string references in encoded methods. Ignore unrecognised opcodes.
  def leb(pos):
   v=0;shift=0
   while True:
    x=b[pos];pos+=1;v|=(x&127)<<shift
    if x<128:return pos,v
    shift+=7
  def desc(idx):return s[u(types+4*idx)]
  targets={'boards/{boardId}/pins/','bookmark','page_size','originals','download_image','board_section_id','pin_count','image_signature'}
  if not targets.intersection(s):continue
  seen={}
  for ci in range(m):
   ptr=u(t+32*ci+24)
   if not ptr:continue
   counts=[]
   for i in range(4):ptr,x=leb(ptr);counts.append(x)
   for i in range(2*(counts[0]+counts[1])):ptr,x=leb(ptr)
   for count in counts[2:]:
    idx=0
    for i in range(count):
     ptr,diff=leb(ptr);idx+=diff;ptr,flags=leb(ptr);ptr,off=leb(ptr)
     if not off:continue
     code=b[off+16:off+16+u(off+12)*2]
     for match in re.finditer(b'[\\x1a\\x1b]',code):
      j=match.start()
      if j%2 or j+6>len(code):continue
      sid=int.from_bytes(code[j+2:j+(4 if code[j]==26 else 6)],'little')
      if sid>=k or s[sid] not in targets:continue
      mi=pair(88)[1]+idx*8
      name=desc(struct.unpack_from('<H',b,mi)[0])+'->'+s[u(mi+4)]
      if name.startswith('Lcom/pinterest/') or s[sid] in ['boards/{boardId}/pins/','download_image','originals']:
       seen.setdefault(s[sid],set()).add(name)
  for k,v in sorted(seen.items()):print('candidate',k,sorted(v)[:4])
