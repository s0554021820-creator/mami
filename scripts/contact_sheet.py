import glob,io,base64,textwrap
from PIL import Image
ims=[]
for f in sorted(glob.glob('out/*.png')):
    try: i=Image.open(f).convert('RGB'); i.thumbnail((300,660)); ims.append(i)
    except Exception: pass
if ims:
    w=Image.new('RGB',(6*306,((len(ims)+5)//6)*666),'#999')
    for k,i in enumerate(ims): w.paste(i,(k%6*306,k//6*666))
    b=io.BytesIO(); w.save(b,'JPEG',quality=55)
    for l in textwrap.wrap(base64.b64encode(b.getvalue()).decode(),3000): print('IMG64 '+l)
