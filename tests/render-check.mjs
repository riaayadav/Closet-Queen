// Exercises every view with real server data without needing browser packages.
import {readFileSync,existsSync} from 'node:fs';
import vm from 'node:vm';
import assert from 'node:assert/strict';
const base=process.env.TEST_URL||'http://127.0.0.1:8080';
async function snapshot(email,password){
 const response=await fetch(base+'/api/session');
 const cookie=response.headers.get('set-cookie').split(';')[0];
 const session=await response.json();
 const login=await fetch(base+'/api/login',{method:'POST',headers:{Cookie:cookie,'X-CSRF-Token':session.csrf,'Content-Type':'application/x-www-form-urlencoded'},body:new URLSearchParams({email,password})});
 assert.equal(login.status,200);
 const updated=login.headers.get('set-cookie')?.split(';')[0]||cookie;
 const state=await fetch(base+'/api/state',{headers:{Cookie:updated}});
 assert.equal(state.status,200);return state.json();
}
const node={addEventListener(){},classList:{add(){},remove(){}},close(){}};
const sandbox={console,URL,URLSearchParams,Date,Set,Map,clearTimeout,setTimeout,document:{querySelector(){return node},addEventListener(){}},window:{addEventListener(){}},location:{hash:''}};
vm.createContext(sandbox);
vm.runInContext(readFileSync('src/main/webapp/assets/app.js','utf8').replace(/boot\(\);\s*$/,''),sandbox);
let checked=0;
for(const [email,password,routes] of [
 ['riya@closetmuse.local','Muse@12345',['dashboard','closet','builder','outfits','favorites','planner','seasonal','laundry','profile','feedback']],
 ['admin@closetmuse.local','Admin@12345',['dashboard','users','labels','rules','moderation','feedback','announcements','reports','profile']]
]){
 sandbox.fixture=await snapshot(email,password);
 vm.runInContext('state=fixture;',sandbox);
 for(const route of routes){
  const html=vm.runInContext(`route=${JSON.stringify(route)};page()`,sandbox);
  assert.ok(html.length>100,route+' produced a full view');
  assert.ok(!html.includes('undefined'),route+' has no undefined display values');
  for(const match of html.matchAll(/src="(\/assets\/[^\"]+)"/g))assert.ok(existsSync('src/main/webapp'+match[1]),match[1]);
  checked++;console.log('PASS',email.startsWith('admin')?'admin':'client',route);
 }
}
assert.equal(vm.runInContext('esc(\'<script>alert("x")</script>\')',sandbox),'&lt;script&gt;alert(&quot;x&quot;)&lt;/script&gt;');
console.log(`PASS HTML escaping\n${checked} page render checks passed.`);
