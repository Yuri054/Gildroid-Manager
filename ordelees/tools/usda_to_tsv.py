#!/usr/bin/env python3
"""Turn USDA FoodData Central CSV downloads into Ordelees' bundled food list.

Usage: usda_to_tsv.py OUT.tsv DIR [DIR ...]
Each DIR is an unzipped FoodData Central CSV download (SR Legacy, Survey/FNDDS,
Foundation). The output has one food per line, values per 100 g:

    source  name  kcal  protein  carbs  fat  fiber  sugar  sodium_mg  portions

portions is "label=grams" pairs joined by "|", e.g. "1 cup, chopped=125|1 medium=182".
"""
import csv
import os
import sys

csv.field_size_limit(1 << 24)

# FoodData Central nutrient ids
KCAL, KCAL_ATWATER_GEN, KCAL_ATWATER_SPEC, KJ = 1008, 2047, 2048, 1062
PROTEIN, FAT, CARBS, FIBER, SUGAR, SUGAR_NLEA, SODIUM = 1003, 1004, 1005, 1079, 2000, 1063, 1093
WANTED = {KCAL, KCAL_ATWATER_GEN, KCAL_ATWATER_SPEC, KJ, PROTEIN, FAT, CARBS, FIBER, SUGAR, SUGAR_NLEA, SODIUM}


def rows(d, name):
    p = os.path.join(d, name)
    if not os.path.exists(p):
        return
    with open(p, newline="", encoding="utf-8") as f:
        yield from csv.DictReader(f)


def num(s):
    try:
        return float(s)
    except (TypeError, ValueError):
        return None


def fmt(v):
    if v is None:
        return ""
    v = round(v, 1)
    return str(int(v)) if v == int(v) else str(v)


def clean(s):
    return " ".join((s or "").replace("\t", " ").split())


def main(out, dirs):
    foods = {}
    for d in dirs:
        units = {r["id"]: r["name"] for r in rows(d, "measure_unit.csv")}
        # Map this download's nutrient ids onto the ones above, by nutrient number
        # (FNDDS files use other ids for the same nutrients).
        by_nbr = {"208": KCAL, "203": PROTEIN, "204": FAT, "205": CARBS, "291": FIBER, "269": SUGAR, "307": SODIUM, "268": KJ}
        idmap = {}
        for r in rows(d, "nutrient.csv"):
            nbr = (r.get("nutrient_nbr") or "").split(".")[0]
            nid = int(float(r["id"]))
            if nid in WANTED:
                idmap[nid] = nid
            elif nbr in by_nbr:
                idmap[nid] = by_nbr[nbr]
        here = {}
        for r in rows(d, "food.csv"):
            kind = r.get("data_type", "")
            if kind not in ("sr_legacy_food", "survey_fndds_food", "foundation_food"):
                continue
            src = {"sr_legacy_food": "SR", "survey_fndds_food": "FNDDS", "foundation_food": "FF"}[kind]
            here[r["fdc_id"]] = {"src": src, "name": clean(r["description"]), "n": {}, "portions": []}
        for r in rows(d, "food_nutrient.csv"):
            f = here.get(r["fdc_id"])
            if f is None:
                continue
            nid = idmap.get(int(float(r["nutrient_id"])))
            if nid is not None:
                v = num(r["amount"])
                if v is not None:
                    f["n"][nid] = v
        for r in rows(d, "food_portion.csv"):
            f = here.get(r["fdc_id"])
            if f is None:
                continue
            g = num(r.get("gram_weight"))
            if not g or g <= 0:
                continue
            amount = num(r.get("amount"))
            unit = units.get(r.get("measure_unit_id", ""), "")
            if unit in ("undetermined", "unknown"):
                unit = ""
            desc = clean(r.get("portion_description"))
            mod = clean(r.get("modifier"))
            if desc and desc.lower() not in ("quantity not specified",):
                label = desc
            else:
                label = " ".join(x for x in (fmt(amount) if amount else "", unit, mod) if x)
            label = label.replace("|", "/").replace("=", "-")
            if label and len(f["portions"]) < 8:
                f["portions"].append((label, g))
        print(d, "files:", sorted(os.listdir(d)), file=sys.stderr)
        for name in ("food.csv", "food_nutrient.csv", "food_portion.csv"):
            print(d, name, [r for _, r in zip(range(2), rows(d, name))], file=sys.stderr)
        kinds = {}
        for r in rows(d, "food.csv"):
            kinds[r.get("data_type")] = kinds.get(r.get("data_type"), 0) + 1
        print(d, "kinds:", kinds, "kept:", len(here), "with energy:", sum(1 for f in here.values() if f["n"]), file=sys.stderr)
        foods.update(here)

    seen = set()
    n = 0
    with open(out, "w", encoding="utf-8") as o:
        for f in sorted(foods.values(), key=lambda f: (f["name"].lower(), f["src"])):
            nn = f["n"]
            kcal = nn.get(KCAL) or nn.get(KCAL_ATWATER_GEN) or nn.get(KCAL_ATWATER_SPEC)
            if kcal is None and nn.get(KJ):
                kcal = nn[KJ] / 4.184
            if kcal is None:
                continue
            key = f["name"].lower()
            if key in seen:
                continue
            seen.add(key)
            portions = "|".join(f"{l}={fmt(g)}" for l, g in f["portions"])
            sugar = nn.get(SUGAR, nn.get(SUGAR_NLEA))
            o.write("\t".join([
                f["src"], f["name"], fmt(kcal), fmt(nn.get(PROTEIN)), fmt(nn.get(CARBS)),
                fmt(nn.get(FAT)), fmt(nn.get(FIBER)), fmt(sugar), fmt(nn.get(SODIUM)), portions,
            ]) + "\n")
            n += 1
    print(f"{n} foods written to {out}", file=sys.stderr)


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2:])
