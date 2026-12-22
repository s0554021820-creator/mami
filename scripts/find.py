import re,sys
s=open(sys.argv[1],encoding='utf8',errors='ignore').read()
for n in re.findall(r'<node[^>]*>',s):
    if any(f'{k}="{sys.argv[2]}"' in n for k in('text','content-desc')):
        a=list(map(int,re.findall(r'\d+',re.search(r'bounds="([^"]*)"',n)[1]))); print((a[0]+a[2])//2,(a[1]+a[3])//2); break
