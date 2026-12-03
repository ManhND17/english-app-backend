"""Compile a standalone experiment against the exact Maven test classpath in the scratch archive."""
from pathlib import Path
import os,subprocess,sys,xml.etree.ElementTree as ET
tree=Path(sys.argv[1]).resolve();src=Path(sys.argv[2]).resolve();clazz=sys.argv[3]
report=next((tree/'target/surefire-reports').glob('TEST-*AdaptiveEvaluationServiceTest.xml'))
cp=ET.parse(report).find(".//property[@name='java.class.path']").get('value')
build=tree.parent/'probe-classes';build.mkdir(exist_ok=True)
jdk=Path(os.environ['BENCH_JDK'])/'bin'
subprocess.run([str(jdk/'javac'),'-proc:none','-encoding','UTF-8','-cp',cp,'-d',str(build),str(src)],cwd=tree,check=True)
subprocess.run([str(jdk/'java'),'-Xmx192m','-cp',str(build)+os.pathsep+cp,clazz,*sys.argv[4:]],cwd=tree,check=True)
