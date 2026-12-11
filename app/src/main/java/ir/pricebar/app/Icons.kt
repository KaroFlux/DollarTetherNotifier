package ir.pricebar.app

/** فهرست آیکونهای آماده برای داراییها (فقط ایموجیهایی که روی بیشتر گوشیها درست نمایش داده میشوند) */
object Icons {
    class Icon(val key: String, val glyph: String, val name: String)

    val ALL = listOf(
        Icon("usd", "💵", "دلار"),
        Icon("dollar", "$", "علامت دلار"),
        Icon("euro", "💶", "یورو"),
        Icon("pound", "💷", "پوند"),
        Icon("yen", "💴", "ین"),
        Icon("tether", "₮", "تتر"),
        Icon("btc", "₿", "بیتکوین"),
        Icon("eth", "Ξ", "اتریوم"),
        Icon("gold", "🥇", "طلا"),
        Icon("coin", "🏅", "سکه"),
        Icon("bar", "🔶", "شمش"),
        Icon("silver", "🥈", "نقره"),
        Icon("ring", "💍", "جواهر"),
        Icon("gem", "💎", "الماس"),
        Icon("money", "💰", "کیسهی پول"),
        Icon("bank", "🏦", "بانک"),
        Icon("card", "💳", "کارت"),
        Icon("oil", "⛽", "نفت"),
        Icon("chart_up", "📈", "نمودار صعودی"),
        Icon("chart_down", "📉", "نمودار نزولی"),
        Icon("chart", "📊", "نمودار"),
        Icon("globe", "🌐", "جهانی"),
        Icon("star", "⭐", "ستاره"),
        Icon("fire", "🔥", "آتش")
    )

    fun find(key: String): Icon? = ALL.firstOrNull { it.key == key }

    /** نماد آیکون؛ اگر کلید ناشناخته بود همان متن را برمیگرداند */
    fun glyph(key: String): String = find(key)?.glyph ?: key.ifEmpty { "•" }
}
