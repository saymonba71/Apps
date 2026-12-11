package com.smfta.appsbuild.data.github

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

class GitHubWorkflowApiTest {
    private lateinit var server: MockWebServer
    private lateinit var api: GitHubApi

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(OkHttpClient())
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(GitHubApi::class.java)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun listsWorkflowsAndDispatchesBuild() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"total_count":1,"workflows":[{"id":42,"name":"SMFTA Android Build","path":".github/workflows/smfta-android-build.yml","state":"active"}]}"""
            )
        )
        server.enqueue(MockResponse().setResponseCode(204))

        val workflows = api.workflows("Bearer pat", "owner", "repo")
        assertEquals(1, workflows.workflows.size)
        assertTrue(workflows.workflows.first().path.endsWith("smfta-android-build.yml"))

        val dispatchRes = api.dispatch(
            "Bearer pat",
            "owner",
            "repo",
            "42",
            GitHubDispatchInput(
                ref = "main",
                inputs = mapOf("build_type" to "debug_apk", "app_name" to "Demo")
            )
        )
        assertTrue(dispatchRes.isSuccessful)
    }
}
