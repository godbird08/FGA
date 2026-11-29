"""Build compact public Atlas reference; never accepts account/inventory data."""
import json, pathlib, sys, time

def func(f):
    return {k:f[k] for k in ("funcType","funcTargetType","funcTargetTeam","svals","functvals","funcquestTvals","funcGroup","buffs") if k in f}

def skill(s):
    return {**{k:s[k] for k in ("id","num","name","card","icon","detail","npGain","npDistribution","coolDown") if k in s},
            "functions":[func(f) for f in s.get("functions",[])]}

def ce_skill(s):
    keys=("id","num","type","priority","condQuestId","condQuestPhase","condLv","condLimitCount","actIndividuality","extraPassive","skillAdd")
    binding_keys=("svtId","num","condLimitCount","condQuestId","condQuestPhase","condLv","eventId","releaseConditions","script")
    return {**{k:s[k] for k in keys if k in s},
            "skillSvts":[{k:b[k] for k in binding_keys if k in b} for b in s.get("skillSvts",[])],
            "functions":[func(f) for f in s.get("functions",[])]}

def load(path):
    p=pathlib.Path(path)
    if p.stat().st_size>180_000_000: raise ValueError("reference too large")
    data=json.loads(p.read_text(encoding="utf-8"))
    if not isinstance(data,list): raise ValueError("expected public list")
    return data

def class_reference(rates,relations):
    def read_map(path):
        p=pathlib.Path(path)
        if p.stat().st_size>2_000_000: raise ValueError("class reference too large")
        d=json.loads(p.read_text(encoding="utf-8"))
        if not isinstance(d,dict): raise ValueError("expected class reference map")
        return d
    ar={k:v for k,v in read_map(rates).items() if type(v) is int and 100<=v<=2000}
    rel={k:{e:v for e,v in row.items() if type(v) is int and 0<=v<=5000}
         for k,row in read_map(relations).items() if isinstance(row,dict)}
    if ar.get("saber")!=1000 or rel.get("saber",{}).get("lancer")!=2000 or rel.get("berserker",{}).get("foreigner")!=500:
        raise ValueError("unexpected class reference schema")
    return {"attack":ar,"relation":rel}

def main(svt,eq,out,rates=None,relations=None,mystic=None):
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
        e["skills"]=[ce_skill(s) for s in x.get("skills",[])]
        equipment.append(e)
    if not (100<=len(servants)<=1500 and 100<=len(equipment)<=10000):
        raise ValueError("unexpected catalog size")
    data={"version":1,"generated":int(time.time()),"servants":servants,"equipment":equipment}
    if rates and relations:
        data["classes"]=class_reference(rates,relations)
        print("class reference",len(data["classes"]["attack"]),len(data["classes"]["relation"]))
    if mystic:
        data["mysticCodes"]=[{**{k:x[k] for k in ("id","name","maxLv")}, "skills":[skill(s) for s in x.get("skills",[])]} for x in load(mystic)]
        if len(data["mysticCodes"])<10: raise ValueError("missing mystic codes")
    raw=json.dumps(data,ensure_ascii=False,separators=(",",":"))
    if len(raw.encode())>45_000_000: raise ValueError("compact reference too large")
    pathlib.Path(out).write_text(raw,encoding="utf-8")
    print("reference",len(servants),len(equipment),len(raw.encode()))

if __name__=="__main__": main(*sys.argv[1:])
