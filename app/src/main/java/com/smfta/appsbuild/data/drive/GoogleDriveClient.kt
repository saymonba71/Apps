package com.smfta.appsbuild.data.drive

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/** Google Drive REST v3 client. Tokens are obtained by Google Sign-In and kept in Android Keystore. */
class GoogleDriveClient {
    private val http = OkHttpClient.Builder().connectTimeout(30, TimeUnit.SECONDS).readTimeout(180, TimeUnit.SECONDS).writeTimeout(180, TimeUnit.SECONDS).build()

    data class DriveFile(val id: String, val name: String, val mimeType: String, val size: String? = null, val modifiedTime: String? = null)

    fun ensureFolder(token: String, name: String, parentId: String? = null): DriveFile {
        val escaped = name.replace("'", "\\'")
        val query = "name='$escaped' and mimeType='application/vnd.google-apps.folder' and trashed=false" + (parentId?.let { " and '$it' in parents" } ?: "")
        val existing = list(token, query).firstOrNull()
        if (existing != null) return existing
        val metadata = JSONObject().put("name", name).put("mimeType", "application/vnd.google-apps.folder")
        if (parentId != null) metadata.put("parents", org.json.JSONArray().put(parentId))
        return postJson(token, "https://www.googleapis.com/drive/v3/files?fields=id,name,mimeType", metadata)
    }

    fun list(token: String, query: String, spaces: String? = null): List<DriveFile> {
        val spacesParam = spaces?.let { "&spaces=${java.net.URLEncoder.encode(it, "UTF-8")}" }.orEmpty()
        val url = "https://www.googleapis.com/drive/v3/files?q=${java.net.URLEncoder.encode(query, "UTF-8")}&pageSize=100&fields=files(id,name,mimeType,size,modifiedTime)&supportsAllDrives=true$spacesParam"
        val request = Request.Builder().url(url).header("Authorization", "Bearer $token").get().build()
        http.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) error("Google Drive list failed: HTTP ${response.code}: ${raw.take(500)}")
            val files = JSONObject(raw).optJSONArray("files") ?: org.json.JSONArray()
            return (0 until files.length()).map { i -> files.getJSONObject(i).toDriveFile() }
        }
    }

    fun upload(token: String, file: File, name: String = file.name, parentId: String? = null, mime: String = "application/octet-stream"): DriveFile {
        require(file.exists() && file.isFile) { "Backup file does not exist: ${file.absolutePath}" }
        val inAppData = parentId == "appDataFolder"
        val parentQuery = parentId?.let { " and '$it' in parents" }.orEmpty()
        val existing = list(token, "name='${name.replace("'", "\\'")}' and trashed=false$parentQuery", if (inAppData) "appDataFolder" else null).firstOrNull()
        val metadata = JSONObject().put("name", name)
        if (existing == null && parentId != null) metadata.put("parents", org.json.JSONArray().put(parentId))
        val initUrl = if (existing == null) {
            "https://www.googleapis.com/upload/drive/v3/files?uploadType=resumable&fields=id,name,mimeType,size,modifiedTime"
        } else {
            "https://www.googleapis.com/upload/drive/v3/files/${existing.id}?uploadType=resumable&fields=id,name,mimeType,size,modifiedTime"
        }
        val initBuilder = Request.Builder().url(initUrl)
            .header("Authorization", "Bearer $token")
            .header("X-Upload-Content-Type", mime)
            .header("X-Upload-Content-Length", file.length().toString())
        val metadataBody = metadata.toString().toRequestBody("application/json; charset=UTF-8".toMediaType())
        val init = if (existing == null) initBuilder.post(metadataBody).build() else initBuilder.patch(metadataBody).build()
        val sessionUrl = http.newCall(init).execute().use { response ->
            if (!response.isSuccessful) error("Google Drive upload initialization failed: HTTP ${response.code}")
            response.header("Location") ?: error("Google Drive did not return a resumable upload URL.")
        }
        val put = Request.Builder().url(sessionUrl).put(file.asRequestBody(mime.toMediaType()))
            .header("Content-Length", file.length().toString()).build()
        http.newCall(put).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) error("Google Drive file upload failed: HTTP ${response.code}: ${raw.take(700)}")
            return JSONObject(raw).toDriveFile()
        }
    }

    fun download(token: String, fileId: String, destination: File): File {
        val request = Request.Builder().url("https://www.googleapis.com/drive/v3/files/$fileId?alt=media").header("Authorization", "Bearer $token").get().build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("Google Drive download failed: HTTP ${response.code}")
            destination.parentFile?.mkdirs()
            response.body?.byteStream()?.use { input -> destination.outputStream().use { output -> input.copyTo(output) } }
        }
        return destination
    }

    private fun postJson(token: String, url: String, json: JSONObject): DriveFile {
        val request = Request.Builder().url(url).header("Authorization", "Bearer $token")
            .post(json.toString().toRequestBody("application/json".toMediaType())).build()
        http.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) error("Google Drive create failed: HTTP ${response.code}: ${raw.take(500)}")
            return JSONObject(raw).toDriveFile()
        }
    }

    private fun JSONObject.toDriveFile() = DriveFile(getString("id"), optString("name"), optString("mimeType"), optString("size").ifBlank { null }, optString("modifiedTime").ifBlank { null })
}
