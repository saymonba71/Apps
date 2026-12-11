package com.smfta.appsbuild.core.validation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BuildConfigValidatorTest {
    @Test fun acceptsValidDebugConfiguration() {
        assertNull(BuildConfigValidator.validate("My App", "com.example.myapp", "1.0.0", "1", "debug_apk"))
    }

    @Test fun rejectsInvalidPackageName() {
        assertEquals("Package name must contain at least two valid Java/Kotlin identifiers separated by dots.", BuildConfigValidator.validate("App", "com..bad", "1.0", "1", "debug_apk"))
    }

    @Test fun rejectsZeroVersionCode() {
        assertEquals("Version code must be a positive integer.", BuildConfigValidator.validate("App", "com.example.app", "1.0", "0", "debug_apk"))
    }

    @Test fun rejectsUnknownBuildType() {
        assertEquals("Unsupported build type.", BuildConfigValidator.validate("App", "com.example.app", "1.0", "1", "bundle"))
    }
}
