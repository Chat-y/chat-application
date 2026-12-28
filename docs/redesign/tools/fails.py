import sys,glob,xml.etree.ElementTree as E
def f(d):
    o={}
    for p in glob.glob(d+'/*.xml'):
        for c in E.parse(p).getroot().iter('testcase'):
            x=c.find('failure')
            if x is None: x=c.find('error')
            if x is not None: o[c.get('classname').split('.')[-1]+'.'+c.get('name')]=(x.get('message') or '')[:160].replace('\n',' ')
    return o
a=f(sys.argv[1]); b=f(sys.argv[2]) if len(sys.argv)>2 else {}
print(len(a),len(b)); [print('NEW',k,'|',v) for k,v in sorted(a.items()) if k not in b]; [print('GONE',k) for k in sorted(b) if k not in a]
