package com.saydlawy.sahab.data

import android.content.SharedPreferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PrefsTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun saveAndClearAccount_removesAccountFavsAndRecents() = runTest {
        val fakeSecure = InMemorySharedPreferences()
        val ds = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { File(tempFolder.root, "prefs_clear.preferences_pb") },
        )
        val prefs = Prefs(context = null, secureStoreOverride = fakeSecure, dataStoreOverride = ds)

        val account = Account(server = "https://portal.example.com", user = "user1", pass = "pass1")
        prefs.saveAccount(account)
        prefs.toggleFavorite(FavItem(Kind.MOVIE, "42", "فيلم تجريبي"))
        prefs.recordPlayback(RecentItem(Kind.MOVIE, "42", "فيلم تجريبي", positionMs = 15_000L, durationMs = 120_000L))

        assertEquals(account, prefs.account.first())
        assertEquals(1, prefs.favorites.first().size)
        assertEquals(1, prefs.recents.first().size)

        prefs.clearAccount()

        assertNull(prefs.account.first())
        assertTrue(prefs.favorites.first().isEmpty())
        assertTrue(prefs.recents.first().isEmpty())
        assertFalse(fakeSecure.contains("enc_accounts_list"))
        assertFalse(fakeSecure.contains("enc_active_id"))
    }

    @Test
    fun legacyPlainDataStoreAccount_migratesToEncryptedAndDeletesPlainKeys() = runTest {
        val fakeSecure = InMemorySharedPreferences()
        val ds = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { File(tempFolder.root, "prefs_migrate.preferences_pb") },
        )
        val srvKey = stringPreferencesKey("server")
        val usrKey = stringPreferencesKey("user")
        val pwdKey = stringPreferencesKey("pass")
        ds.edit {
            it[srvKey] = "https://legacy.example.com"
            it[usrKey] = "legacy_user"
            it[pwdKey] = "legacy_pass"
        }

        val prefs = Prefs(context = null, secureStoreOverride = fakeSecure, dataStoreOverride = ds)
        val loaded = prefs.account.first()

        // نتحقق من الحقول الفردية بدلاً من الكائن بالكامل لتجنب اختلاف الـ id العشوائي
        assertEquals("https://legacy.example.com", loaded?.server)
        assertEquals("legacy_user", loaded?.user)
        assertEquals("legacy_pass", loaded?.pass)
        assertEquals("حسابي القديم", loaded?.name)
        assertEquals("XTREAM", loaded?.type)
        assertTrue(fakeSecure.contains("enc_accounts_list"))
        assertTrue(fakeSecure.contains("enc_active_id"))
        val after = ds.data.first()
        assertFalse(after.contains(srvKey))
        assertFalse(after.contains(usrKey))
        assertFalse(after.contains(pwdKey))
    }

    @Test
    fun favoritesFlow_deduplicatesIdenticalUnrelatedDataStoreWrites() = runTest {
        val fakeSecure = InMemorySharedPreferences()
        val ds = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { File(tempFolder.root, "prefs_distinct.preferences_pb") },
        )
        val prefs = Prefs(context = null, secureStoreOverride = fakeSecure, dataStoreOverride = ds)
        val first = prefs.favorites.first()
        assertEquals(emptyList<FavItem>(), first)
        prefs.setShowRecents(false)
        prefs.setShowRecents(true)
        val after = prefs.favorites.first()
        assertEquals(first, after)
    }
}
