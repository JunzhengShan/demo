"""Build a local demo runtime or generate SQL for the isolated Maven integration suite."""

import argparse
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import tempfile
from zipfile import ZIP_DEFLATED, ZipFile

ROOT=Path(__file__).resolve().parents[1]
LOCAL=ROOT/'.demo-local'
LEXER=re.compile(r"""--[^\r\n]*|/\*.*?\*/|'(?:''|\\.|[^'\\])*'|"(?:""|\\.|[^"\\])*"|`[^`]*`|;""",re.S)
STEMS=('01_schema.sql','02_initial_data.sql')


def scripts():
    sql=ROOT/'sql'
    migrations=sorted((sql/'migrations').glob('V*.sql'))
    expected=[f'V{version:03}' for version in range(2,13)]
    if [path.name.split('__',1)[0] for path in migrations]!=expected:
        raise RuntimeError('Expected exactly migrations V002 through V012.')
    return [*(sql/name for name in STEMS),*migrations]


def statements(path):
    text=path.read_text(encoding='utf-8-sig')
    text=LEXER.sub(lambda token: ' ' if token[0].startswith(('--','/*')) else token[0],text)
    start=0
    for token in LEXER.finditer(text):
        if token[0]==';':
            sql=text[start:token.start()].strip()
            if sql:
                yield sql
            start=token.end()
    if text[start:].strip():
        raise RuntimeError(f'Incomplete SQL statement in {path.name}')


def plan():
    result=[]
    for path in scripts():
        for sql in statements(path):
            if sql not in ('START TRANSACTION','COMMIT','USE `animal_rescue_system`','SET NAMES utf8mb4'):
                if not re.match(r'^(CREATE TABLE|ALTER TABLE|INSERT INTO)\b',sql,re.I):
                    raise RuntimeError(f'Unsupported automatic schema statement in {path.name}')
            result.append({'file':path.name,'sql':sql})
    return result


def command(name,java_home=None):
    suffix='.exe' if os.name=='nt' else ''
    if java_home:
        return str(Path(java_home)/'bin'/f'{name}{suffix}')
    result=shutil.which(name)
    if not result:
        raise SystemExit(f'Cannot find {name}. Install a JDK 17 and configure JAVA_HOME or PATH.')
    return result


def demo(how,java_home,maven):
    app=LOCAL/'windows'
    if (app/'local/running.json').exists():
        raise SystemExit('Stop the local demo with launch.ps1 -Action Stop before replacing its JAR.')
    if how:
        env=dict(os.environ)
        if java_home:
            env['JAVA_HOME']=str(Path(java_home))
        subprocess.run([maven,'-B','-ntp','-DskipTests','package'],cwd=ROOT,env=env,check=True)
    built=[path for path in (ROOT/'target').glob('*.jar')
           if not path.name.endswith(('-sources.jar','-javadoc.jar','-tests.jar'))]
    if len(built)!=1:
        raise SystemExit('Expected one application JAR in target/. Run mvn clean package -DskipTests first.')
    required=('mysql-connector-j-','jackson-core-','jackson-databind-','jackson-annotations-')
    original=ROOT/'tools/demo'
    with tempfile.TemporaryDirectory(prefix='ar-java-tools-') as temp:
        work=Path(temp)
        libs=work/'libs'
        classes=work/'classes'
        libs.mkdir()
        classes.mkdir()
        with ZipFile(built[0]) as jar:
            for prefix in required:
                names=[n for n in jar.namelist() if n.startswith('BOOT-INF/lib/'+prefix) and n.endswith('.jar')]
                if len(names)!=1:
                    raise RuntimeError(f'Unexpected runtime dependency for {prefix}')
                name=names[0]
                (libs/Path(name).name).write_bytes(jar.read(name))
        subprocess.run([command('javac',java_home),'-encoding','UTF-8','--release','17','-cp',str(libs/'*'),
                     '-d',str(classes),str(original/'PackageDatabase.java'),str(original/'PackageSeed.java')],check=True)
        with ZipFile(libs/'package-tools.jar','w',compression=ZIP_DEFLATED) as jar:
            for path in sorted(classes.glob('*.class')):
                jar.write(path,path.name)
        target=app/'tools'
        target.mkdir(parents=True,exist_ok=True)
        (app/'config').mkdir(exist_ok=True)
        for prefix in required:
            for previous in target.glob(prefix+'*.jar'):
                if not (libs/previous.name).exists():
                    previous.unlink()
        for path in libs.glob('*.jar'):
            shutil.copyfile(path,target/path.name)
        (target/'schema-plan.json').write_text(json.dumps(plan(),ensure_ascii=False)+'\n',encoding='utf-8')
        (app/'launch.ps1').write_text((original/'launch.ps1').read_text(encoding='utf-8-sig'),encoding='utf-8-sig')
        shutil.copyfile(built[0],app/'animal-rescue-system.jar')
        shutil.copyfile(original/'ReadBackupConfig.java',target/'ReadBackupConfig.java')
        shutil.copyfile(ROOT/'config/demo-defaults.json',app/'config/defaults.json')
        shutil.copyfile(ROOT/'src/main/resources/static/assets/rescue-hero.png',target/'animal-demo.png')
    print('Prepared '+str(app/'launch.ps1'))


def test_sql():
    schema='animal_rescue_system_d2_test_20261201'
    user="'animal_rescue_d2_test'@'127.0.0.1'"
    path=LOCAL/'init-integration-test.sql'
    LOCAL.mkdir(exist_ok=True)
    files=[f'CREATE DATABASE `{schema}` CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;',
           f'USE `{schema}`;']
    files.extend(entry['sql'].replace('`animal_rescue_system`',f'`{schema}`')+';' for entry in plan())
    files.extend((f'CREATE USER {user} IDENTIFIED BY RANDOM PASSWORD;',
                  f'GRANT SELECT, INSERT, UPDATE, DELETE ON `{schema}`.* TO {user};'))
    for fixture in ('integration-triggers.sql','donation-test-trigger.sql','stocktake-test-trigger.sql'):
        files.append((ROOT/'tools/demo'/fixture).read_text(encoding='utf-8').strip())
    path.write_text('\n\n'.join(files)+'\n',encoding='utf-8')
    print('Generated '+str(path))


if __name__=='__main__':
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('action',choices=('demo','test-sql'))
    parser.add_argument('--build',action='store_true')
    parser.add_argument('--maven',default=shutil.which('mvn') or 'mvn')
    parser.add_argument('--java-home',default=os.environ.get('JAVA_HOME'))
    args=parser.parse_args()
    if args.action=='demo':
        demo(args.build,args.java_home,args.maven)
    else:
        test_sql()

