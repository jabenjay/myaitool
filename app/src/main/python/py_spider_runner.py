# -*- coding: utf-8 -*-
import os
import sys
import json
import inspect
import importlib.util
import threading

_lock = threading.Lock()
_instances = {}


def _load_spider_instance(script_path, extend=""):
    key = (script_path, extend or "")
    with _lock:
        inst = _instances.get(key)
        if inst is not None:
            return inst

    script_dir = os.path.dirname(os.path.abspath(script_path))
    if script_dir and script_dir not in sys.path:
        sys.path.insert(0, script_dir)

    py_root = os.path.dirname(os.path.abspath(__file__))
    if py_root and py_root not in sys.path:
        sys.path.insert(0, py_root)

    mod_name = "tvbox_py_" + str(abs(hash(script_path)))
    spec = importlib.util.spec_from_file_location(mod_name, script_path)
    if spec is None or spec.loader is None:
        raise RuntimeError("Cannot load python spider: " + script_path)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)

    spider_cls = getattr(module, "Spider", None)
    if spider_cls is None or spider_cls.__module__ == "base.spider":
        # Find any subclass of base.spider.Spider or class with homeContent
        from base.spider import Spider as BaseSpider
        for _, obj in inspect.getmembers(module, inspect.isclass):
            if obj is not BaseSpider and (issubclass(obj, BaseSpider) or hasattr(obj, "homeContent")):
                spider_cls = obj
                break

    if spider_cls is None:
        raise RuntimeError("No Spider class found in " + script_path)

    inst = spider_cls()
    try:
        sig = inspect.signature(inst.init)
        if len(sig.parameters) >= 1:
            inst.init(extend or "")
        else:
            inst.init()
    except TypeError:
        inst.init(extend or "")

    with _lock:
        _instances[key] = inst
    return inst


def clear_instances():
    with _lock:
        for inst in _instances.values():
            try:
                inst.destroy()
            except Exception:
                pass
        _instances.clear()


def _to_json_str(res):
    if res is None:
        return ""
    if isinstance(res, str):
        return res
    return json.dumps(res, ensure_ascii=False, default=str)


def home_content(script_path, extend=""):
    inst = _load_spider_instance(script_path, extend)
    res = inst.homeContent(True)
    if isinstance(res, dict) and not res.get("list"):
        try:
            hv = inst.homeVideoContent()
            if isinstance(hv, dict) and hv.get("list"):
                res["list"] = hv.get("list")
        except Exception:
            pass
    return _to_json_str(res)


def category_content(script_path, extend, tid, pg, extend_json=""):
    inst = _load_spider_instance(script_path, extend)
    ext_map = {}
    if extend_json:
        try:
            ext_map = json.loads(extend_json)
        except Exception:
            ext_map = {}
    res = inst.categoryContent(str(tid), str(pg), True, ext_map)
    return _to_json_str(res)


def detail_content(script_path, extend, vod_id):
    inst = _load_spider_instance(script_path, extend)
    res = inst.detailContent([str(vod_id)])
    return _to_json_str(res)


def search_content(script_path, extend, keyword, pg="1"):
    inst = _load_spider_instance(script_path, extend)
    fn = inst.searchContent
    sig = inspect.signature(fn)
    params = list(sig.parameters.values())
    has_varargs = any(p.kind == inspect.Parameter.VAR_POSITIONAL for p in params)
    if has_varargs or len(params) >= 3:
        res = fn(str(keyword), False, str(pg))
    elif len(params) == 2:
        res = fn(str(keyword), False)
    else:
        res = fn(str(keyword))
    return _to_json_str(res)


def player_content(script_path, extend, flag, play_id):
    inst = _load_spider_instance(script_path, extend)
    fn = inst.playerContent
    sig = inspect.signature(fn)
    params = list(sig.parameters.values())
    has_varargs = any(p.kind == inspect.Parameter.VAR_POSITIONAL for p in params)
    if has_varargs or len(params) >= 3:
        res = fn(str(flag), str(play_id), [])
    else:
        res = fn(str(flag), str(play_id))
    return _to_json_str(res)
