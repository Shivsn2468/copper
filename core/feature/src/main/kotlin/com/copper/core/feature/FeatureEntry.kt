package com.copper.core.feature

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraphBuilder

/**
 * Everything the app shell knows about a feature. The shell builds its navigation from the
 * registered entries, so a feature can be removed without touching the others.
 *
 * Home-screen cards join this interface in the phase that first needs them.
 */
interface FeatureEntry {
    /** Stable key, also used to remember whether you switched the feature off. Never change it. */
    val id: String

    @get:StringRes
    val title: Int

    val icon: ImageVector

    /**
     * The screen opened from the navigation bar. Null for a feature with no tab of its own,
     * such as the home-screen widget.
     */
    val startRoute: String?

    /** Adds this feature's screens, including [startRoute], to the app's navigation graph. */
    fun addScreens(graph: NavGraphBuilder, navigator: AppNavigator) {}

    /** Whether Settings offers a switch for this feature. Features the app can't work without say no. */
    val canSwitchOff: Boolean get() = false

    /** One line under the feature's switch in Settings. */
    @get:StringRes
    val description: Int? get() = null

    /**
     * Called after you flip this feature's switch in Settings, so it can show or hide what it
     * has outside the app (a widget, for example). Its data is kept either way.
     */
    suspend fun onSwitched(context: Context, on: Boolean) {}

    /**
     * Android permissions this feature needs, such as reading SMS. Settings shows its switch as on
     * only while they are granted, and asks for them when you switch it on.
     */
    val requiredPermissions: List<String> get() = emptyList()

    /**
     * A special Android access this feature needs, such as notification access, which you turn on
     * in Android's own settings page rather than in a pop-up. Null for most features.
     */
    val specialAccess: SpecialAccess? get() = null

    /**
     * Called each time Copper comes to the front while this feature is on, e.g. to catch up on
     * anything missed. It must be quick and must not keep running on a timer.
     */
    suspend fun onAppOpened(context: Context) {}

    /** Whether this feature has anything for Copper's one daily job to look at right now. */
    suspend fun needsDailyCheck(context: Context): Boolean = false

    /** Called by the daily job while this feature is on. It must be quick. */
    suspend fun onDailyCheck(context: Context) {}

    /** Extra screens reached from under this feature's switch in Settings, shown while it is on. */
    val settingsLinks: List<FeatureLink> get() = emptyList()
}

/**
 * Copper's one daily job (the app shell runs it). A feature calls [refresh] when it starts or stops
 * needing it, so the job exists only while some feature has something to check.
 */
interface DailyChecks {
    suspend fun refresh()
}

/**
 * An access only you can grant, on a page of Android's settings (no pop-up can ask for it), and
 * that you can take back there at any time. Settings shows the feature as off while it is missing.
 */
interface SpecialAccess {
    fun isGranted(context: Context): Boolean

    /** Opens Android's page where you turn the access on or off. */
    fun settingsIntent(context: Context): Intent

    /** A more general page to try if this phone has no [settingsIntent] page. */
    fun fallbackIntent(context: Context): Intent? = null
}

/** Whether Android has granted everything this feature needs: its permissions and any special access. */
fun FeatureEntry.hasAccess(context: Context): Boolean =
    requiredPermissions.all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED } &&
        specialAccess?.isGranted(context) != false

/**
 * A line under a feature's switch in Settings that opens one of the feature's screens ([route],
 * added in [FeatureEntry.addScreens]). [count], if given, is shown after the title, e.g. "(3)".
 */
class FeatureLink(
    @param:StringRes val title: Int,
    val route: String,
    val count: (suspend (Context) -> Int)? = null,
)

/**
 * Ids of features that another feature checks, so neither has to depend on the other.
 * Home, for example, shows cash in hand only while the cash widget is switched on.
 */
object FeatureIds {
    const val CASH_WIDGET = "cash_widget"
    const val BANK_SMS = "bank_sms"
    const val PAYMENT_NOTIFICATIONS = "payment_notifications"
    const val SORTING = "sorting"
    const val INSIGHTS = "insights"
    const val BUDGETS = "budgets"
    const val SEARCH = "search"
    const val BILLS = "bills"
    const val LENDING = "lending"
    const val BACKUP = "backup"
    const val STATEMENTS = "statements"
}

/** Every registered feature, for screens that list them (Settings). The app shell provides it. */
class FeatureCatalog(val features: List<FeatureEntry>) {
    val switchable: List<FeatureEntry> get() = features.filter { it.canSwitchOff }
}

/**
 * Extras that open a screen when Copper is started from outside, e.g. a widget button.
 * The app shell reads them; a feature outside the app builds the intent with [newEntryIntent].
 */
object AppLinks {
    const val EXTRA_NEW_ENTRY = "com.copper.extra.NEW_ENTRY"
    const val EXTRA_ACCOUNT_ID = "com.copper.extra.ACCOUNT_ID"
    const val EXTRA_CATEGORY_ID = "com.copper.extra.CATEGORY_ID"
    const val EXTRA_AMOUNT_PAISE = "com.copper.extra.AMOUNT_PAISE"
    const val EXTRA_RECEIVED = "com.copper.extra.RECEIVED"
    const val EXTRA_NOTE = "com.copper.extra.NOTE"
    const val EXTRA_SCREEN = "com.copper.extra.SCREEN"

    /** The only screens that can be opened from outside with [EXTRA_SCREEN]; any other name is ignored. */
    val SCREENS = setOf(SharedRoutes.BUDGETS, SharedRoutes.BILLS, SharedRoutes.LENDING, SharedRoutes.BACKUP)

    /**
     * Opens Copper's add screen with this account and category already picked, plus whatever
     * was typed so far (the widget's quick-add sheet passes its amount, spent/received and note).
     */
    fun newEntryIntent(
        context: Context,
        accountId: Long,
        categoryId: Long?,
        amountPaise: Long? = null,
        received: Boolean = false,
        note: String? = null,
    ): Intent =
        openAppIntent(context)
            .putExtra(EXTRA_NEW_ENTRY, true)
            .putExtra(EXTRA_ACCOUNT_ID, accountId)
            .putExtra(EXTRA_CATEGORY_ID, categoryId ?: SharedRoutes.NONE)
            .putExtra(EXTRA_AMOUNT_PAISE, amountPaise ?: SharedRoutes.NONE)
            .putExtra(EXTRA_RECEIVED, received)
            .putExtra(EXTRA_NOTE, note)

    /** Opens Copper on one of [SCREENS], e.g. after a tap on a notification. */
    fun openScreenIntent(context: Context, route: String): Intent = openAppIntent(context).putExtra(EXTRA_SCREEN, route)

    /**
     * Opens Copper where you left it. If it is already open, the same window is reused and
     * receives the new extras, instead of a second copy of the app starting on top.
     */
    fun openAppIntent(context: Context): Intent =
        (context.packageManager.getLaunchIntentForPackage(context.packageName) ?: Intent(Intent.ACTION_MAIN).setPackage(context.packageName))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
}

/**
 * The ways one feature may send you to another. Features never call each other's code; they
 * ask the shell, which knows where each screen lives.
 */
interface AppNavigator {
    /** Opens the add/edit screen; null adds a new transaction. */
    fun openTransactionEditor(transactionId: Long? = null)

    fun openTransactions()

    /** Opens a screen a feature added for itself, e.g. one listed in [FeatureEntry.settingsLinks]. */
    fun open(route: String)

    fun back()
}

/** Route names shared between features, so both sides of a link agree on them. */
object SharedRoutes {
    const val TRANSACTIONS = "transactions"

    /** The list of payments waiting for a category. Home links to it. */
    const val SORT_PAYMENTS = "sort_payments"

    /** Spending by category for any month or year. Home links to it. */
    const val SPENDING = "spending"

    /** Monthly limits and what is left of them. Home and budget alerts open it. */
    const val BUDGETS = "budgets"

    /** Subscriptions and bills with their due dates. Home and reminders open it. */
    const val BILLS = "bills"

    /** People, and who owes whom. Home and reminders open it. */
    const val LENDING = "lending"

    /** Marking one payment as lent, borrowed, paid back or split. The add/edit screen opens it. */
    const val LENDING_PAYMENT_ARG = "payment"
    const val LENDING_PERSON_ARG = "person"
    const val LENDING_MARK = "lending/mark?$LENDING_PAYMENT_ARG={$LENDING_PAYMENT_ARG}&$LENDING_PERSON_ARG={$LENDING_PERSON_ARG}"

    /** With [personId], that person is already picked. */
    fun lendingMark(transactionId: Long, personId: Long = NONE) =
        "lending/mark?$LENDING_PAYMENT_ARG=$transactionId&$LENDING_PERSON_ARG=$personId"

    /** Making a backup file and restoring one. The monthly reminder opens it. */
    const val BACKUP = "backup"

    /** Finding payments by words and filters. Transactions links to it. */
    const val SEARCH = "search"

    const val TRANSACTION_ID_ARG = "id"
    const val NEW_TRANSACTION_ID = -1L

    /** For a new entry: the account and category to start with. */
    const val ACCOUNT_ID_ARG = "account"
    const val CATEGORY_ID_ARG = "category"

    /** For a new entry: what was already typed (amount in paise, received or spent, note). */
    const val AMOUNT_ARG = "amount"
    const val RECEIVED_ARG = "received"
    const val NOTE_ARG = "note"

    /** "Not given" for the optional ids and amount above. Real ids start at 1. */
    const val NONE = -1L

    const val TRANSACTION_EDITOR = "transaction?$TRANSACTION_ID_ARG={$TRANSACTION_ID_ARG}" +
        "&$ACCOUNT_ID_ARG={$ACCOUNT_ID_ARG}&$CATEGORY_ID_ARG={$CATEGORY_ID_ARG}" +
        "&$AMOUNT_ARG={$AMOUNT_ARG}&$RECEIVED_ARG={$RECEIVED_ARG}&$NOTE_ARG={$NOTE_ARG}"

    fun transactionEditor(transactionId: Long?) =
        "transaction?$TRANSACTION_ID_ARG=${transactionId ?: NEW_TRANSACTION_ID}"

    /** A new entry with [accountId] and [categoryId] already picked, and anything already typed. */
    fun newTransaction(
        accountId: Long,
        categoryId: Long?,
        amountPaise: Long? = null,
        received: Boolean = false,
        note: String? = null,
    ): String {
        val route = "transaction?$TRANSACTION_ID_ARG=$NEW_TRANSACTION_ID&$ACCOUNT_ID_ARG=$accountId" +
            "&$CATEGORY_ID_ARG=${categoryId ?: NONE}&$AMOUNT_ARG=${amountPaise ?: NONE}&$RECEIVED_ARG=$received"
        // A note can hold any character, so it is encoded for the route; the editor gets it back as typed.
        return if (note.isNullOrEmpty()) route else "$route&$NOTE_ARG=${Uri.encode(note)}"
    }
}
