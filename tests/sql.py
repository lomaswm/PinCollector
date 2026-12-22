"""Exercise SQL literals from the production storage class with an in-memory SQLite DB."""
import re,sqlite3,pathlib
text=pathlib.Path('app/src/main/java/local/pin/Store.java').read_text()
src=re.sub(r'"\s*\+\s*"','',text)
queries=re.findall(r'"((?:CREATE|SELECT|INSERT|UPDATE)[^"]+)"',src)
db=sqlite3.connect(':memory:')
def execute(prefix,*values):
    matches=[q for q in queries if q.startswith(prefix)]
    assert len(matches)==1,(prefix,matches)
    return db.execute(matches[0],values)
for q in queries:
    if q.startswith('CREATE'): db.execute(q)
for b in ['A','B','C']:
    execute('INSERT OR IGNORE INTO board',b,b,'',100)
    for n in range(64):
        for i in range(2):
            execute('INSERT OR IGNORE INTO pic',b,str(n),'url','thumb','art')
db.execute("update board set sel=1 where id in ('A','B')")
db.execute("update pic set sel=0 where p='11'")
assert len(execute("SELECT b,p").fetchall())==126
def enqueue(dest):
    total=0
    for b,p,url,name,section in execute("SELECT b,p").fetchall():
        folder=name+'/'+section
        execute('INSERT OR IGNORE INTO job',b,p,url,dest,folder)
        execute('UPDATE job SET url',url,b,p,dest,folder)
        total+=execute('SELECT changes').fetchone()[0]
    return total
assert enqueue('A')==126
db.execute('update job set state=1')
assert enqueue('A')==0
db.execute('update job set state=2 where id=1')
db.execute('update job set state=3 where id=2')
assert enqueue('A')==2
assert enqueue('D')==126
assert db.execute('select count(*) from job').fetchone()[0]==252
print("PASS SQLite: duplicate inputs, board selection, individual exclusion, incremental skip, retry, cancellation and different destinations")
