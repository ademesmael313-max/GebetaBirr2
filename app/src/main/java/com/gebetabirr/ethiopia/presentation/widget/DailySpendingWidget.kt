package com.gebetabirr.ethiopia.presentation.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.glance.text.FontWeight
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.Button
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.appwidget.cornerRadius
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.gebetabirr.ethiopia.MainActivity
import com.gebetabirr.ethiopia.R
import com.gebetabirr.ethiopia.data.local.dao.TransactionDao
import com.gebetabirr.ethiopia.data.local.datastore.UserPreferences
import com.gebetabirr.ethiopia.domain.repository.FinanceRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import java.util.Locale

private val amountTextKey = stringPreferencesKey("today_spending_amount_text")
private val amountVisibleKey = booleanPreferencesKey("today_spending_amount_visible")
private val titleKey = stringPreferencesKey("today_spending_title")
private val compactTitleKey = stringPreferencesKey("today_spending_compact_title")
private val detailKey = stringPreferencesKey("today_spending_detail")
private val addLabelKey = stringPreferencesKey("today_spending_add_label")

private val widgetBackground = ColorProvider(
    day = Color(0xFFF6F3EA),
    night = Color(0xFF1B1B18)
)
private val widgetPrimaryText = ColorProvider(
    day = Color(0xFF20231F),
    night = Color(0xFFF4F1E8)
)
private val widgetSecondaryText = ColorProvider(
    day = Color(0xFF696B65),
    night = Color(0xFFB8B8AE)
)

internal data class DailySpendingWidgetContentState(
    val amountText: String,
    val amountVisible: Boolean,
    val title: String,
    val compactTitle: String,
    val detail: String,
    val addLabel: String
)

@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface DailySpendingWidgetDependencies {
    fun financeRepository(): FinanceRepository
    fun transactionDao(): TransactionDao
    fun userPreferences(): UserPreferences
}

class DailySpendingWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(
            DpSize(width = 110.dp, height = 110.dp),
            DpSize(width = 250.dp, height = 110.dp)
        )
    )

    override val stateDefinition = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val initialState = loadDailySpendingWidgetContentState(context)
        updateAppWidgetState(context, id) { preferences ->
            preferences.writeWidgetContentState(initialState)
        }
        provideContent {
            DailySpendingWidgetContent(currentState<Preferences>().toWidgetContentState())
        }
    }
}

class DailySpendingWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DailySpendingWidget()
}

@Composable
private fun DailySpendingWidgetContent(state: DailySpendingWidgetContentState) {
    val context = LocalContext.current
    val isCompact = dailySpendingWidgetLayoutMode(LocalSize.current.width.value) ==
        DailySpendingWidgetLayoutMode.COMPACT
    val title = if (isCompact) state.compactTitle else state.title
    val displayedAmount = if (state.amountVisible) state.amountText else "••••••"
    val launchIntent = Intent(context, MainActivity::class.java)
        .setAction(MainActivity.ACTION_OPEN_MANUAL_ENTRY_FROM_WIDGET)
        .addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        )
    val addAction = actionStartActivity(intent = launchIntent)

    if (isCompact) {
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(widgetBackground)
                .cornerRadius(20.dp)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                text = title,
                style = TextStyle(
                    color = widgetPrimaryText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            )
            Text(
                text = state.detail,
                style = TextStyle(
                    color = widgetSecondaryText,
                    fontSize = 10.sp
                )
            )
            Spacer(modifier = GlanceModifier.defaultWeight())
            Text(
                text = displayedAmount,
                style = TextStyle(
                    color = widgetPrimaryText,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            )
            Button(
                text = state.addLabel,
                onClick = addAction,
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .height(34.dp)
            )
        }
    } else {
        Row(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(widgetBackground)
                .cornerRadius(22.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = GlanceModifier.defaultWeight(),
                horizontalAlignment = Alignment.Start
            ) {
                Text(
                    text = title,
                    style = TextStyle(
                        color = widgetPrimaryText,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                )
                Text(
                    text = state.detail,
                    style = TextStyle(
                        color = widgetSecondaryText,
                        fontSize = 12.sp
                    )
                )
                Spacer(modifier = GlanceModifier.height(7.dp))
                Text(
                    text = displayedAmount,
                    style = TextStyle(
                        color = widgetPrimaryText,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
            Spacer(modifier = GlanceModifier.width(12.dp))
            Button(
                text = state.addLabel,
                onClick = addAction,
                modifier = GlanceModifier.height(42.dp)
            )
        }
    }
}

internal suspend fun loadDailySpendingWidgetContentState(
    context: Context
): DailySpendingWidgetContentState {
    return try {
        val dependencies = EntryPointAccessors.fromApplication(
            context.applicationContext,
            DailySpendingWidgetDependencies::class.java
        )
        val prefs = dependencies.userPreferences()
        prefs.migrateLegacyPinIfNeeded()
        val language = normalizeWidgetLanguage(prefs.languageCode.first())
        val appLockEnabled = prefs.isAppLockEnabled.first()
        val amountOptIn = prefs.isDailySpendingWidgetAmountVisible.first()
        val transactions = dependencies.financeRepository().getAllTransactions().first()
        val summary = TodaySpendingCalculator.calculate(transactions, System.currentTimeMillis())
        val localeContext = localizedContext(context, language)
        DailySpendingWidgetContentState(
            amountText = DailySpendingWidgetPrivacy.formatAmount(
                amountEtb = summary.totalEtb,
                amountOptIn = amountOptIn,
                appLockEnabled = appLockEnabled
            ),
            amountVisible = DailySpendingWidgetPrivacy.shouldShowAmount(
                amountOptIn = amountOptIn,
                appLockEnabled = appLockEnabled
            ),
            title = localeContext.getString(R.string.widget_today_spending_title),
            compactTitle = localeContext.getString(R.string.widget_today_spending_compact_title),
            detail = localeContext.getString(
                if (summary.debitCount == 0) R.string.widget_no_spending_today
                else R.string.widget_spent_today
            ),
            addLabel = localeContext.getString(R.string.widget_add_transaction)
        )
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        val safeContext = localizedContext(context, "en")
        DailySpendingWidgetContentState(
            amountText = "••••••",
            amountVisible = false,
            title = safeContext.getString(R.string.widget_today_spending_title),
            compactTitle = safeContext.getString(R.string.widget_today_spending_compact_title),
            detail = safeContext.getString(R.string.widget_no_spending_today),
            addLabel = safeContext.getString(R.string.widget_add_transaction)
        )
    }
}

internal fun MutablePreferences.writeWidgetContentState(state: DailySpendingWidgetContentState) {
    this[amountTextKey] = state.amountText
    this[amountVisibleKey] = state.amountVisible
    this[titleKey] = state.title
    this[compactTitleKey] = state.compactTitle
    this[detailKey] = state.detail
    this[addLabelKey] = state.addLabel
}

private fun Preferences.toWidgetContentState(): DailySpendingWidgetContentState =
    DailySpendingWidgetContentState(
        amountText = this[amountTextKey] ?: "••••••",
        amountVisible = this[amountVisibleKey] ?: false,
        title = this[titleKey] ?: "Today's spending",
        compactTitle = this[compactTitleKey] ?: "Today",
        detail = this[detailKey] ?: "No spending today",
        addLabel = this[addLabelKey] ?: "＋ Add"
    )

private fun localizedContext(context: Context, languageCode: String): Context {
    val locale = Locale.forLanguageTag(normalizeWidgetLanguage(languageCode))
    val configuration = android.content.res.Configuration(context.resources.configuration).apply {
        setLocale(locale)
        setLayoutDirection(locale)
    }
    return context.createConfigurationContext(configuration)
}

private fun normalizeWidgetLanguage(languageCode: String): String =
    if (languageCode.startsWith("am", ignoreCase = true)) "am" else "en"
