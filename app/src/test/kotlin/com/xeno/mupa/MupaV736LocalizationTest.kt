package com.xeno.mupa

import com.xeno.mupa.core.designsystem.theme.MupaStrings
import com.xeno.mupa.core.model.MupaAppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MupaV736LocalizationTest {

    @Test
    fun appLanguageResolvesFromNameAndBcp47Tag() {
        assertEquals(MupaAppLanguage.ID, MupaAppLanguage.fromPersistedName(null))
        assertEquals(MupaAppLanguage.EN, MupaAppLanguage.fromPersistedName("en"))
        assertEquals(MupaAppLanguage.EN, MupaAppLanguage.fromPersistedName("EN"))
        assertEquals(MupaAppLanguage.ZH_CN, MupaAppLanguage.fromPersistedName("zh-CN"))
        assertEquals(MupaAppLanguage.ZH_CN, MupaAppLanguage.fromPersistedName("ZH_CN"))
    }

    @Test
    fun stringsProvideDistinctIdEnAndSimplifiedChinese() {
        val id = MupaStrings.forLanguage(MupaAppLanguage.ID)
        val en = MupaStrings.forLanguage(MupaAppLanguage.EN)
        val zh = MupaStrings.forLanguage(MupaAppLanguage.ZH_CN)

        assertEquals("Pustaka", id.navLibrary)
        assertEquals("Library", en.navLibrary)
        assertEquals("音乐库", zh.navLibrary)

        assertNotEquals(id.settingsTitle, en.settingsTitle)
        assertNotEquals(en.settingsTitle, zh.settingsTitle)
        assertTrue(zh.languageTitle.isNotBlank())
        assertEquals("简体中文", MupaAppLanguage.ZH_CN.nativeLabel)
    }
}
