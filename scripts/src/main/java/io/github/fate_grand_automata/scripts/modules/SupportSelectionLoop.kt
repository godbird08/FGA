package io.github.fate_grand_automata.scripts.modules

import io.github.fate_grand_automata.scripts.enums.SupportClass
import io.github.fate_grand_automata.scripts.prefs.ISupportPreferencesCommon
import io.github.fate_grand_automata.scripts.supportSelection.SupportSelectionProvider
import io.github.fate_grand_automata.scripts.supportSelection.SupportSelectionResult
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds

class SupportSelectionLoop @Inject constructor(
    private val screen: SupportScreen,
    private val commonSupportPrefs: ISupportPreferencesCommon,
    private val refresher: SupportScreenRefresher,
    private val supportClassPicker: SupportClassPicker
) {
    fun select(provider: SupportSelectionProvider, priorityProvider: SupportSelectionProvider? = null): Boolean {
        var priorityPass = priorityProvider != null
        var numberOfSwipes = 0
        var numberOfUpdates = 0
        var onAllList = false
        val alsoCheckAll = supportClassPicker.shouldAlsoCheckAll()
        refresher.waitForSupportScreenToLoad()
        // Delay to prevent early refresh in the first search
        screen.delay(0.5.seconds)

        var result: SupportSelectionResult? = null
        while (true) {
            // the no support found message can only appear on the first search or after each refresh
            result = if (
                (result == null || result == SupportSelectionResult.Refresh)
                && screen.noSupportsPresent()
            ) SupportSelectionResult.Refresh else (if (priorityPass) checkNotNull(priorityProvider) else provider).select()

            when {
                result is SupportSelectionResult.Done -> return true
                // Scroll down as long as we don't exceed max swipes
                result is SupportSelectionResult.ScrollDown
                        && numberOfSwipes < commonSupportPrefs.swipesPerUpdate -> {

                    screen.scrollDown()

                    ++numberOfSwipes
                    screen.delay(0.3.seconds)
                }
                // Switch to All if user asked to
                alsoCheckAll && !onAllList -> {
                    supportClassPicker.selectSupportClass(SupportClass.All)
                    onAllList = true
                    numberOfSwipes = 0
                    result = null
                }
                // Search the same list again before refreshing.
                priorityPass -> {
                    priorityPass = false
                    supportClassPicker.selectSupportClass()
                    screen.scrollToTop()
                    screen.delay(0.3.seconds)
                    onAllList = false
                    numberOfSwipes = 0
                    result = null
                }
                // Every no-match result respects the refresh budget.
                numberOfUpdates < commonSupportPrefs.maxUpdates -> {
                    refresher.refreshSupportList()
                    onAllList = false
                    priorityPass = priorityProvider != null
                    result = null

                    ++numberOfUpdates
                    numberOfSwipes = 0
                }
                // Not found after retries, use fallback
                else -> {
                    screen.scrollToTop()
                    return false
                }
            }
        }
    }
}