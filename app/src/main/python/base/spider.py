# -*- coding: utf-8 -*-
import re
import json
import time
import requests
from bs4 import BeautifulSoup

try:
    from lxml import etree
except Exception:
    etree = None

try:
    import urllib3
    urllib3.disable_warnings(urllib3.exceptions.InsecureRequestWarning)
except Exception:
    pass


class Spider:
    _cache = {}
    _session = None

    def getName(self):
        return self.__class__.__name__

    def init(self, extend=""):
        pass

    def isVideoFormat(self, url):
        if not url:
            return False
        u = str(url).lower().split("?")[0]
        return any(u.endswith(ext) for ext in (".m3u8", ".mp4", ".mkv", ".flv", ".ts", ".mov", ".webm", ".avi"))

    def manualVideoCheck(self):
        return False

    def destroy(self):
        pass

    def homeContent(self, filter):
        return {"class": [], "list": []}

    def homeVideoContent(self):
        return {"list": []}

    def categoryContent(self, tid, pg, filter, extend):
        return {"list": []}

    def detailContent(self, ids):
        return {"list": []}

    def searchContent(self, key, quick, pg="1"):
        return {"list": []}

    def playerContent(self, flag, id, vipFlags):
        return {"parse": 0, "url": id}

    def localProxy(self, param):
        return [200, "text/plain", "", ""]

    def getProxyUrl(self, local=True):
        return "http://127.0.0.1:9978/proxy?do=py"

    def _get_session(self):
        if Spider._session is None:
            Spider._session = requests.Session()
        return Spider._session

    def fetch(self, url, params=None, headers=None, cookies=None, timeout=12, verify=False, allow_redirects=True):
        hdrs = {
            "User-Agent": "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
        }
        if isinstance(headers, dict):
            hdrs.update(headers)
        return self._get_session().get(
            url,
            params=params,
            headers=hdrs,
            cookies=cookies,
            timeout=timeout,
            verify=verify,
            allow_redirects=allow_redirects,
        )

    def post(self, url, params=None, data=None, json=None, headers=None, cookies=None, timeout=12, verify=False, allow_redirects=True):
        hdrs = {
            "User-Agent": "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
        }
        if isinstance(headers, dict):
            hdrs.update(headers)
        return self._get_session().post(
            url,
            params=params,
            data=data,
            json=json,
            headers=hdrs,
            cookies=cookies,
            timeout=timeout,
            verify=verify,
            allow_redirects=allow_redirects,
        )

    def html(self, content):
        if etree is not None:
            return etree.HTML(content)
        return BeautifulSoup(content, "html.parser")

    def cleanText(self, src):
        if src is None:
            return ""
        text = re.sub(r"<[^>]+>", "", str(src))
        text = re.sub(r"\s+", " ", text)
        return text.strip()

    def regStr(self, reg, src, group=1):
        if not src:
            return ""
        m = re.search(reg, str(src), re.S)
        if not m:
            return ""
        try:
            return m.group(group) or ""
        except Exception:
            return ""

    def getCache(self, key):
        item = Spider._cache.get(key)
        if not item:
            return None
        val, exp = item
        if exp > 0 and time.time() > exp:
            Spider._cache.pop(key, None)
            return None
        return val

    def setCache(self, key, value, ttl=0):
        exp = time.time() + ttl if ttl and ttl > 0 else 0
        Spider._cache[key] = (value, exp)

    def getDependence(self):
        return []
