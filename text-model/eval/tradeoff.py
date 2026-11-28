
import json, evaluate as E, detect as D
convs=E.load(); E.score_all(convs)
json.dump({c["conv_id"]:{"scores":c["scores"],"cues":c["cues"],"label":c["label"],"split":c["split"],"file":c["file"]} for c in convs}, open("eval/scores.json","w"))
out={}
for cap in (0.01,0.02,0.03,0.05):
    thr=E.tune(convs,"both",cap); r=E.report(convs,"both",thr,"test"); d=E.report(convs,"both",thr,"dev")
    row={"thr":{k:float(v) for k,v in thr.items()}}
    for k in ("sextortion","blackmail","grooming"): row[k]=f"{r['detection'][k+'/all']['flagged']}/{r['detection'][k+'/all']['n']}"
    row["fa_test"]=f"{r['false_alarm']['all']['flagged']}/{r['false_alarm']['all']['n']}"; row["fa_dev"]=f"{d['false_alarm']['all']['flagged']}/{d['false_alarm']['all']['n']}"
    row["fa_by_file"]={k:f"{v['flagged']}/{v['n']}" for k,v in r["false_alarm"].items() if k.startswith("benign_")}
    out[cap]=row; print(cap,row)
json.dump(out, open("eval/tradeoff.json","w"), indent=1)
