"""Regenerate the runnable UML examples from the reviewed reference extraction."""

from pathlib import Path
import json

ROOT = Path(__file__).resolve().parents[1]
FIXTURES = json.loads((ROOT / "references/extracted/requirements.json").read_text(encoding="utf-8"))["fixtures"]
OUT = ROOT / "examples/uml"
OUT.mkdir(parents=True, exist_ok=True)


def write(filename, tool, spec):
    spec = {"name": spec.pop("name"), "output": "", "fontSize": 16, "scale": 2, **spec}
    (OUT / f"{filename}.json").write_text(
        json.dumps({"tool": tool, "spec": spec}, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
    )


def connection(id, source, target, kind, name="", points=None, label=None, **extra):
    return {"id": id, "from": source, "to": target, "kind": kind, "name": name,
            **({"points": points} if points else {}), **({"labelX": label[0], "labelY": label[1]} if label else {}), **extra}


bank = FIXTURES["bankMaintenance"]
original = bank["specification"]
bank_spec = {
    "useCaseId": "bank-maintenance", "description": original["description"],
    "actors": ["Auxiliar Administrativo"], "preconditions": original["preconditions"],
    "businessRules": [r["summary"] for r in original["businessRules"]],
    "basicFlows": [{"id": f["id"], "name": f["name"],
                    "steps": [{"id": s["id"], "text": s["summary"]} for s in f["steps"]]} for f in original["basicFlows"]],
    "alternativeFlows": [{"id": a["id"], "name": a["name"],
                          "originStepIds": [o["stepId"] for o in a["origins"] if o.get("stepId")],
                          "originPhase": "; ".join(o.get("description", "") for o in a["origins"] if not o.get("stepId")),
                          "steps": [s["summary"] for s in a["steps"]],
                          "outcome": "; ".join(o.get("description", o["kind"]) for o in a["outcomes"]),
                          **({"returnStepId": next(o["stepId"] for o in a["outcomes"] if o.get("stepId"))}
                             if any(o.get("stepId") for o in a["outcomes"]) else {})} for a in original["alternativeFlows"]],
    "postconditions": [{"outcome": p["outcome"], "text": p["summary"]} for p in original["postconditions"]],
    "tables": original["tables"],
    "interfaces": [{"name": i["name"], "fields": i.get("fields", []), "controls": i["controls"],
                    "reference": "BANK, página " + ", ".join(str(p) for p in i["evidence"][0]["pages"])} for i in original["interfaces"]]
}
write("usecase-banks", "createUseCaseModel", {
    "name": "Caso de uso: Mantenimiento de Bancos", "width": 1180, "height": 700,
    "nodes": [
        {"id": "bank-clerk", "name": "Auxiliar Administrativo", "kind": "actor", "x": 60, "y": 280, "w": 230},
        {"id": "bank-maintenance", "name": "Mantenimiento de Bancos", "kind": "usecase", "x": 360, "y": 300, "w": 320, "h": 100},
        {"id": "bank-new", "name": "Nuevo Banco", "kind": "usecase", "x": 870, "y": 110, "w": 240, "h": 85},
        {"id": "bank-edit", "name": "Modificar Banco", "kind": "usecase", "x": 870, "y": 305, "w": 240, "h": 85},
        {"id": "bank-delete", "name": "Eliminar Banco", "kind": "usecase", "x": 870, "y": 520, "w": 240, "h": 85}
    ],
    "edges": [
        connection("participates", "bank-clerk", "bank-maintenance", "association"),
        connection("new-extends", "bank-new", "bank-maintenance", "extend", points=[[870, 170], [660, 315]], label=[715, 190]),
        connection("edit-extends", "bank-edit", "bank-maintenance", "extend", points=[[870, 347], [680, 347]], label=[725, 315]),
        connection("delete-extends", "bank-delete", "bank-maintenance", "extend", points=[[870, 545], [650, 385]], label=[715, 485])
    ], "specifications": [bank_spec]
})

classes = FIXTURES["articleClasses"]
positions = {"articles": (70, 100, 520), "new-article": (850, 100, 580), "edit-article": (1550, 100, 620),
             "connection": (70, 900, 1180), "delete-article": (1550, 900, 620)}
class_nodes = []
for c in classes["classes"]:
    x, y, w = positions[c["id"]]
    class_nodes.append({"id": c["id"], "name": c["name"], "kind": "class", "x": x, "y": y, "w": w,
                        "attributes": [{k: a[k] for k in ("name", "type", "visibility")} for a in c["attributes"]],
                        "operations": [{k: o[k] for k in ("name", "visibility", "parameters", "returnType")} for o in c["operations"]]})
routes = [
    ([[590, 230], [850, 230]], [635, 195]),
    ([[590, 450], [700, 450], [700, 740], [1510, 740], [1510, 340], [1550, 340]], [1050, 705]),
    ([[590, 500], [650, 500], [650, 820], [1510, 820], [1510, 1040], [1550, 1040]], [1050, 785]),
    ([[330, 549], [330, 900]], [350, 715]),
    ([[1140, 595], [1140, 690], [820, 690], [820, 900]], [840, 650]),
    ([[1550, 560], [1470, 560], [1470, 870], [1250, 870], [1250, 1020]], [1270, 835]),
    ([[1550, 1110], [1250, 1110]], [1310, 1070])
]
class_edges = []
for i, (r, (points, label)) in enumerate(zip(classes["relationships"], routes), 1):
    extra = {k: r[k] for k in ("sourceMultiplicity", "targetMultiplicity") if k in r}
    class_edges.append(connection(f"class-r{i}", r["sourceId"], r["targetId"], r["type"].lower(), r["name"], points, label, **extra))
write("class-articles", "createClassDiagram", {"name": "Diagrama de Clases - Mantenimiento de Artículos", "width": 2250, "height": 1340,
      "nodes": class_nodes, "edges": class_edges})

seq = FIXTURES["supplierSequences"]
for view in seq["views"]:
    nodes = [{"id": p["id"], "name": p["label"], "kind": "actor" if p["kind"] == "actor" else "lifeline"} for p in seq["participants"]]
    edges = [connection(m["id"], m["sourceId"], m["targetId"], m["type"], m["label"], number=m["number"]) for m in view["messages"]]
    order_by_number = {m["number"]: m["order"] for m in view["messages"]}
    activations = [{"id": f"bar-{i}", "participantId": a["participantId"],
                    "start": order_by_number[a["nearStartMessageNumber"]], "end": order_by_number[a["nearEndMessageNumber"]]}
                   for i, a in enumerate(view["activationObservations"]["spans"], 1)]
    activations.append({"id": "actor-execution", "participantId": "actor", "start": 1, "end": len(edges)})
    write(view["id"], "createSequenceDiagram", {"name": view["name"], "width": 2280, "nodes": nodes, "edges": edges, "activations": activations})

air = next(a for a in FIXTURES["activities"] if a["id"] == "airline")
air_rows = {"start": 0, "request": 1, "check": 1, "details": 1, "options": 2, "select": 2, "fork": 3,
            "request-payment": 4, "reserve": 4, "pay": 5, "confirm": 5, "join": 6, "ticket": 7, "end": 8}
air_nodes = [{"id": n["id"], "name": n["label"], "kind": "final" if n["kind"] == "activityFinal" else n["kind"],
              "partitionId": n["partitionId"], "row": air_rows[n["id"]]} for n in air["nodes"]]
for n in air_nodes:
    if n["id"] in ("request-payment", "reserve"):
        n.update(x=450 if n["id"] == "request-payment" else 650, w=170)
write("activity-airline", "createActivityDiagram", {"name": "Diagrama de Actividades - Reserva de Pasajes", "partitions": air["partitions"],
      "nodes": air_nodes, "edges": [connection(f["id"], f["sourceId"], f["targetId"], "controlFlow") for f in air["flows"]]})

pos = next(a for a in FIXTURES["activities"] if a["id"] == "pos-sale")
pos_rows = {"start": 0, "scan": 1, "quantity": 2, "subtotal": 2, "stock": 3, "stock-error": 4, "total": 4,
            "request-payment": 5, "pay": 5, "record-payment": 6, "cancel": 6, "end-cancel": 7,
            "approved": 7, "reject": 8, "record-sale": 9, "inventory": 10, "receipt": 11, "deliver": 11, "end-success": 12}
pos_nodes = [{"id": n["id"], "name": n["label"], "kind": "final" if n["kind"] == "activityFinal" else n["kind"],
              "partitionId": n["partitionId"], "row": pos_rows[n["id"]]} for n in pos["nodes"]]
for n in pos_nodes:
    if n["id"] == "stock-error": n.update(x=510, w=190)
    if n["id"] == "total": n.update(x=750, w=180)
pos_edges = []
for f in pos["flows"]:
    points = label = None
    pair = (f["sourceId"], f["targetId"])
    if pair == ("stock", "stock-error"): points, label = [[610,570],[560,570],[560,645]], [510,590]
    if pair == ("stock", "total"): points, label = [[850,570],[870,570],[870,645]], [878,585]
    if pair == ("stock-error", "cancel"): points = [[510,687],[470,687],[470,929],[390,929]]
    if pair == ("approved", "reject"): points, label = [[610,1070],[560,1070],[560,1187],[610,1187]], [510,1095]
    if pair == ("approved", "record-sale"): points, label = [[850,1070],[910,1070],[910,1301],[850,1301]], [920,1080]
    if pair == ("reject", "request-payment"): points = [[730,1209],[730,1235],[480,1235],[480,801],[610,801]]
    pos_edges.append(connection(f["id"], *pair, "controlFlow", points=points, label=label, **({"guard":f["guard"]} if "guard" in f else {})))
write("activity-pos", "createActivityDiagram", {"name":"Diagrama de Actividades - Registrar una Venta POS", "laneWidth":460,
      "partitions":pos["partitions"], "nodes":pos_nodes, "edges":pos_edges})

relation_names = FIXTURES["useCaseRelationships"]
coords = {"order":(110,150),"urgent-order":(600,150),"track-order":(110,480),"validate":(450,480),"password":(940,380),"retina":(940,650)}
write("usecase-relationships", "createUseCaseModel", {"name":"Casos de Uso - Include, Extend y Generalización", "width":1280,"height":830,
      "nodes":[{"id":u["id"],"name":u["name"],"kind":"usecase","x":coords[u["id"]][0],"y":coords[u["id"]][1],"w":250,"h":90} for u in relation_names["useCases"]],
      "edges":[
          connection("include-order","order","validate","include",points=[[235,240],[450,510]],label=[305,310]),
          connection("include-track","track-order","validate","include",points=[[360,525],[450,525]],label=[340,575]),
          connection("extend-urgent","urgent-order","order","extend",points=[[600,195],[360,195]],label=[425,145]),
          connection("general-password","password","validate","generalization",points=[[940,425],[700,510]]),
          connection("general-retina","retina","validate","generalization",points=[[940,695],[700,540]])]})

write("sequence-lifecycle", "createSequenceDiagram", {"name":"Secuencia - Creación, Recursividad y Destrucción", "width":1440,
      "nodes":[{"id":"actor","name":"Usuario","kind":"actor"},{"id":"calc","name":": Calculadora","kind":"lifeline"},{"id":"worker","name":": Tarea","kind":"lifeline"}],
      "edges":[connection("start","actor","calc","call","Calcular interés",number="1"),
               connection("create","calc","worker","create","Crear tarea",number="1.1"),
               connection("async","calc","worker","async","Iniciar cálculo",number="1.2"),
               connection("recursive","calc","calc","call","calcularInterés()",number="1.3"),
               connection("reply","worker","calc","reply","Resultado",number="1.4"),
               connection("destroy","calc","worker","delete","Destroy",number="1.5"),
               connection("finish","calc","actor","reply","Interés calculado",number="2")],
      "activations":[{"id":"calc-main","participantId":"calc","start":1,"end":7},
                     {"id":"calc-recursive","participantId":"calc","start":4,"end":4,"depth":1},
                     {"id":"worker-execution","participantId":"worker","start":3,"end":6}]})

print(f"Wrote {len(list(OUT.glob('*.json')))} runnable examples to {OUT}")
