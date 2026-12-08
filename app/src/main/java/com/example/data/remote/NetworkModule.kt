package com.example.data.remote

import com.example.BuildConfig
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

object NetworkModule {

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val verificationErrorEnvelopeAdapter = moshi.adapter<ApiEnvelopeDto<VerificationUploadResponseDto>>(
        Types.newParameterizedType(
            ApiEnvelopeDto::class.java,
            VerificationUploadResponseDto::class.java
        )
    )

    private val genericErrorEnvelopeAdapter = moshi.adapter<ApiEnvelopeDto<Any>>(
        Types.newParameterizedType(
            ApiEnvelopeDto::class.java,
            Any::class.java
        )
    )

    fun parseVerificationUploadErrorEnvelope(rawJson: String?): ApiEnvelopeDto<VerificationUploadResponseDto>? {
        if (rawJson.isNullOrBlank()) return null
        return runCatching { verificationErrorEnvelopeAdapter.fromJson(rawJson) }.getOrNull()
    }

    fun parseErrorMessage(rawJson: String?): String? {
        if (rawJson.isNullOrBlank()) return null
        return runCatching { genericErrorEnvelopeAdapter.fromJson(rawJson)?.message }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
    }

    fun normalizeBaseUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim().ifBlank { BuildConfig.OUTBROKER_API_BASE_URL }
        val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "https://$trimmed"
        }
        return if (withScheme.endsWith("/")) withScheme else "$withScheme/"
    }

    fun createApi(baseUrl: String = BuildConfig.OUTBROKER_API_BASE_URL): OutbrokerSpringApi {
        val logging = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) {
                HttpLoggingInterceptor.Level.BASIC
            } else {
                HttpLoggingInterceptor.Level.NONE
            }
        }

        val okHttp = OkHttpClient.Builder()
            .addInterceptor(logging)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()

        return Retrofit.Builder()
            .baseUrl(normalizeBaseUrl(baseUrl))
            .client(okHttp)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(OutbrokerSpringApi::class.java)
    }
}
