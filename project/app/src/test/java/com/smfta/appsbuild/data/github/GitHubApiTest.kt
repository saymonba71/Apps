package com.smfta.appsbuild.data.github

import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

class GitHubApiTest {
    private lateinit var server: MockWebServer
    private lateinit var api: GitHubApi

    @Before fun setUp() {
        server = MockWebServer(); server.start()
        api = Retrofit.Builder().baseUrl(server.url("/")).client(OkHttpClient()).addConverterFactory(GsonConverterFactory.create()).build().create(GitHubApi::class.java)
    }

    @After fun tearDown() { server.shutdown() }

    @Test fun parsesAuthenticatedGitHubUser() {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"login":"saymon-test","name":"Test User","email":"test@example.com"}"""))
        val user = kotlinx.coroutines.runBlocking { api.user("Bearer test-token") }
        assertEquals("saymon-test", user.login)
        assertEquals("Test User", user.name)
        val request = server.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("Bearer test-token", request.getHeader("Authorization"))
    }
}
