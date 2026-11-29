"""Build compact public Atlas reference; never accepts account/inventory data."""
import json, pathlib, sys, time

def func(f):
    return {k:f[k] for k in ("funcType","funcTargetType","funcTargetTeam","svals","functvals","funcquestTvals","funcGroup","buffs") if k in f}

def skill(s):
    return {**{k:s[k] for k in ("id","num","name","card","icon","detail") if k in s},
            "functions":[func(f) for f in s.get("functions",[])]}

def load(path):
    p=pathlib.Path(path)
    if p.stat().st_size>180_000_000: raise ValueError("reference too large")
    data=json.loads(p.read_text(encoding="utf-8"))
    if not isinstance(data,list): raise ValueError("expected public list")
    return data

def main(svt,eq,out):
    servants=[]
    for x in load(svt):
        if x.get("type") not in ("normal","heroine"): continue
        y={k:x[k] for k in ("id","name","className","attribute","cost","atkBase","atkGrowth") if k in x}
        y["portrait"]=next(iter((x.get("extraAssets") or {}).get("faces",{}).get("ascension",{}).values()),"")
        y["skills"]=[skill(s) for s in x.get("skills",[])]
        y["noblePhantasms"]=[skill(s) for s in x.get("noblePhantasms",[])]
        servants.append(y)
    equipment=[]
    for x in load(eq):
        if x.get("type")!="servantEquip": continue
        e={k:x[k] for k in ("id","name","cost","atkBase","atkGrowth") if k in x}
        e["portrait"]=next(iter((x.get("extraAssets") or {}).get("faces",{}).get("ascension",{}).values()),"")
        equipment.append(e)
    if not (100<=len(servants)<=1500 and 100<=len(equipment)<=10000):
        raise ValueError("unexpected catalog size")
    raw=json.dumps({"version":1,"generated":int(time.time()),"servants":servants,"equipment":equipment},ensure_ascii=False,separators=(",",":"))
    if len(raw.encode())>45_000_000: raise ValueError("compact reference too large")
    pathlib.Path(out).write_text(raw,encoding="utf-8")
    print("reference",len(servants),len(equipment),len(raw.encode()))

if __name__=="__main__": main(*sys.argv[1:])
