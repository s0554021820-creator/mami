# משווה את מה שהעוזרת קיבלה מהמערכת (MAMI_QA) למה שבאמת היה על המסך (עץ המסך).
import re,sys,html
truth,qa,name=sys.argv[1:4]
try: s=open(truth,encoding='utf8',errors='ignore').read()
except Exception: s=""
want=[]
for n in re.findall(r'<node[^>]*>',s):
    if 'package="com.mami.app"' in n or 'package="com.android.systemui"' in n: continue
    t=html.unescape((re.search(r' text="([^"]*)"',n) or [None,""])[1]).strip()
    if len(t)>=3 and t not in want: want.append(t)
log=open(qa,encoding='utf8',errors='ignore').read()
got="\n".join(re.sub(r'^.*?MAMI_QA_TEXT:? ?','',l) for l in log.splitlines() if 'MAMI_QA_TEXT' in l)
summ=[re.sub(r'^.*?MAMI_QA:? ?','',l) for l in log.splitlines() if 'MAMI_QA:' in l or ' MAMI_QA ' in l]
hit=[t for t in want if t in got]
pct=100*len(hit)//max(1,len(want))
extra=max(0,len(got)-sum(len(t) for t in hit))
print(f"S [{name}] visible_texts={len(want)} captured={len(hit)} ({pct}%) captured_chars={len(got)} beyond_visible_chars~{extra} | {' ; '.join(summ)}")
miss=[t for t in want if t not in got][:5]
if miss: print(f"S [{name}] missing: {miss}")
