package com.copper.capture.notifications

/**
 * The only apps whose notifications Copper reads, by their Android package name (checked on the
 * phone, 21 Dec 2026). Amazon Pay has no app of its own: it lives inside the Amazon
 * shopping app, so that app's shopping notifications get through here too and are left for the
 * parsers to ignore.
 */
enum class UpiApp(val packageName: String) {
    PHONEPE("com.phonepe.app"),
    GOOGLE_PAY("com.google.android.apps.nbu.paisa.user"),
    PAYTM("net.one97.paytm"),
    AMAZON_PAY("in.amazon.mShop.android.shopping"),
    BHIM("in.org.npci.upiapp"),
    MOBIKWIK("com.mobikwik_new"),
    ;

    companion object {
        private val byPackage = entries.associateBy { it.packageName }

        /** The app with this exact package name, or null for every other app. */
        fun fromPackage(packageName: String?): UpiApp? = packageName?.let { byPackage[it] }
    }
}
