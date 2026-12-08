package com.developersforrum.company.app.data.remote

import android.util.Base64
import com.developersforrum.company.app.BuildConfig
import com.developersforrum.company.app.nativecore.NativeAuthEngine
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.ConnectionSpec
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.TlsVersion
import okio.Buffer
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.security.SecureRandom
import java.util.concurrent.TimeUnit

object NetworkClientFactory {

    private val random = SecureRandom()

    private fun generateNonce(): String {
        val bytes = ByteArray(16)
        random.nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING)
    }

    fun normalizedBaseUrl(): String {
        val raw = BuildConfig.TELEFAM_API_BASE_URL.trim()
        return if (raw.endsWith("/")) raw else "$raw/"
    }

    fun resolveMediaUrl(relativeOrFull: String): String {
        if (relativeOrFull.isBlank()) return ""
        if (relativeOrFull.startsWith("http://") || relativeOrFull.startsWith("https://") || relativeOrFull.startsWith("file://")) {
            return relativeOrFull
        }
        val base = normalizedBaseUrl().trimEnd('/')
        val path = if (relativeOrFull.startsWith("/")) relativeOrFull else "/$relativeOrFull"
        return "$base$path"
    }

    fun createOkHttpClient(
        deviceIdProvider: () -> Pair<String, String>,
        bearerTokenProvider: () -> String? = { null }
    ): OkHttpClient {
        val signingInterceptor = Interceptor { chain ->
            val original = chain.request()
            val (deviceId, hmacSecret) = deviceIdProvider()
            val timestamp = (System.currentTimeMillis() / 1000L).toString()
            val nonce = generateNonce()

            val bodyBytes = original.body?.let { body ->
                val isLargeUpload = original.url.encodedPath == "/api/v1/media/upload" ||
                    body.contentLength() > 1_048_576L
                if (isLargeUpload) {
                    ByteArray(0)
                } else {
                    val buffer = Buffer()
                    body.writeTo(buffer)
                    buffer.readByteArray()
                }
            } ?: ByteArray(0)

            val signature = NativeAuthEngine.signRequestEnvelopeBytes(
                method = original.method,
                path = original.url.encodedPath,
                timestampSec = timestamp,
                nonce = nonce,
                deviceId = deviceId,
                bodyBytes = bodyBytes,
                hmacSecret = hmacSecret
            )

            val builder = original.newBuilder()
                .header("Accept", "application/json")
                .header("X-Platform", "android")
                .header("X-Device-Id", deviceId)
                .header("X-Telefam-Timestamp", timestamp)
                .header("X-Telefam-Nonce", nonce)
                .header("X-Telefam-Signature", signature)

            if (original.header("Authorization").isNullOrBlank()) {
                val bearer = bearerTokenProvider()
                if (!bearer.isNullOrBlank()) {
                    builder.header("Authorization", "Bearer $bearer")
                }
            }

            chain.proceed(builder.build())
        }

        val tlsSpec = ConnectionSpec.Builder(ConnectionSpec.MODERN_TLS)
            .tlsVersions(TlsVersion.TLS_1_3, TlsVersion.TLS_1_2)
            .build()

        return OkHttpClient.Builder()
            .connectionSpecs(listOf(tlsSpec, ConnectionSpec.COMPATIBLE_TLS))
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(45, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .addInterceptor(signingInterceptor)
            .build()
    }

    fun createUploadOkHttpClient(
        deviceIdProvider: () -> Pair<String, String>,
        bearerTokenProvider: () -> String? = { null }
    ): OkHttpClient {
        return createOkHttpClient(deviceIdProvider, bearerTokenProvider).newBuilder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(180, TimeUnit.SECONDS)
            .writeTimeout(180, TimeUnit.SECONDS)
            .build()
    }

    fun createApi(
        deviceIdProvider: () -> Pair<String, String>,
        bearerTokenProvider: () -> String? = { null }
    ): TelefamAuthApi {
        val client = createOkHttpClient(deviceIdProvider, bearerTokenProvider)
        val moshi = Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()

        return Retrofit.Builder()
            .baseUrl(normalizedBaseUrl())
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(TelefamAuthApi::class.java)
    }

    fun createUploadApi(
        deviceIdProvider: () -> Pair<String, String>,
        bearerTokenProvider: () -> String? = { null }
    ): TelefamAuthApi {
        val client = createUploadOkHttpClient(deviceIdProvider, bearerTokenProvider)
        val moshi = Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()

        return Retrofit.Builder()
            .baseUrl(normalizedBaseUrl())
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(TelefamAuthApi::class.java)
    }
}
