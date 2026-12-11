package com.smfta.appsbuild.core.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BuildWorkflowTemplateTest {
    @Test
    fun workflowTemplateHasRequiredDispatchInputsAndGuards() {
        val yaml = BuildWorkflowTemplate.content
        assertTrue(yaml.contains("workflow_dispatch:"))
        assertTrue(yaml.contains("build_type:"))
        assertTrue(yaml.contains("app_name:"))
        assertTrue(yaml.contains("package_name:"))
        assertTrue(yaml.contains("version_name:"))
        assertTrue(yaml.contains("version_code:"))
        assertTrue(yaml.contains("[ -f gradlew ] && chmod +x gradlew || true"))
        assertTrue(yaml.contains("cp release-keystore.jks app/release-keystore.jks"))
        assertTrue(yaml.contains("Clean signing material"))
        assertFalse(yaml.contains("\n          chmod +x gradlew\n"))
    }
}
