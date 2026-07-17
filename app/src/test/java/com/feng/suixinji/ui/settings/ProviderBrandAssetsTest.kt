package com.feng.suixinji.ui.settings

import com.feng.suixinji.ai.ProviderCatalog
import org.junit.Assert.assertNotNull
import org.junit.Test

class ProviderBrandAssetsTest {
    @Test
    fun everyBundledProviderHasABrandLogo() {
        ProviderCatalog.presets
            .filterNot { it.id.startsWith("custom-") }
            .forEach { preset ->
                assertNotNull("Missing logo for ${preset.id}", providerLogoResource(preset.id))
            }
    }
}
