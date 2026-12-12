"""Build the public browser sandbox without packaging the Java database or user uploads."""
from pathlib import Path
import shutil, sys
base = Path(__file__).resolve().parent
web = base.parent / 'src/main/webapp'
out = Path(sys.argv[1])
out.mkdir(parents=True,exist_ok=True)
shutil.copytree(web/'assets',out/'assets',dirs_exist_ok=True)
(out/'.nojekyll').touch()
html = (web/'index.html').read_text().replace('/assets/', 'assets/')
html = html.replace('<script src=', '<script defer src="demo.js"></script><script src=')
(out/'index.html').write_text(html.replace('Closet Muse','Closet Queen'))
js = (web/'assets/app.js').read_text().replace('/assets/', 'assets/')
js = js[:js.index("async function api(")] + "const api = demoApi;\n" + js[js.index("async function boot("):]
js = js.replace('<div class="demo">','<div class="demo"><button class="btn secondary" type="button" data-reset-demo>Reset demo</button>')
js = js.replace('EXPLORE THE COLLEGE PROJECT','LOCAL DEMO · CHANGES STAY IN THIS BROWSER').replace('YOUR PERSONAL STYLE STUDIO','BROWSER DEMO · USE SAMPLE DETAILS ONLY').replace('Closet Muse','Closet Queen')
(out/'assets/app.js').write_text(js)
(out/'demo.js').write_text((base/'store.js').read_text()+'\nconst seed = '+(base/'seed.json').read_text()+';\n'+(base/'studio.js').read_text())
