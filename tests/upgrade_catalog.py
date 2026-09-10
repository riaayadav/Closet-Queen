from pathlib import Path
p=Path('src/main/webapp/assets/app.js')
s=p.read_text(encoding='utf-8')
def replace(old,new):
 global s
 assert old in s,old[:80]
 s=s.replace(old,new)
replace("['collection','spark','Dress collection']","['collection','spark','Clothing collection']")
replace("['collection','grid','Dress collection']","['collection','grid','Photo library']")
replace("dressPhotos.map(d=>", "photoLibrary().map(d=>")
replace("dressPhotos.find(d=>d.key===id)", "photoLibrary().find(d=>d.key===id)")
replace("clothingForm({...d,category_id:","clothingForm({...d,id:0,category_id:")
replace("category_id:labels('category').find(l=>l.name==='Dresses')?.id,season_id:labels('season').find(l=>l.name==='Summer')?.id", "category_id:d.category_id||labels('category').find(l=>l.name==='Dresses')?.id,season_id:d.season_id||labels('season').find(l=>l.name==='Summer')?.id")
replace("case'detail-edit':", "case'add-catalog':catalogForm();break;case'edit-catalog':catalogForm(state.catalog.find(c=>c.id==id));break;case'delete-catalog':confirmAction('Remove this collection picture?','Clients will no longer see it in the collection. Pieces already saved in personal closets will keep their pictures.','admin/catalog/delete',id);break;case'detail-edit':")
start=s.index('function collection(){')
end=s.index('\nfunction dressDetails',start)
s=s[:start]+'''function collection(){const admin=state.user.role==='ADMIN';return heading(admin?'The studio photo library':'The clothing collection',admin?'Upload clothes, write captions, and share inspiration with every client.':'Pick a picture, add a caption, make it yours.',admin?button('Add clothing picture','add-catalog','','','plus'):button('Upload my own','add-clothing','','secondary','plus'))+`<div class="collection-intro"><div><span class="eyebrow">CURATED WITH A LITTLE LOVE</span><h2>${admin?'Your collection. Their next favorite look.':'A little inspiration. Endless possibilities.'}</h2><p>${admin?'Add dresses, tops, shoes, and more. Published pieces appear in the client collection immediately.':'Use a collection photo to start a piece, then personalize its details in your closet.'}</p></div><div class="sticker-cluster" aria-hidden="true"><span class="paper-sticker">♡ wear what<br>makes you happy</span><span class="flower-sticker">✿</span></div></div><div class="dress-grid">${photoLibrary().map(d=>dressCard(d)).join('')||empty('Your collection is waiting','New clothing photos will appear here.',admin?button('Add clothing picture','add-catalog'):'')}</div><p class="collection-footnote">Includes AI-created sample dress photos. Your own uploaded clothing pictures are welcome too.</p>`}
''' +s[end:]
replace("button('Preview dress','preview-dress',d.key,'secondary','search')", "button('Edit piece','edit-catalog',d.id,'secondary','edit')+ib('trash','delete-catalog',d.id,'Remove collection picture')")
replace("${esc(d.color)} / THE MUSE EDIT", "${esc(d.color)} / ${esc(d.category||'THE MUSE EDIT')}")
extra='''
function photoLibrary(){return (state?.catalog||dressPhotos).map(d=>({...d,key:d.key||'catalog-'+d.id}))}
function catalogForm(c={}){
 clothingForm({...c,id:0});
 const form=$('form',modal);form.dataset.endpoint='admin/catalog/save';$('input[name="id"]',form).value=c.id||0;
 $('.modal-head h2',modal).textContent=c.id?'Edit collection piece':'Add a clothing picture';
 $('#f-notes',form)?.closest('.field').remove();
 $('button[type="submit"]',form).textContent=c.id?'Save collection piece':'Publish to collection';
}
'''
replace('\nboot();','\n'+extra+'\nboot();')
p.write_text(s,encoding='utf-8')
print('Admin shared photo library integrated.')
