package com.patronhubdevs.modernclock.core.about

import java.net.URI

/**
 * PatronHubDevs Official Android About Signature, standard v1.1.
 * Publisher identity is mandatory and identical in every PatronHubDevs app.
 */
object AboutConfig {
    const val PUBLISHER_NAME = "PatronHubDevs IT Services"
    const val PUBLISHER_WEBSITE = "https://patronhubdevs.com"
    const val PUBLISHER_WEBSITE_LABEL = "Official Website"
    const val PRODUCT_WEBSITE_LABEL = "Official Product Website"

    /**
     * Modern Clock's own product website. Set ONLY to a URL PatronHubDevs has assigned for this product
     * (https://<product>.patronhubdevs.com). It is null on purpose: no product site has been assigned or
     * verified yet, so the About screen omits the entry. Never guess or copy another product's URL.
     */
    val PRODUCT_WEBSITE: String? = null
}

/** URL safety rules for links opened from the About screen. */
object SafeLinks {
    private const val PUBLISHER_HOST = "patronhubdevs.com"

    /** True only for plain https URLs with a real host, default port and no embedded credentials. */
    fun isSafeHttps(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val uri = try { URI(url.trim()) } catch (_: Exception) { return false }
        return uri.scheme.equals("https", ignoreCase = true) &&
            !uri.host.isNullOrBlank() &&
            uri.userInfo == null &&
            (uri.port == -1 || uri.port == 443)
    }

    /**
     * Returns [url] when it is a usable product website: safe https on a *sub*domain of patronhubdevs.com
     * (so the publisher root cannot be passed off as a product site). Otherwise null, and the entry is omitted.
     */
    fun validProductWebsite(url: String?): String? {
        if (!isSafeHttps(url)) return null
        val host = URI(url!!.trim()).host.lowercase()
        val isProductHost = host.endsWith(".$PUBLISHER_HOST") && host != "www.$PUBLISHER_HOST"
        return if (isProductHost) url.trim() else null
    }
}
