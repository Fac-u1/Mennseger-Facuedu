package com.example

import com.example.auth.LocalAccountManager
import com.example.auth.PhoneNumberFormatter
import com.example.i18n.AppLanguage
import com.example.i18n.AppLanguageManager
import com.example.media.InstallerPlatformFilter
import com.example.media.ZipInstallerExtractor
import com.example.study.SantaElenaCampus
import com.example.study.SantaElenaStudyCatalog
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
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SantaElenaAndPhoneTest {

    @Before
    fun setUp() {
        val ctx = RuntimeEnvironment.getApplication()
        LocalAccountManager.resetForTest(ctx)
        AppLanguageManager.resetForTest(ctx)
    }

    @After
    fun tearDown() {
        val ctx = RuntimeEnvironment.getApplication()
        LocalAccountManager.resetForTest(ctx)
        AppLanguageManager.resetForTest(ctx)
    }

    @Test
    fun phoneNumberFormatter_formatsAndNormalizesUruguayShortNumbers() {
        assertEquals("098 222 456", PhoneNumberFormatter.normalizeShortNumberOrNull("098222456"))
        assertEquals("098 222 456", PhoneNumberFormatter.normalizeShortNumberOrNull("+598 98 222 456"))
        assertEquals("098 222 456", PhoneNumberFormatter.normalizeShortNumberOrNull("98 222 456"))
        assertNull(PhoneNumberFormatter.normalizeShortNumberOrNull("12345"))

        val derived = PhoneNumberFormatter.deriveShortNumber("acct_demo_123")
        assertTrue(PhoneNumberFormatter.isValidShortNumber(derived))
        assertTrue(derived.matches(Regex("^09\\d \\d{3} \\d{3}$")))
    }

    @Test
    fun studyCatalog_andPasswordlessStudyAccountPersistOnDevice() {
        val ctx = RuntimeEnvironment.getApplication()

        val missingCampus = LocalAccountManager.registerOrLoginStudyAccount(
            context = ctx,
            rawName = "Mateo",
            campus = null,
            language = AppLanguage.ES
        )
        assertTrue(missingCampus.isFailure)

        val created = LocalAccountManager.registerOrLoginStudyAccount(
            context = ctx,
            rawName = "Mateo Silva",
            campus = SantaElenaCampus.MONTEVIDEO_MALVIN,
            language = AppLanguage.ES
        ).getOrThrow()

        assertEquals(LocalAccountManager.ACCOUNT_KIND_SANTA_ELENA_STUDY, created.accountKind)
        assertEquals(SantaElenaCampus.MONTEVIDEO_MALVIN.wireId, created.campusId)
        assertTrue(PhoneNumberFormatter.isValidShortNumber(created.phoneNumber))

        val teachersMvd = SantaElenaStudyCatalog.teachersForCampus(SantaElenaCampus.MONTEVIDEO_MALVIN)
        val teachersLag = SantaElenaStudyCatalog.teachersForCampus(SantaElenaCampus.LAGOMAR)
        assertEquals(4, teachersMvd.size)
        assertEquals(4, teachersLag.size)
        assertNotNull(SantaElenaStudyCatalog.findTeacherByInput("098 214 101"))

        LocalAccountManager.logout(ctx)
        val relogged = LocalAccountManager.registerOrLoginStudyAccount(
            context = ctx,
            rawName = "mateo silva",
            campus = SantaElenaCampus.LAGOMAR,
            language = AppLanguage.EN
        ).getOrThrow()
        assertEquals(created.uid, relogged.uid)
        assertEquals(SantaElenaCampus.LAGOMAR.wireId, relogged.campusId)
        assertFalse(LocalAccountManager.savedStudyAccountsFlow(ctx).value.isEmpty())
    }

    @Test
    fun zipExtractor_inspectsAndExtractsWorkflowHtmlArtifact() {
        val htmlBytes = "<html><body><h1>Facuedu.uy Workflow HTML</h1></body></html>".toByteArray()
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("dist-html/Facuedu.uy-Mennseger-Workflow.html"))
            zos.write(htmlBytes)
            zos.closeEntry()
        }

        val scan = ZipInstallerExtractor.inspectZipStream(
            archiveName = "facuedu-mennseger-html.zip",
            inputStream = ByteArrayInputStream(baos.toByteArray()),
            filter = InstallerPlatformFilter.HTML
        )
        assertEquals(1, scan.matchingInstallers.size)
        val entry = scan.matchingInstallers.first()
        assertEquals("html", entry.extension)
        assertEquals("text/html", entry.mimeType)

        val extractedOut = ByteArrayOutputStream()
        val written = ZipInstallerExtractor.extractEntryFromStream(
            inputStream = ByteArrayInputStream(baos.toByteArray()),
            targetEntryPath = entry.entryPath,
            outputStream = extractedOut
        )
        assertEquals(htmlBytes.size.toLong(), written)
        assertEquals(String(htmlBytes), String(extractedOut.toByteArray()))
    }
}
