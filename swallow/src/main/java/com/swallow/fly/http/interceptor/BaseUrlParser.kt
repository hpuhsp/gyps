package com.swallow.fly.http.interceptor

import me.jessyan.retrofiturlmanager.RetrofitUrlManager
import me.jessyan.retrofiturlmanager.parser.AdvancedUrlParser
import me.jessyan.retrofiturlmanager.parser.DomainUrlParser
import me.jessyan.retrofiturlmanager.parser.SuperUrlParser
import me.jessyan.retrofiturlmanager.parser.UrlParser
import okhttp3.HttpUrl

/**
 * @Description:
 * @Author:   Hsp
 * @Email:    1101121039@qq.com
 * @CreateTime:     2020/9/1 20:00
 * @UpdateRemark:   3.0.0-alpha06：消除 !! 强解包（局部变量 + 空安全回落）
 */
class BaseUrlParser : UrlParser {
    private var mDomainUrlParser: UrlParser? = null

    @Volatile
    private var mAdvancedUrlParser: UrlParser? = null

    @Volatile
    private var mSuperUrlParser: UrlParser? = null
    private var mRetrofitUrlManager: RetrofitUrlManager? = null

    override fun init(retrofitUrlManager: RetrofitUrlManager?) {
        mRetrofitUrlManager = retrofitUrlManager
        mDomainUrlParser = DomainUrlParser()
        mDomainUrlParser?.init(retrofitUrlManager)
    }

    override fun parseUrl(domainUrl: HttpUrl?, url: HttpUrl): HttpUrl? {
        if (null == domainUrl) return url
        if (domainUrl.toString().contains(RetrofitUrlManager.IDENTIFICATION_PATH_SIZE)) {
            val superParser = mSuperUrlParser ?: synchronized(this) {
                mSuperUrlParser ?: SuperUrlParser().also {
                    it.init(mRetrofitUrlManager)
                    mSuperUrlParser = it
                }
            }
            return superParser.parseUrl(domainUrl, url)
        }

        //如果是高级模式则使用高级解析器
        val manager = mRetrofitUrlManager
        if (manager != null && manager.isAdvancedModel) {
            val advancedParser = mAdvancedUrlParser ?: synchronized(this) {
                mAdvancedUrlParser ?: AdvancedUrlParser().also {
                    it.init(mRetrofitUrlManager)
                    mAdvancedUrlParser = it
                }
            }
            return advancedParser.parseUrl(domainUrl, url)
        }
        return mDomainUrlParser?.parseUrl(domainUrl, url) ?: url
    }
}
