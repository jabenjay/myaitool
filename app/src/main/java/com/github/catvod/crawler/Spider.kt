package com.github.catvod.crawler

import android.content.Context

open class Spider {
    open fun init(context: Context) {}
    open fun init(context: Context, extend: String) {
        init(context)
    }

    open fun homeContent(filter: Boolean): String = ""
    open fun homeVideoContent(): String = ""
    open fun categoryContent(tid: String, pg: String, filter: Boolean, extend: HashMap<String, String>): String = ""
    open fun detailContent(ids: List<String>): String = ""
    open fun searchContent(key: String, quick: Boolean): String = ""
    open fun searchContent(key: String, quick: Boolean, pg: String): String = searchContent(key, quick)
    open fun playerContent(flag: String, id: String, vipFlags: List<String>): String = ""
    open fun manualVideoCheck(): Boolean = false
    open fun isVideoFormat(url: String): Boolean = false
    open fun destroy() {}
}

object SpiderDebug {
    @JvmStatic
    fun log(msg: String?) {}

    @JvmStatic
    fun log(th: Throwable?) {}
}
