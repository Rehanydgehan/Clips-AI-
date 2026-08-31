package com.example.ai

import android.content.Context
import android.net.Uri
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody
import retrofit2.Retrofit
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import java.io.File
import java.util.concurrent.TimeUnit
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import okio.source
import kotlinx.serialization.json.*

@Serializable
data class GenerateContentRequest(
    val contents: List<Content>,
    val generationConfig: GenerationConfig? = null
)

@Serializable
data class Content(
    val parts: List<Part>
)

@Serializable
data class Part(
    val text: String? = null,
    val fileData: FileData? = null
)

@Serializable
data class FileData(
    val mimeType: String,
    val fileUri: String
)

@Serializable
data class GenerationConfig(
    val responseMimeType: String? = null,
    val responseSchema: JsonObject? = null,
    val temperature: Float? = null
)

@Serializable
data class GenerateContentResponse(
    val candidates: List<Candidate>? = null
)

@Serializable
data class Candidate(
    val content: Content? = null
)

@Serializable
data class UploadResponse(
    val file: GeminiFile
)

@Serializable
data class GeminiFile(
    val name: String,
    val uri: String,
    val mimeType: String,
    val state: String = "ACTIVE"
)

interface GeminiApiService {
    @POST("v1beta/models/gemini-3.5-flash:generateContent")
    suspend fun generateContent(
        @Query("key") apiKey: String,
        @Body request: GenerateContentRequest
    ): GenerateContentResponse

    @POST("upload/v1beta/files?uploadType=media")
    suspend fun uploadFile(
        @Query("key") apiKey: String,
        @Body requestBody: RequestBody
    ): UploadResponse

    @GET("v1beta/{name}")
    suspend fun getFile(
        @Path("name", encoded = true) name: String,
        @Query("key") apiKey: String
    ): GeminiFile
}

object RetrofitClient {
    private const val BASE_URL = "https://generativelanguage.googleapis.com/"

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(120, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .build()

    val service: GeminiApiService by lazy {
        val json = Json { ignoreUnknownKeys = true }
        val retrofit = Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
        retrofit.create(GeminiApiService::class.java)
    }
}

class ViralClipsAiService {

    suspend fun analyzeVideo(
        context: Context,
        videoUri: Uri,
        mimeType: String,
        onProgress: (String) -> Unit
    ): String = withContext(Dispatchers.IO) {
        val apiKey = BuildConfig.GEMINI_API_KEY
        if (apiKey.isEmpty() || apiKey == "MY_GEMINI_API_KEY") {
            throw Exception("Gemini API Key is missing. Please configure it in AI Studio Secrets.")
        }

        // 1. Upload the video
        onProgress("Uploading video for analysis...")
        val fileDescriptor = context.contentResolver.openAssetFileDescriptor(videoUri, "r")
            ?: throw Exception("Could not read video file")
        
        val fileLength = fileDescriptor.length
        
        // We need a RequestBody that reads from the InputStream
        val requestBody = object : RequestBody() {
            override fun contentType() = mimeType.toMediaType()
            override fun contentLength() = fileLength
            override fun writeTo(sink: okio.BufferedSink) {
                context.contentResolver.openInputStream(videoUri)?.use { input ->
                    sink.writeAll(input.source())
                }
            }
        }

        val uploadResponse = RetrofitClient.service.uploadFile(
            apiKey = apiKey,
            requestBody = requestBody
        )
        
        var geminiFile = uploadResponse.file

        // Poll for ACTIVE state
        while (geminiFile.state == "PROCESSING") {
            onProgress("Processing video in Gemini (state = ${geminiFile.state})...")
            kotlinx.coroutines.delay(5000)
            geminiFile = RetrofitClient.service.getFile(geminiFile.name, apiKey)
        }
        
        if (geminiFile.state == "FAILED") {
            throw Exception("Gemini failed to process the video.")
        }
        
        onProgress("Analyzing viral moments...")
        
        val schema = buildJsonObject {
            put("type", "OBJECT")
            putJsonObject("properties") {
                putJsonObject("summary") { put("type", "STRING") }
                putJsonObject("language") { put("type", "STRING") }
                putJsonObject("overallTopic") { put("type", "STRING") }
                putJsonObject("clips") {
                    put("type", "ARRAY")
                    putJsonObject("items") {
                        put("type", "OBJECT")
                        putJsonObject("properties") {
                            putJsonObject("startTime") { put("type", "NUMBER") }
                            putJsonObject("endTime") { put("type", "NUMBER") }
                            putJsonObject("title") { put("type", "STRING") }
                            putJsonObject("description") { put("type", "STRING") }
                            putJsonObject("viralScore") { put("type", "INTEGER") }
                            putJsonObject("reason") { put("type", "STRING") }
                            putJsonObject("hook") { put("type", "STRING") }
                            putJsonObject("hashtags") {
                                put("type", "ARRAY")
                                putJsonObject("items") { put("type", "STRING") }
                            }
                        }
                    }
                }
            }
        }

        val prompt = """
            Analyze this video and identify the most engaging, viral moments. 
            For each clip, provide the start and end time in seconds (as numbers), a title, description, a viral score from 0-100, the reason why it would go viral, a strong hook, and hashtags.
            Ensure end time is strictly greater than start time, and timestamps are within the video duration.
        """.trimIndent()

        val request = GenerateContentRequest(
            contents = listOf(
                Content(
                    parts = listOf(
                        Part(fileData = FileData(mimeType = geminiFile.mimeType, fileUri = geminiFile.uri)),
                        Part(text = prompt)
                    )
                )
            ),
            generationConfig = GenerationConfig(
                responseMimeType = "application/json",
                responseSchema = schema,
                temperature = 0.2f
            )
        )

        val response = RetrofitClient.service.generateContent(apiKey, request)
        
        val textResponse = response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
            ?: throw Exception("No response from AI")

        return@withContext textResponse
    }
}
