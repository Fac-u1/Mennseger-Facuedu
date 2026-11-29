package com.example.auth

import com.example.data.repository.PersistentLocalRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LocalAccountManagerTest {

    @Before
    fun setUp() {
        LocalAccountManager.resetForTest(RuntimeEnvironment.getApplication())
    }

    @After
    fun tearDown() {
        LocalAccountManager.resetForTest(RuntimeEnvironment.getApplication())
    }

    @Test
    fun registerAndLogin_savesSaltedHash_neverStoresPlaintext_andRejectsWrongPassword() {
        val context = RuntimeEnvironment.getApplication()
        val secretPw = "MiClaveUnica987!"

        val created = LocalAccountManager.registerAccount(context, "Lucia", secretPw).getOrThrow()
        assertEquals("Lucia", created.displayName)
        assertTrue(created.uid.startsWith("acct_"))

        val accountsFile = File(context.filesDir, "facuedu_accounts.json")
        assertTrue(accountsFile.exists())
        val rawJson = accountsFile.readText()
        assertFalse("Password must never be stored in plaintext", rawJson.contains(secretPw))
        assertTrue(rawJson.contains("PBKDF2WithHmacSHA256"))

        val duplicate = LocalAccountManager.registerAccount(context, "lucia", "OtraClave12")
        assertTrue(duplicate.isFailure)

        LocalAccountManager.logout(context)
        assertNull(LocalAccountManager.activeSessionFlow(context).value)

        val wrongPw = LocalAccountManager.loginAccount(context, "Lucia", "Incorrecta")
        assertTrue(wrongPw.isFailure)
        assertNull(LocalAccountManager.activeSessionFlow(context).value)

        val loggedIn = LocalAccountManager.loginAccount(context, "Lucia", secretPw).getOrThrow()
        assertEquals(created.uid, loggedIn.uid)
        assertNotNull(LocalAccountManager.activeSessionFlow(context).value)
    }

    @Test
    fun persistentLocalRepository_persistsChatsAndReelsAcrossRepositoryInstances() = runTest {
        val context = RuntimeEnvironment.getApplication()
        val account = LocalAccountManager.registerAccount(context, "Mateo", "Pass2026").getOrThrow()

        val repo1 = PersistentLocalRepository(context, account.uid)
        repo1.createChat(
            title = "Grupo Privado",
            chatType = "direct",
            memberUids = listOf(account.uid),
            peerName = "Ana"
        ).getOrThrow()
        repo1.publishShortReel(
            authorName = account.displayName,
            title = "Atardecer en Punta",
            caption = "Video guardado",
            sourceType = "user_video",
            mediaUri = "content://media/video/1"
        ).getOrThrow()

        val repo2 = PersistentLocalRepository(context, account.uid)
        val restoredChats = repo2.observeChats(account.uid).first()
        val restoredReels = repo2.observeShortReels().first()

        assertEquals(1, restoredChats.size)
        assertEquals("Grupo Privado", restoredChats.first().title)
        assertEquals(1, restoredReels.size)
        assertEquals("Atardecer en Punta", restoredReels.first().title)
    }
}
