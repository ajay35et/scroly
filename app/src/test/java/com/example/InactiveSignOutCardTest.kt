package com.example

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import com.example.data.PreferencesManager
import com.example.leaderboard.LeaderboardRepository
import com.example.leaderboard.MyLeaderboardProfileResponse
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class InactiveSignOutCardTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `auto signout sets show_inactive_signout_card and clears joined profile while manual delete keeps it false`() = runTest {
        val file = tempFolder.newFile("test_inactive_card.preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { file }
        )

        // Seed active joined leaderboard user state
        dataStore.edit { prefs ->
            prefs[PreferencesManager.USER_NAME] = "Ajay"
            prefs[PreferencesManager.LEADERBOARD_JOINED] = true
            prefs[PreferencesManager.LEADERBOARD_ENABLED] = true
            prefs[PreferencesManager.LAST_LEADERBOARD_ACTIVITY_MS] = 1_700_000_000_000L
        }

        val initialFlag = dataStore.data.first()[PreferencesManager.SHOW_INACTIVE_SIGNOUT_CARD] ?: false
        assertFalse(initialFlag)

        // Trigger auto-signout preference update
        dataStore.edit { prefs ->
            PreferencesManager.applyAutoSignOutPrefs(prefs)
        }

        val afterAutoSignOut = dataStore.data.first()
        assertTrue(afterAutoSignOut[PreferencesManager.SHOW_INACTIVE_SIGNOUT_CARD] == true)
        assertFalse(afterAutoSignOut[PreferencesManager.LEADERBOARD_JOINED] ?: true)
        assertTrue(afterAutoSignOut[PreferencesManager.LEADERBOARD_ENABLED] ?: false)
        assertNull(afterAutoSignOut[PreferencesManager.USER_NAME])
        assertNull(afterAutoSignOut[PreferencesManager.LAST_LEADERBOARD_ACTIVITY_MS])

        // Dismiss / Rejoin resets flag to false
        dataStore.edit { prefs ->
            prefs[PreferencesManager.SHOW_INACTIVE_SIGNOUT_CARD] = false
        }
        assertEquals(false, dataStore.data.first()[PreferencesManager.SHOW_INACTIVE_SIGNOUT_CARD])

        // Manual deletion keeps flag false
        dataStore.edit { prefs ->
            prefs[PreferencesManager.SHOW_INACTIVE_SIGNOUT_CARD] = true
            PreferencesManager.applyClearAllLeaderboardPrefs(prefs)
        }
        assertEquals(false, dataStore.data.first()[PreferencesManager.SHOW_INACTIVE_SIGNOUT_CARD])
    }

    @Test
    fun `server signed out detection identifies null display name or disabled leaderboard`() {
        assertTrue(
            LeaderboardRepository.isServerProfileSignedOut(
                profile = MyLeaderboardProfileResponse(exists = true, displayName = null, leaderboardEnabled = false),
                localLeaderboardEnabled = true
            )
        )
        assertTrue(
            LeaderboardRepository.isServerProfileSignedOut(
                profile = MyLeaderboardProfileResponse(exists = true, displayName = "Focus", leaderboardEnabled = false),
                localLeaderboardEnabled = true
            )
        )
    }
}
