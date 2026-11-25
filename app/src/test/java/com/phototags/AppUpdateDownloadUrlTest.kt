package com.phototags

import org.junit.Assert.assertEquals
import org.junit.Test

class AppUpdateDownloadUrlTest {
    @Test fun oldWebsiteMetadataUsesTheNewDownloadHost() {
        assertEquals(AppUpdateDownloadUrl.DEFAULT, AppUpdateDownloadUrl.resolve("https://phototags.vercel.app/PhotoTags.apk"))
        assertEquals(AppUpdateDownloadUrl.DEFAULT, AppUpdateDownloadUrl.resolve("http://PHOTOTAGS.VERCEL.APP/PhotoTags.apk"))
    }

    @Test fun bareDomainUsesWwwAndHttps() {
        assertEquals(AppUpdateDownloadUrl.DEFAULT, AppUpdateDownloadUrl.resolve("http://phototags.app/PhotoTags.apk"))
        assertEquals(AppUpdateDownloadUrl.DEFAULT, AppUpdateDownloadUrl.resolve("https://www.phototags.app"))
    }

    @Test fun pathsAndEncodedQueryValuesSurviveHostMigration() {
        assertEquals("https://www.phototags.app/releases/PhotoTags%20debug.apk?version=104&token=a%2Fb%25#download",
            AppUpdateDownloadUrl.resolve("https://phototags.vercel.app/releases/PhotoTags%20debug.apk?version=104&token=a%2Fb%25#download"))
    }

    @Test fun currentUrlStaysCurrentAcrossRepeatedResolution() {
        val current = "https://www.phototags.app/PhotoTags.apk?v=104"
        assertEquals(current, AppUpdateDownloadUrl.resolve(AppUpdateDownloadUrl.resolve(current)))
    }

    @Test fun missingOrInvalidMetadataFallsBackToTheCurrentApk() {
        for (value in listOf(null, "", "  ", "not a url", "/PhotoTags.apk", "javascript:alert(1)")) {
            assertEquals(AppUpdateDownloadUrl.DEFAULT, AppUpdateDownloadUrl.resolve(value))
        }
    }

    @Test fun otherDownloadProvidersAndLookalikeHostsAreNotRewritten() {
        for (url in listOf("https://cdn.example.com/signed.apk?token=abc%2Fdef", "https://phototags.vercel.app.example.com/PhotoTags.apk")) {
            assertEquals(url, AppUpdateDownloadUrl.resolve(url))
        }
    }
}
