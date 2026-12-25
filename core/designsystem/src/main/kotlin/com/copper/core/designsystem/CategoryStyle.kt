package com.copper.core.designsystem

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AddCard
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.LocalGroceryStore
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Percent
import androidx.compose.material.icons.rounded.Redeem
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.copper.core.model.DefaultCategory

/**
 * The fixed colour, icon and label of each default category, used the same way in lists,
 * charts and the widget. The category records themselves live in `core/model`.
 */
enum class CategoryStyle(
    @param:StringRes val label: Int,
    val icon: ImageVector,
    internal val light: Color,
    internal val dark: Color,
) {
    Food(R.string.category_food, Icons.Rounded.Restaurant, Color(0xFFB3401A), Color(0xFFFFB59B)),
    Groceries(R.string.category_groceries, Icons.Rounded.LocalGroceryStore, Color(0xFF3B6B1F), Color(0xFFA5D585)),
    Transport(R.string.category_transport, Icons.Rounded.DirectionsBus, Color(0xFF1B5FA8), Color(0xFFA6C8FF)),
    Fuel(R.string.category_fuel, Icons.Rounded.LocalGasStation, Color(0xFF7A5200), Color(0xFFF5BE5B)),
    Shopping(R.string.category_shopping, Icons.Rounded.ShoppingBag, Color(0xFFA8326F), Color(0xFFFFB0D0)),
    Bills(R.string.category_bills, Icons.AutoMirrored.Rounded.ReceiptLong, Color(0xFF4A5C92), Color(0xFFB4C5FF)),
    Recharge(R.string.category_recharge, Icons.Rounded.Smartphone, Color(0xFF00687A), Color(0xFF7FD3E8)),
    Rent(R.string.category_rent, Icons.Rounded.Home, Color(0xFF7B4B2A), Color(0xFFEFBB95)),
    Health(R.string.category_health, Icons.Rounded.LocalHospital, Color(0xFFB02A4C), Color(0xFFFFB2BE)),
    Entertainment(R.string.category_entertainment, Icons.Rounded.Movie, Color(0xFF7A3FB0), Color(0xFFDDB8FF)),
    Travel(R.string.category_travel, Icons.Rounded.Flight, Color(0xFF006B5B), Color(0xFF78D8C3)),
    Education(R.string.category_education, Icons.Rounded.School, Color(0xFF5050B8), Color(0xFFC1C1FF)),
    PersonalCare(R.string.category_personal_care, Icons.Rounded.Spa, Color(0xFF8E3A8A), Color(0xFFF9AEEF)),
    Gifts(R.string.category_gifts, Icons.Rounded.CardGiftcard, Color(0xFFA63A3A), Color(0xFFFFB3AD)),
    Emi(R.string.category_emi, Icons.Rounded.AccountBalance, Color(0xFF4F6070), Color(0xFFB7C9DB)),
    Fees(R.string.category_fees, Icons.Rounded.Percent, Color(0xFF6B5E10), Color(0xFFDAC76F)),
    Investments(R.string.category_investments, Icons.AutoMirrored.Rounded.TrendingUp, Color(0xFF0B6E4F), Color(0xFF80D9B1)),
    Other(R.string.category_other, Icons.Rounded.Category, Color(0xFF5E5E66), Color(0xFFC8C6CF)),
    Family(R.string.category_family, Icons.Rounded.People, Color(0xFF8A4A00), Color(0xFFFFB77C)),

    Salary(R.string.category_salary, Icons.Rounded.Work, Color(0xFF146C2E), Color(0xFF7DDA8F)),
    Refund(R.string.category_refund, Icons.Rounded.Replay, Color(0xFF2A6A6C), Color(0xFF94D2D4)),
    Cashback(R.string.category_cashback, Icons.Rounded.Redeem, Color(0xFF566500), Color(0xFFBFD061)),
    Interest(R.string.category_interest, Icons.Rounded.Savings, Color(0xFF2D6A45), Color(0xFF96D5A8)),
    OtherIncome(R.string.category_other_income, Icons.Rounded.AddCard, Color(0xFF4C6455), Color(0xFFB3CCBB)),
    FamilyIncome(R.string.category_family, Icons.Rounded.Groups, Color(0xFF3F6900), Color(0xFFA2D65B)),
    ;

    val color: Color
        @Composable @ReadOnlyComposable
        get() = if (LocalDarkTheme.current) dark else light
}

/** The style of each default category. `when` is exhaustive, so a new default needs a style. */
val DefaultCategory.style: CategoryStyle
    get() = when (this) {
        DefaultCategory.FOOD -> CategoryStyle.Food
        DefaultCategory.GROCERIES -> CategoryStyle.Groceries
        DefaultCategory.TRANSPORT -> CategoryStyle.Transport
        DefaultCategory.FUEL -> CategoryStyle.Fuel
        DefaultCategory.SHOPPING -> CategoryStyle.Shopping
        DefaultCategory.BILLS -> CategoryStyle.Bills
        DefaultCategory.RECHARGE -> CategoryStyle.Recharge
        DefaultCategory.RENT -> CategoryStyle.Rent
        DefaultCategory.HEALTH -> CategoryStyle.Health
        DefaultCategory.ENTERTAINMENT -> CategoryStyle.Entertainment
        DefaultCategory.TRAVEL -> CategoryStyle.Travel
        DefaultCategory.EDUCATION -> CategoryStyle.Education
        DefaultCategory.PERSONAL_CARE -> CategoryStyle.PersonalCare
        DefaultCategory.GIFTS -> CategoryStyle.Gifts
        DefaultCategory.EMI -> CategoryStyle.Emi
        DefaultCategory.FEES -> CategoryStyle.Fees
        DefaultCategory.INVESTMENTS -> CategoryStyle.Investments
        DefaultCategory.OTHER -> CategoryStyle.Other
        DefaultCategory.FAMILY -> CategoryStyle.Family
        DefaultCategory.SALARY -> CategoryStyle.Salary
        DefaultCategory.REFUND -> CategoryStyle.Refund
        DefaultCategory.CASHBACK -> CategoryStyle.Cashback
        DefaultCategory.INTEREST -> CategoryStyle.Interest
        DefaultCategory.OTHER_INCOME -> CategoryStyle.OtherIncome
        DefaultCategory.FAMILY_INCOME -> CategoryStyle.FamilyIncome
    }

/** The round category marker. Pass no description when the label is written next to it. */
@Composable
fun CategoryIcon(
    style: CategoryStyle,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    Box(
        modifier = modifier
            .size(40.dp)
            .background(style.color.copy(alpha = 0.14f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(style.icon, contentDescription, tint = style.color, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun CategoryGallery(darkTheme: Boolean) {
    CopperTheme(darkTheme) {
        Surface {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CategoryStyle.entries.forEach {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CategoryIcon(it)
                        Text(stringResource(it.label), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
    }
}

@Preview(heightDp = 1200)
@Composable
private fun CategoryGalleryLight() = CategoryGallery(darkTheme = false)

@Preview(heightDp = 1200)
@Composable
private fun CategoryGalleryDark() = CategoryGallery(darkTheme = true)
