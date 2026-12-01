#!/usr/bin/env python3
"""Probe helloao chapter JSON for thisChapterAudioLinks across candidate translations."""
import json, urllib.request, concurrent.futures

CANDIDATES = [
    "BSB", "ENGWEBP", "eng_bbe", "eng_net", "eng_ylt", "eng_gnv", "eng_dra",
    "eng_leb", "eng_lsv", "eng_rv5", "eng_fbv", "eng_t4t", "eng_wmb",
    "eng_webu", "eng_webpb", "eng_cpb", "eng_wbs", "eng_msb", "eng_ulb",
    "eng_abt", "eng_nmv", "eng_ojb", "eng_kja", "eng_kjv", "eng_asv", "eng_dby",
    "npi_ulb", "npi_ncb",
]

def probe(t):
    url = f"https://bible.helloao.org/api/{t}/GEN/1.json"
    try:
        req = urllib.request.Request(url, headers={"User-Agent": "scriptura-audit/1.0"})
        with urllib.request.urlopen(req, timeout=40) as r:
            d = json.load(r)
        links = d.get("thisChapterAudioLinks") or {}
        return t, list(links.keys())[:4], bool(links)
    except Exception as e:
        return t, f"ERR {type(e).__name__}: {e}", False

with concurrent.futures.ThreadPoolExecutor(max_workers=8) as ex:
    for t, readers, has in ex.map(probe, CANDIDATES):
        print(f"{t:12} audio={has} readers={readers}")
