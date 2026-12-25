package com.copper.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.QuestionMark
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.copper.core.model.Category
import com.copper.core.model.Direction
import com.copper.core.model.Money
import com.copper.core.model.Transaction
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** English, written the Indian way (e.g. "Mon, 21 Dec"). */
val IndianEnglish: Locale = Locale.forLanguageTag("en-IN")

private val TIME = DateTimeFormatter.ofPattern("h:mm a", IndianEnglish)

/** A category's name: the built-in name for defaults, yours for custom ones. */
@Composable
fun categoryName(category: Category?): String = when {
    category == null -> stringResource(R.string.category_unsorted)
    category.default != null -> stringResource(category.default!!.style.label)
    else -> category.customName.orEmpty()
}

/** The round category marker; unsorted and custom categories get a neutral one. */
@Composable
fun CategoryIcon(category: Category?, modifier: Modifier = Modifier) {
    val default = category?.default
    if (default != null) {
        CategoryIcon(default.style, modifier)
    } else {
        NeutralIcon(if (category == null) Icons.Rounded.QuestionMark else Icons.Rounded.Category, modifier)
    }
}

@Composable
private fun NeutralIcon(icon: ImageVector, modifier: Modifier) {
    Box(
        modifier = modifier
            .size(40.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
    }
}

/** Spending in the normal text colour; money received in green with a "+". */
@Composable
fun SignedAmount(amount: Money, direction: Direction, style: TextStyle = AmountType.Small, modifier: Modifier = Modifier) {
    when (direction) {
        Direction.DEBIT -> Text(amount.format(), style = style, modifier = modifier)
        Direction.CREDIT -> Text(
            text = "+" + amount.format(),
            style = style,
            color = LocalMoneyColors.current.credit,
            modifier = modifier,
        )
    }
}

/** One transaction in a list: what it was, its category and account, the time, and the amount. */
@Composable
fun TransactionRow(
    transaction: Transaction,
    category: Category?,
    accountName: String,
    zone: ZoneId,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // A transfer (an ATM withdrawal or a cash count) needs no category, so it isn't "not sorted".
    val categoryLabel = if (category == null && transaction.isTransfer) {
        stringResource(R.string.category_transfer)
    } else {
        categoryName(category)
    }
    val title = transaction.merchant ?: transaction.note ?: categoryLabel
    val time = TIME.format(transaction.occurredAt.atZone(zone))
    ListItem(
        modifier = modifier.clickable(onClick = onClick),
        leadingContent = { CategoryIcon(category) },
        supportingContent = {
            Text(
                text = stringResource(R.string.transaction_row_detail, categoryLabel, accountName, time),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        trailingContent = { SignedAmount(transaction.amount, transaction.direction) },
    ) {
        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
