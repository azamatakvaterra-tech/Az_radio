#!/usr/bin/env python3
"""Скачивает самые популярные российские станции из Radio Browser по категориям
и сохраняет в app/src/main/assets/stations.json (запускается при сборке на GitHub)."""
import json
import os
import random
import re
import sys
import urllib.parse
import urllib.request

# Те же категории, что в приложении (Model.kt)
CATS = {
    "Все": [""],
    "Поп": ["pop"],
    "Рок": ["rock"],
    "Шансон": ["chanson"],
    "Ретро": ["retro", "oldies", "80s", "90s"],
    "Танцы": ["dance", "electronic", "house"],
    "Хип-хоп": ["hip hop", "rap"],
    "Джаз и блюз": ["jazz", "blues"],
    "Классика": ["classical"],
    "Релакс": ["chillout", "lounge", "ambient"],
    "Новости": ["news", "talk"],
    "Дети": ["kids", "children"],
    "Народная": ["folk", "ethnic"],
}
FALLBACK_HOSTS = ["de1.api.radio-browser.info", "de2.api.radio-browser.info", "fi1.api.radio-browser.info"]
UA = "Az_radio-build/1.0"
PER_CATEGORY = 100

OUT = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))),
                   "app", "src", "main", "assets", "stations.json")


def http_json(url, timeout=25):
    req = urllib.request.Request(url, headers={"User-Agent": UA})
    with urllib.request.urlopen(req, timeout=timeout) as r:
        return json.loads(r.read().decode("utf-8"))


def find_hosts():
    hosts = []
    try:
        for s in http_json("https://all.api.radio-browser.info/json/servers", 15):
            n = s.get("name")
            if n:
                hosts.append(n)
    except Exception as e:
        print("servers list failed:", e)
    random.shuffle(hosts)
    return hosts + [h for h in FALLBACK_HOSTS if h not in hosts]


def search(hosts, tag, limit):
    params = {"countrycode": "RU", "hidebroken": "true", "order": "clickcount",
              "reverse": "true", "limit": str(limit)}
    if tag:
        params["tag"] = tag
    q = urllib.parse.urlencode(params)
    last = None
    for h in hosts:
        try:
            return http_json(f"https://{h}/json/stations/search?{q}")
        except Exception as e:
            last = e
            print(f"  {h} failed: {e}")
    raise RuntimeError(f"all hosts failed: {last}")


def convert(o):
    url = (o.get("url_resolved") or o.get("url") or "").strip()
    name = re.sub(r"\s+", " ", (o.get("name") or "").strip())
    if not name or not url.lower().startswith(("http://", "https://")):
        return None
    return {
        "id": o.get("stationuuid", ""),
        "name": name,
        "url": url,
        "logo": o.get("favicon") or "",
        "tags": (o.get("tags") or "")[:80],
        "country": o.get("countrycode") or "",
        "bitrate": int(o.get("bitrate") or 0),
        "codec": o.get("codec") or "",
        "clicks": int(o.get("clickcount") or 0),
    }


def merge(raw_lists):
    items = []
    for lst in raw_lists:
        for o in lst:
            s = convert(o)
            if s and s["id"]:
                items.append(s)
    items.sort(key=lambda s: s["clicks"], reverse=True)
    seen_id, seen_name, out = set(), set(), []
    for s in items:
        k = s["name"].lower()
        if s["id"] in seen_id or k in seen_name:
            continue
        seen_id.add(s["id"])
        seen_name.add(k)
        out.append(s)
    return out[:PER_CATEGORY]


def main():
    hosts = find_hosts()
    print("hosts:", hosts[:4])
    result = {}
    for title, tags in CATS.items():
        raws = []
        for t in tags:
            try:
                raws.append(search(hosts, t, 200 if t == "" else 60))
            except Exception as e:
                print(f"[{title}/{t}] error: {e}")
        result[title] = merge(raws)
        print(f"{title}: {len(result[title])}")
    if sum(len(v) for v in result.values()) == 0:
        print("Нет данных — assets/stations.json не изменён")
        return 0
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    with open(OUT, "w", encoding="utf-8") as f:
        json.dump(result, f, ensure_ascii=False, separators=(",", ":"))
    print("saved", OUT, os.path.getsize(OUT), "bytes")
    return 0


if __name__ == "__main__":
    sys.exit(main())
