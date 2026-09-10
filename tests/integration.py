"""Black-box HTTP tests against a running Closet Muse server. Uses temporary accounts.
Run: python tests/integration.py [http://localhost:8080]
"""
import urllib.request, urllib.parse, urllib.error, http.cookiejar, json, sys, time, base64
BASE=sys.argv[1] if len(sys.argv)>1 else 'http://127.0.0.1:8080'
checks=0
def check(condition,label):
    global checks
    assert condition,label
    checks+=1
    print('PASS',label)
class Client:
    def __init__(self):
        self.opener=urllib.request.build_opener(urllib.request.HTTPCookieProcessor(http.cookiejar.CookieJar()))
        self.csrf=''
        self.csrf=self.call('session')[1]['csrf']
    def call(self,path,data=None,token=True):
        body=urllib.parse.urlencode(data).encode() if data is not None else None
        headers={'X-CSRF-Token':self.csrf} if data is not None and token else {}
        req=urllib.request.Request(BASE+'/api/'+path,data=body,headers=headers)
        try:r=self.opener.open(req)
        except urllib.error.HTTPError as e:r=e
        with r:
            raw=r.read()
            result=json.loads(raw) if 'application/json' in r.headers.get('Content-Type','') else raw
            if isinstance(result,dict) and 'csrf' in result:self.csrf=result['csrf']
            return r.status,result
    def state(self):
        status,result=self.call('state')
        assert status==200, f'State request failed: {status}: {result}'
        return result
    def upload(self,content,filename='test.png'):
        boundary='MuseTestBoundary'
        body=(f'--{boundary}\r\nContent-Disposition: form-data; name="image"; filename="{filename}"\r\nContent-Type: image/png\r\n\r\n'.encode()+content+f'\r\n--{boundary}--\r\n'.encode())
        req=urllib.request.Request(BASE+'/api/upload',data=body,headers={'X-CSRF-Token':self.csrf,'Content-Type':'multipart/form-data; boundary='+boundary})
        try:r=self.opener.open(req)
        except urllib.error.HTTPError as e:r=e
        with r:return r.status,json.load(r)

admin=Client();a=Client();b=Client();created=[];stamp=str(time.time_ns())
status,_=admin.call('login',{'email':'admin@closetmuse.local','password':'Admin@12345'})
check(status==200,'Admin login')
try:
    check(a.call('state')[0]==401,'Anonymous data access denied')
    check(a.call('register',{'name':'Test','email':'bad','password':'short'})[0]==400,'Invalid registration rejected')
    for client,suffix in [(a,'a'),(b,'b')]:
        status,result=client.call('register',{'name':'QA '+suffix,'email':f'qa-{stamp}-{suffix}@example.test','password':'TestMuse@12345'})
        check(status==200,'Client registration '+suffix);created.append(result['user']['id'])
    check(a.call('profile/save',{'name':'Forged','email':'forged@example.test'},False)[0]==403,'CSRF protection enforced')
    check(a.call('admin/label/save',{'kind':'category','name':'Unauthorized'})[0]==403,'Client cannot access admin mutations')
    check('users' not in a.state(),'Client snapshot hides admin data')
    labels=a.state()['labels'];get=lambda kind:next(l['id'] for l in labels if l['kind']==kind)
    item={'name':'QA blouse','category_id':get('category'),'season_id':get('season'),'color':'Pink','notes':'QA item','image':''}
    status,result=a.call('clothing/save',item);first=result.get('id');check(status==200,'Create clothing')
    status,result=a.call('clothing/save',dict(item,name='QA skirt'));second=result.get('id');check(status==200,'Create second clothing')
    check(b.call('clothing/save',dict(item,id=first))[0]==404,'Cross-account edit blocked')
    check(b.call('clothing/delete',{'id':first})[0]==404,'Cross-account delete blocked')
    check(b.state()['clothing']==[],'Wardrobe data is isolated')
    check(a.call('clothing/save',dict(item,id=first,name='QA updated'))[0]==200,'Update clothing')
    check(a.call('clothing/save',dict(item,category_id=get('season')))[0]==400,'Label type validation')
    check(a.call('clothing/save',dict(item,image='https://invalid.test/image'))[0]==400,'Untrusted image reference rejected')
    check(a.upload(b'not an image')[0]==400,'Invalid image upload rejected')
    png=base64.b64decode('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+a1ioAAAAASUVORK5CYII=')
    status,result=a.upload(png);check(status==200,'Valid PNG upload accepted');image=result['image']
    check(a.call(image.removeprefix('/api/'))[0]==200,'Owner can read uploaded image')
    check(b.call(image.removeprefix('/api/'))[0]==403,'Another client cannot read private image')
    check(admin.call(image.removeprefix('/api/'))[0]==200,'Admin can moderate uploaded image')
    check(a.call('clothing/save',dict(item,id=first,image=image))[0]==200,'Uploaded image saved to piece')
    outfit={'name':'QA look','occasion_id':get('occasion'),'season_id':get('season'),'items':f'{first},{second}'}
    check(a.call('outfit/save',dict(outfit,items=str(first)))[0]==400,'Outfits require at least two distinct pieces')
    check(b.call('outfit/save',outfit)[0]==404,'Outfit cannot use another user’s pieces')
    check(a.call('clothing/laundry',{'id':first})[0]==200,'Mark clothing in laundry')
    check(a.call('outfit/save',outfit)[0]==400,'Laundry pieces cannot enter a new outfit')
    a.call('clothing/laundry',{'id':first})
    status,result=a.call('outfit/save',outfit);look=result.get('id');check(status==200,'Save outfit transaction')
    check(len(a.state()['outfits'][0]['items'])==2,'Both outfit relationships persisted')
    check(a.call('outfit/save',dict(outfit,id=look,name='Updated look'))[0]==200,'Edit outfit')
    check(a.call('outfit/favorite',{'id':look})[0]==200 and a.state()['outfits'][0]['favorite'],'Favorite outfit')
    check(a.call('clothing/delete',{'id':first})[0]==400,'Prevent accidental removal of used clothing')
    plan={'outfit_id':look,'plan_date':'2099-01-01','notes':'QA plan'}
    check(a.call('plan/save',dict(plan,plan_date='2020-01-01'))[0]==400,'Past dates rejected')
    check(a.call('plan/save',plan)[0]==200,'Plan an outfit')
    check(a.call('plan/save',dict(plan,notes='Revised'))[0]==200 and len(a.state()['plans'])==1,'One plan per user/date; update replaces existing')
    check(b.call('plan/save',plan)[0]==404,'Cross-account outfit planning blocked')
    a.call('clothing/laundry',{'id':first})
    check(a.call('plan/save',dict(plan,plan_date='2099-01-02'))[0]==400,'Laundry prevents planning unavailable looks')
    a.call('clothing/laundry',{'id':first})
    check(a.call('feedback/save',{'subject':'QA feedback','message':'Please test reply'})[0]==200,'Submit feedback')
    fid=a.state()['feedback'][0]['id']
    check(admin.call('admin/feedback/update',{'id':fid,'status':'Resolved','response':'Thank you'})[0]==200,'Admin resolves feedback')
    check(a.state()['feedback'][0]['response']=='Thank you','Admin reply visible to client')
    check(a.call('report/save',{'clothing_id':first,'reason':'QA moderation check'})[0]==200,'Client content reporting')
    report=next(r for r in admin.state()['reports'] if r['clothing_id']==first)
    check(admin.call('admin/report/resolve',{'id':report['id']})[0]==200,'Admin resolves content report')
    check(admin.call('admin/user/toggle',{'id':created[1]})[0]==200,'Admin deactivates client')
    check(b.call('state')[0]==401,'Existing session loses access when disabled')
    admin.call('admin/user/toggle',{'id':created[1]})
    check(b.call('state')[0]==200,'Reactivated account can access data')
    for kind in ['category','season','occasion']:
        name='QA '+kind+' '+stamp
        check(admin.call('admin/label/save',{'kind':kind,'name':name})[0]==200,'Create '+kind)
        lid=next(l['id'] for l in admin.state()['labels'] if l['name']==name)
        check(admin.call('admin/label/save',{'id':lid,'kind':kind,'name':name+' edited'})[0]==200,'Edit '+kind)
        check(admin.call('admin/label/delete',{'id':lid})[0]==200,'Delete '+kind)
    check(admin.call('admin/label/delete',{'id':get('category')})[0]==409,'In-use labels protected by database constraints')
    rule={'season_id':get('season'),'occasion_id':get('occasion'),'category_id':get('category'),'tip':'QA '+stamp}
    check(admin.call('admin/rule/save',rule)[0]==200,'Create recommendation')
    rid=next(r['id'] for r in admin.state()['rules'] if r['tip']==rule['tip'])
    check(admin.call('admin/rule/save',dict(rule,id=rid,tip='Updated QA tip'))[0]==200,'Edit recommendation')
    check(admin.call('admin/rule/delete',{'id':rid})[0]==200,'Delete recommendation')
    check(admin.call('admin/announcement/save',{'title':'QA '+stamp,'body':'A QA note'})[0]==200,'Create announcement')
    aid=next(r['id'] for r in admin.state()['announcements'] if r['title']=='QA '+stamp)
    check(any(r['id']==aid for r in a.state()['announcements']),'Announcement visible to clients')
    check(admin.call('admin/announcement/save',{'id':aid,'title':'Edited','body':'Edited note'})[0]==200,'Edit announcement')
    check(admin.call('admin/announcement/delete',{'id':aid})[0]==200,'Delete announcement')
    original=next(s['setting_value'] for s in admin.state()['settings'] if s['setting_key']=='banner')
    check(admin.call('admin/banner/save',{'banner':'QA banner'})[0]==200,'Update banner')
    admin.call('admin/banner/save',{'banner':original})
    check(a.call('profile/save',{'name':'QA updated profile','email':f'qa-{stamp}-a@example.test'})[0]==200,'Profile update')
    check(a.call('profile/password',{'current_password':'wrong','password':'NewMuse@12345'})[0]==400,'Wrong current password rejected')
    check(a.call('profile/password',{'current_password':'TestMuse@12345','password':'NewMuse@12345'})[0]==200,'Password update')
    check(a.call('logout',{})[0]==200,'Logout')
    check(a.call('state')[0]==401,'Session invalidated after logout')
    a.csrf=a.call('session')[1]['csrf']
    check(a.call('login',{'email':f'qa-{stamp}-a@example.test','password':'NewMuse@12345'})[0]==200,'New password signs in')
    check(a.call('outfit/delete',{'id':look})[0]==200 and a.state()['plans']==[],'Outfit deletion cleans planner relationships')
    check(a.call('clothing/delete',{'id':first})[0]==200,'Delete unused clothing')
    check(admin.call('admin/content/delete',{'id':second})[0]==200,'Admin removes content')
    check(a.state()['clothing']==[],'Deletions persist')
    check('categoryStats' in admin.state() and 'growth' in admin.state(),'Admin analytics available')
    check(admin.call('admin/user/delete',{'id':admin.state()['user']['id']})[0]==400,'Admin self-deletion prevented')
    check(a.call('nonexistent',{})[0]==404,'Unknown actions return 404')
    with urllib.request.urlopen(BASE+'/') as r:check(r.status==200 and b'Closet Muse' in r.read(),'Website entry point served')
    for file in ['app.js','style.css','studio.svg','blouse.svg','jeans.svg','dress.svg','shoes.svg','bag.svg','necklace.svg','cardigan.svg','heels.svg']:
        with urllib.request.urlopen(BASE+'/assets/'+file) as r:check(r.status==200,'Asset '+file)
finally:
    for uid in created:
        status,_=admin.call('admin/user/delete',{'id':uid})
        print('CLEANUP account',uid,status)
print(f'\n{checks} checks passed.')
