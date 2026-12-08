"""对EXE在全新临时目录做无界面验收；不启动任务、浏览器或访问BOSS。"""
import argparse
from datetime import datetime,timedelta,timezone
import json
import os
import re
from pathlib import Path
import socket
import sqlite3
import subprocess
import tempfile
import time
from urllib.error import HTTPError,URLError
from urllib.request import Request,urlopen
import uuid

def main():
    parser=argparse.ArgumentParser();parser.add_argument('exe');args=parser.parse_args()
    exe=str(Path(args.exe).resolve());root=Path(tempfile.mkdtemp(prefix='boss-package-test-'));assets=root/'app';data=root/'test-data';data.mkdir()
    flags=getattr(subprocess,'CREATE_NO_WINDOW',0)
    subprocess.run([exe,'--extract-only',str(assets)],check=True,creationflags=flags,timeout=240)
    subprocess.run([exe,'--test-settings',str(root/'launcher-settings')],check=True,creationflags=flags,timeout=15)
    assert json.loads((root/'launcher-settings/settings.json').read_text())['dailyLimit']==37
    assert not list(assets.rglob('*.db')) and not list(assets.rglob('Cookies'))
    with socket.socket() as available:available.bind(('127.0.0.1',0));port=available.getsockname()[1]
    url='http://127.0.0.1:'+str(port);identity='package-smoke-'+uuid.uuid4().hex
    def api(path,method='GET',body=None,token=None,origin=None):
        headers={}
        if token:headers['X-Launcher-Token']=token
        if origin:headers['Origin']=origin
        raw=None if body is None else json.dumps(body).encode()
        if raw:headers['Content-Type']='application/json'
        try:
            with urlopen(Request(url+path,data=raw,headers=headers,method=method),timeout=5) as response:return response.status,json.load(response)
        except HTTPError as error:
            raw=error.read()
            try:body=json.loads(raw)
            except (ValueError,UnicodeError):body={'message':'non-JSON error response'}
            return error.code,body
    def boot(limit=None):
        env=dict(os.environ);env['PLAYWRIGHT_NODEJS_PATH']=str(assets/'node/node.exe');env.pop('JAVA_TOOL_OPTIONS',None)
        command=[str(assets/'runtime/bin/java.exe'),'-Dplaywright.cli.dir='+str(assets/'patchright-driver'),'-jar',str(assets/'app.jar'),'--server.port='+str(port),'--boss.install-id='+identity]
        if limit is not None:command.append('--boss.daily-limit='+str(limit))
        log=(root/('boot-'+str(time.time_ns())+'.log')).open('wb')
        process=subprocess.Popen(command,cwd=data,env=env,stdout=log,stderr=subprocess.STDOUT,creationflags=flags)
        for _ in range(100):
            if process.poll() is not None:raise AssertionError('Backend exited; logs: '+str(root))
            try:
                status=api('/api/app/status')[1]
                assert status['installationId']==identity and status['pid']==process.pid
                return process,log
            except (URLError,TimeoutError):time.sleep(.3)
        process.terminate();raise AssertionError('Backend startup timed out; logs: '+str(root))
    process=None;log=None
    try:
        process,log=boot(3)
        assert api('/api/app/status')[1]['version']=='2.2.2'
        # 必须从不含源码目录的实际EXE启动，验证页面和它引用的JS/CSS。
        assets_in_page=set()
        for path in ['/boss/','/boss','/boss.html','/index.html','/']:
            with urlopen(url+path,timeout=5) as response:
                assert response.status==200 and 'text/html' in response.headers.get('Content-Type','')
                html=response.read().decode('utf-8');assert 'BOSS' in html and 'Whitelabel' not in html
                assets_in_page.update(re.findall(r'(?:src|href)="([^"?#]+\.(?:js|css))',html))
        assert assets_in_page,'Frontend assets missing from page'
        for asset in assets_in_page:
            assert asset.startswith('/_next/'),asset
            with urlopen(url+asset,timeout=5) as response:
                kind=response.headers.get_content_type()
                assert response.status==200 and len(response.read())>0
                assert kind=='text/css' if asset.endswith('.css') else 'javascript' in kind
        assert api('/_next/missing.js')[0]==404
        assert api('/api/nonexistent')[0]==404
        state=api('/api/boss/workbench')[1]
        assert state['settings']=={'mode':'SEARCH_ONLY','requirementsConfirmed':False}
        assert state['quota']['limit']==3 and state['quota']['used']==0
        assert not state['session']['browserStarted'] and not state['task']['isRunning']
        assert api('/api/boss/list')[1]['total']==0
        token=(data/'.local-runtime/launcher-token').read_text().strip()
        assert api('/api/app/settings','PUT',{'dailyLimit':7},'incorrect')[0]==403
        assert api('/api/app/settings','PUT',{'dailyLimit':7},token,'https://example.test')[0]==403
        with sqlite3.connect(data/'db/getjobs.db') as db:
            assert db.execute("SELECT count(*) FROM cookie WHERE NULLIF(cookie_value,'') IS NOT NULL").fetchone()[0]==0
            assert db.execute('SELECT keywords,city_code FROM boss_config').fetchone()==('[]','')
            day=datetime.now(timezone(timedelta(hours=8))).date().isoformat()
            for i,result in enumerate(['CONFIRMED','UNKNOWN']):db.execute('INSERT INTO boss_delivery_ledger VALUES(?,?,?,?,?,?)',(str(i),'primary-boss-account',day,'fixture-job-'+str(i),result,day))
        assert api('/api/app/settings','PUT',{'dailyLimit':1},token)[0]==200
        used=api('/api/boss/workbench')[1]['quota'];assert used['used']==2 and used['remaining']==0
        assert api('/api/app/settings','PUT',{'dailyLimit':7},token)[0]==200
        assert api('/api/boss/workbench/external-usage','PUT',{'used':2})[0]==200
        assert api('/api/app/settings','PUT',{'dailyLimit':0},token)[0]==400
        assert api('/api/app/shutdown','POST',token=token)[0]==202
        assert process.wait(timeout=15)==0;log.close();process=None
        process,log=boot()
        used=api('/api/boss/workbench')[1]['quota'];assert used['limit']==7 and used['used']==4 and used['remaining']==3
        with sqlite3.connect(data/'db/getjobs.db') as db:assert db.execute('pragma integrity_check').fetchone()[0]=='ok'
        token=(data/'.local-runtime/launcher-token').read_text().strip();assert api('/api/app/shutdown','POST',token=token)[0]==202
        assert process.wait(timeout=15)==0
        print('PACKAGE_SMOKE_OK frontend_pages=true frontend_assets=true missing_paths_404=true extraction=true blank_data=true editable_limit=true restart_persistence=true no_browser=true')
        print('Test artifacts: '+str(root))
    finally:
        if process is not None and process.poll() is None:process.terminate();process.wait(timeout=10)
        if log is not None:log.close()
if __name__=='__main__':main()
