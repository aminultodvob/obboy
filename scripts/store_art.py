"""Makes the icon, the feature graphic and the store screenshots from the pictures StoreTest draws. Needs Pillow."""
from PIL import Image,ImageDraw,ImageFont,ImageFilter
import re,os
R=str(__import__('pathlib').Path(__file__).resolve().parents[1])+'/'; O=R+'docs/store/'; os.makedirs(O,exist_ok=True)
B=R+'android/app/src/main/assets/NotoSansBengali.ttf'; L=[f for f in os.listdir(R+'android/app/src/main/assets') if f.endswith('.ttf') and 'Bengali' not in f]
def font(sz,w=700,f=B):
    t=ImageFont.truetype(f,sz)
    try: t.set_variation_by_axes([w,100] if len(t.get_variation_axes())==2 else [w])
    except Exception as e: print(e)
    return t
def icon(bg,fg,out,n=512):
    k=4; im=Image.new('RGB',(n*k,n*k),bg); d=ImageDraw.Draw(im); f=font(int(n*k*.56),700)
    x0,y0,x1,y1=d.textbbox((0,0),'অ',font=f); d.text(((n*k-x1-x0)/2,(n*k-y1-y0)/2),'অ',font=f,fill=fg)
    im=im.resize((n,n),Image.LANCZOS).convert('RGBA'); im.save(out) if out else None; return im
opts=[('#06272B','#FFC629'),('#1C1A18','#DCC197'),('#F4EEE4','#85522F')]
icon(*opts[0],O+'icon-512.png')
sh=Image.new('RGB',(3*300+4*40,380),'#D9D5CE')
for i,o in enumerate(opts):
    im=icon(*o,None).resize((300,300),Image.LANCZOS); m=Image.new('L',(1200,1200),0); ImageDraw.Draw(m).rounded_rectangle((0,0,1199,1199),270,fill=255); m=m.resize((300,300),Image.LANCZOS)
    sh.paste(im,(40+i*340,20),m); ImageDraw.Draw(sh).text((40+i*340+150,350),'১২৩'[i],font=font(30),fill='#332E29',anchor='mm')
sh.save(O+'icon-options.png')
def feature(line,name,out,shot):
    W,H=1024*2,1000; im=Image.new('RGB',(W,H),'#EFE9DF')
    for (n,x,y,w) in [('2-probhat',1390,60,820),('1-type',1010,330,900)]:
        s=Image.open(f'{R}android/app/build/shots/store-{shot}-{n}.png').convert('RGB'); s=s.crop((0,int(s.height*.635),s.width,s.height)); h=int(s.height*w/s.width); s=s.resize((w,h),Image.LANCZOS)
        m=Image.new('L',(w,h),0); ImageDraw.Draw(m).rounded_rectangle((0,0,w-1,h-1),44,fill=255)
        g=Image.new('L',(W,H),0); ImageDraw.Draw(g).rounded_rectangle((x+6,y+26,x+w-6,y+h+22),44,fill=95); im.paste('#5B4630',(0,0),g.filter(ImageFilter.GaussianBlur(28)))
        im.paste(s,(x,y),m)
    d=ImageDraw.Draw(im)
    d.text((110,400),name,font=font(210) if name!='Obboy' else font(210,700,R+'android/app/src/main/assets/'+L[0]),fill='#332E29',anchor='lm')
    ls=line.split('\n')
    for i,l in enumerate(ls): d.text((118,600+i*82),l,font=font(58,500) if name!='Obboy' else font(58,500,R+'android/app/src/main/assets/'+L[0]),fill='#85522F',anchor='lm')
    im.resize((1024,500),Image.LANCZOS).save(out)
feature('বাংলা আর ইংরেজি,\nএক কিবোর্ডে','অব্যয়',O+'feature-bn.png','bn')
feature('Bangla and English,\non one keyboard','Obboy',O+'feature-en.png','en')
import glob,shutil
for f in glob.glob(R+'android/app/build/shots/store-*.png'):
    im=Image.open(f).convert('RGB'); assert im.size==(1080,2160),im.size
    b=os.path.basename(f)[6:]; os.makedirs(O+b[:2],exist_ok=True); im.save(O+b[:2]+'/'+b[3:],optimize=True)
