"""Discover and cache manufacturer source pages. Discovery is never a hardware verification.

No device camera IDs or image dimensions are guessed. Each response retains its URL/hash/status;
only independently checked camera specifications belong in the application's verified catalogue.
"""
from __future__ import annotations
import argparse, concurrent.futures, gzip, hashlib, json, pathlib, re, time
from datetime import datetime, timezone
from urllib.parse import urlparse
import xml.etree.ElementTree as ET
import requests

ROOT = pathlib.Path(__file__).resolve().parents[1]
CACHE = ROOT / "research" / "device-sources"
SITEMAPS = {
    "Xiaomi": ["https://www.mi.com/sitemap.xml", "https://www.mi.com/global/sitemap.xml"],
    "vivo": ["https://www.vivo.com.cn/sitemap.xml", "https://www.vivo.com/sitemap.xml"],
    "OPPO": ["https://www.oppo.com/cn/sitemap.xml", "https://www.oppo.com/sitemap.xml"],
    "OnePlus": ["https://www.oneplus.com/sitemap.xml", "https://www.oneplus.com/cn/sitemap.xml"],
    "realme": ["https://www.realme.com/sitemap.xml", "https://www.realme.com/cn/sitemap.xml"],
    "HUAWEI": ["https://consumer.huawei.com/cn/sitemap.xml", "https://consumer.huawei.com/sitemap.xml"],
    "HONOR": ["https://www.honor.com/cn/sitemap.xml", "https://www.honor.com/sitemap.xml"],
    "nubia": ["https://www.ztedevices.com/sitemap.xml", "https://intl.nubia.com/sitemap.xml"],
    "iQOO": ["https://www.iqoo.com/cn/sitemap.xml", "https://www.iqoo.com/sitemap.xml"],
}

def fetch(url: str) -> dict:
    CACHE.mkdir(parents=True, exist_ok=True)
    key=hashlib.sha256(url.encode()).hexdigest()
    meta=CACHE/(key+".json"); body=CACHE/(key+".body")
    if meta.exists() and body.exists():
        return json.loads(meta.read_text(encoding="utf-8"))
    record={"requestedUrl":url,"checkedAt":datetime.now(timezone.utc).isoformat()}
    try:
        response=requests.get(url,timeout=(12,25),headers={"User-Agent":"Curtayn camera specification research (+https://github.com/husanle/Curtayn)"})
        data=response.content
        record.update(url=response.url,status=response.status_code,sha256=hashlib.sha256(data).hexdigest(),bytes=len(data),contentType=response.headers.get("Content-Type",""))
        body.write_bytes(data)
    except requests.RequestException as error:
        record.update(status="network_error",error=str(error))
    meta.write_text(json.dumps(record,ensure_ascii=False,indent=2),encoding="utf-8")
    return record

def content(record: dict) -> bytes:
    key=hashlib.sha256(record["requestedUrl"].encode()).hexdigest()
    path=CACHE/(key+".body")
    data=path.read_bytes() if path.exists() else b""
    return gzip.decompress(data) if data.startswith(b"\x1f\x8b") else data

def discover_brand(brand: str, seeds: list[str]) -> dict:
    queue=list(seeds); visited=set(); pages={}; errors=[]
    while queue and len(visited)<45:
        url=queue.pop(0)
        if url in visited:continue
        visited.add(url);record=fetch(url)
        if record.get("status")!=200:
            errors.append(record);continue
        try: root=ET.fromstring(content(record))
        except ET.ParseError:
            errors.append({**record,"error":"Not a sitemap XML response"});continue
        for node in root:
            values={child.tag.rsplit("}",1)[-1]:child.text for child in node}
            link=values.get("loc")
            if not link:continue
            if root.tag.endswith("sitemapindex"):
                # Ignore image/video-only indexes and localizations outside selected source markets.
                if not re.search(r"image|video|blog|news",link,re.I):queue.append(link)
            else:
                path=urlparse(link).path
                if re.search(r"/phones?/|/smartphones?/|/vivo/(?:param/)?|/products?/|/specs/?$",path,re.I):
                    pages[link]={"url":link,"sitemapModified":values.get("lastmod"),"sitemap":record["url"]}
        time.sleep(.15)
    result={"brand":brand,"status":"source_discovery_only","pages":list(pages.values()),"sitemapsChecked":len(visited),"errors":errors}
    (CACHE/(brand.lower()+"-discovery.json")).write_text(json.dumps(result,ensure_ascii=False,indent=2),encoding="utf-8")
    return {"brand":brand,"candidatePages":len(pages),"sitemapsChecked":len(visited),"unavailableSitemaps":len(errors)}

if __name__=="__main__":
    parser=argparse.ArgumentParser();parser.add_argument("--brand",choices=list(SITEMAPS),action="append")
    args=parser.parse_args();brands=args.brand or list(SITEMAPS)
    with concurrent.futures.ThreadPoolExecutor(max_workers=4) as executor:
        for result in executor.map(lambda brand:discover_brand(brand,SITEMAPS[brand]),brands):print(json.dumps(result),flush=True)
