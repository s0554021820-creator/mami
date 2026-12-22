# בדיקות פריסה אוטומטיות על עץ המסך: כפתורים קטנים מ-48dp, טקסט שנחתך מחוץ למסך,
# כפתורים חופפים, וכפתורים בלי שם לקורא מסך. רק רכיבים של מאמי.
import re,sys
path,dens,name=sys.argv[1],int(sys.argv[2] or 420),sys.argv[3]
try: s=open(path,encoding='utf8',errors='ignore').read()
except Exception: sys.exit()
dp=lambda px: px*160/dens
nodes=[]
W=H=0
for n in re.findall(r'<node[^>]*>',s):
    b=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',n)
    if not b: continue
    x1,y1,x2,y2=map(int,b.groups()); W=max(W,x2); H=max(H,y2)
    a=lambda k:(re.search(f' {k}="([^"]*)"',n) or [None,""])[1]
    nodes.append(dict(pkg=a('package'),text=a('text'),desc=a('content-desc'),click=a('clickable')=='true',b=(x1,y1,x2,y2)))
mine=[n for n in nodes if n['pkg']=='com.mami.app']
if not mine: print(f"M [{name}] not a Mami screen"); sys.exit()
small=[];unlabeled=[];clipped=[]
for n in mine:
    x1,y1,x2,y2=n['b']; w,h=dp(x2-x1),dp(y2-y1)
    if n['click'] and w>1 and h>1 and (w<44 or h<44) and y1>0 and y2<H: small.append(f"{(n['desc'] or n['text'] or '?')[:20]}({int(w)}x{int(h)}dp)")
    if n['click'] and not (n['desc'] or n['text']) and not any(m['b'][0]>=x1 and m['b'][2]<=x2 and m['b'][1]>=y1 and m['b'][3]<=y2 and (m['text'] or m['desc']) for m in mine): unlabeled.append(f"{int(dp(x1))},{int(dp(y1))}")
    if n['text'] and (x1<0 or x2>W+2): clipped.append(n['text'][:25])
cl=[n for n in mine if n['click']]
over=0
for i,a in enumerate(cl):
    for b in cl[i+1:]:
        A,B=a['b'],b['b']
        ix=max(0,min(A[2],B[2])-max(A[0],B[0])); iy=max(0,min(A[3],B[3])-max(A[1],B[1]))
        inside=(A[0]<=B[0] and A[2]>=B[2] and A[1]<=B[1] and A[3]>=B[3]) or (B[0]<=A[0] and B[2]>=A[2] and B[1]<=A[1] and B[3]>=A[3])
        if ix*iy>0 and not inside: over+=1
print(f"A [{name}] buttons={len(cl)} small={len(small)} unlabeled={len(unlabeled)} offscreen_text={len(clipped)} overlapping={over}"+
      (f" | small: {', '.join(small[:6])}" if small else "")+(f" | unlabeled at dp: {', '.join(unlabeled[:5])}" if unlabeled else "")+(f" | cut: {', '.join(clipped[:4])}" if clipped else ""))
