#!/usr/bin/env python3
"""Export the Gift Buying Space dataset (listgifts action output) to gift-data.json.

Usage: export_data.py <listgifts-response.json> <out.json>
The Space is canonical; this script only reshapes its data. The Space's read
actions do not expose the reserve pool or snoozed cards, so those sections are
exported empty (v1 limitation, recorded in SPEC.md). Product kind is derived
from the card name with the keyword table below — the Space itself derives
kinds from names the same way for its already-has records.
"""
import json, sys
from datetime import datetime, timezone

PEOPLE = [
    ("sean", "Sean"), ("paige", "Paige"), ("norma", "Norma"), ("claude", "Claude"),
    ("chantal", "Chantal"), ("dom", "Dom"), ("sydney", "Sydney"), ("aspen", "Aspen"),
]

KIND_RULES = [
    ("weighted blanket", "blanket"), ("blanket", "blanket"),
    ("gift card", "gift card"), ("egift", "gift card"),
    ("lego", "lego"), ("spoon", "adaptive dining"), ("fork", "adaptive dining"),
    ("cutlery", "adaptive dining"), ("hearlink", "hearing accessory"),
    ("hearing", "hearing accessory"), ("socks", "socks"), ("toque", "toque"),
    ("markers", "art supplies"), ("jump starter", "jump starter"),
    ("charging dock", "charger"), ("charger", "charger"),
    ("workshop", "experience"), ("class for", "experience"),
    ("console", "game console"), ("robot", "robot"), ("leotard", "leotard"),
    ("hauler truck", "toy truck"), ("book", "book"), ("spoon", "adaptive dining"),
]

def derive_kind(name: str) -> str:
    low = name.lower()
    for needle, kind in KIND_RULES:
        if needle in low:
            return kind
    return "gift"

def main() -> int:
    src = json.load(open(sys.argv[1]))
    data = src["data"]
    notes = {p["person_key"]: p.get("note") for p in data.get("taste_profiles", [])}
    people = [{"key": k, "name": n, "taste_note": notes.get(k)} for k, n in PEOPLE]
    gifts = []
    for g in data["gifts"]:
        gifts.append({
            "id": g["id"], "person_key": g["person_key"], "name": g["name"],
            "kind": derive_kind(g["name"]), "brand": None,
            "price_cents": g["price_cents"],
            "regular_price_cents": g["regular_price_cents"],
            "retailer": g["retailer"], "buy_url": g["buy_url"],
            "image_url": g["image_url"], "image_key": g["image_key"],
            "status": g["status"], "why": g["why"],
            "sale_note": g["sale_note"], "is_planned": g["is_planned"],
            "is_custom": g["is_custom"],
        })
    out = {
        "exported_at": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "people": people, "gifts": gifts,
        "reserves": {k: [] for k, _ in PEOPLE},
        "snoozed": [],
        "already_has": data.get("already_has", []),
    }
    with open(sys.argv[2], "w") as f:
        json.dump(out, f, indent=1, ensure_ascii=False)
    print(f"people={len(people)} gifts={len(gifts)}")
    return 0

if __name__ == "__main__":
    raise SystemExit(main())
