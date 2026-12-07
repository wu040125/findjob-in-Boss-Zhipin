"""检查拟公开源码与发布包，不读取或上传本机账号数据。"""
import argparse
import json
from pathlib import Path
import re
import subprocess
import zipfile

ROOT=Path(__file__).resolve().parents[1]
PRIVATE=re.compile(r'(^|/)(db|browser-data|cookies|captures|logs|\.local-runtime)(/|$)|\.(db(?:-wal|-shm)?|sqlite\w*|har|netlog|docx|pdf|log|pdb|exe|zip)$',re.I)
PERSONAL=[]
TOKEN=re.compile(r'sk-[a-zA-Z0-9]{24,}|gh[pousr]_[a-zA-Z0-9]{30,}|-----BEGIN (?:RSA |EC |OPENSSH )?PRIVATE KEY-----')
def inspect_text(name,data):
    text=data.decode('utf-8',errors='ignore')
    if any(term in text for term in PERSONAL) or TOKEN.search(text):
        raise ValueError('Personal content or credential pattern: '+name)
def source_files():
    return subprocess.check_output(['git','ls-files','-z'],cwd=ROOT).decode().split('\0')
def main():
    parser=argparse.ArgumentParser();parser.add_argument('--jar');parser.add_argument('--payload');parser.add_argument('--deny-text',action='append',default=[]);args=parser.parse_args()
    PERSONAL.extend(args.deny_text)
    files=list(filter(None,source_files()))
    if not files:raise ValueError('Stage the intended public files before checking')
    for name in files:
        if PRIVATE.search(name) or name=='.env' or name.startswith('.env.'):raise ValueError('Private artifact in source: '+name)
        if Path(name).suffix in {'.java','.cs','.ts','.tsx','.js','.json','.sql','.yaml','.yml','.md','.ps1','.py','.properties','.xml','.txt'}:inspect_text(name,(ROOT/name).read_bytes())
    defaults=json.loads((ROOT/'src/main/resources/defaults/page-config.json').read_text(encoding='utf-8'))
    config=defaults['boss_config'][0]
    assert config['keywords']=='[]' and config['city_code']=='' and config['expected_salary_min']==0
    assert defaults['boss_blacklist']==[] and defaults['ai']==[]
    if args.jar:
        with zipfile.ZipFile(args.jar) as jar:
            for name in jar.namelist():
                if PRIVATE.search(name):raise ValueError('Private artifact in JAR: '+name)
                if name.startswith('BOOT-INF/classes/') and name.endswith(('.json','.html','.js','.txt','.sql')):inspect_text(name,jar.read(name))
    if args.payload:
        with zipfile.ZipFile(args.payload) as payload:
            for name in payload.namelist():
                if name.startswith(('/','\\')) or '..' in Path(name).parts:raise ValueError('Invalid package path: '+name)
                if not name.startswith(('runtime/','node/','patchright-driver/')) and name not in {'app.jar','LICENSE','THIRD_PARTY_NOTICES.md','manifest.json'}:raise ValueError('Unexpected package content: '+name)
                if re.search(r'(^|/)(browser-data|cookies|db|logs)(/|$)|\.(db|har|netlog|docx|pdf|log)$',name,re.I):raise ValueError('Private package content: '+name)
    print('PRIVACY_CHECK_OK source_files='+str(len(files)))
if __name__=='__main__':main()
