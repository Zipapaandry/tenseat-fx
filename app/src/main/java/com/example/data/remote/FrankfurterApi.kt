package com.example.data.remote

import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class FrankfurterResponse(
    val amount: Double = 1.0,
    val base: String = "USD",
    val date: String = "",
    val rates: Map<String, Double> = emptyMap()
)

@JsonClass(generateAdapter = true)
data class GoldSpotResponse(
    val price: Double = 0.0,
    val symbol: String = "XAU",
    val updatedAt: String = ""
)

interface GoldPriceApi {
    @GET("price/XAU")
    suspend fun getGoldSpot(): GoldSpotResponse

    @GET("price/BTC")
    suspend fun getBtcSpot(): GoldSpotResponse

    companion object {
        private const val BASE_URL = "https://api.gold-api.com/"

        fun create(): GoldPriceApi {
            val client = OkHttpClient.Builder()
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(8, TimeUnit.SECONDS)
                .build()

            val moshi = Moshi.Builder()
                .addLast(KotlinJsonAdapterFactory())
                .build()

            return Retrofit.Builder()
                .baseUrl(BASE_URL)
                .client(client)
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
                .create(GoldPriceApi::class.java)
        }
    }
}

@JsonClass(generateAdapter = true)
data class CoinbaseSpotData(
    val base: String = "BTC",
    val currency: String = "USD",
    val amount: String = "0.0"
)

@JsonClass(generateAdapter = true)
data class CoinbaseSpotResponse(
    val data: CoinbaseSpotData = CoinbaseSpotData()
)

interface CoinbaseSpotApi {
    @GET("v2/prices/BTC-USD/spot")
    suspend fun getBtcUsdSpot(): CoinbaseSpotResponse

    companion object {
        private const val BASE_URL = "https://api.coinbase.com/"

        fun create(): CoinbaseSpotApi {
            val client = OkHttpClient.Builder()
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(8, TimeUnit.SECONDS)
                .build()

            val moshi = Moshi.Builder()
                .addLast(KotlinJsonAdapterFactory())
                .build()

            return Retrofit.Builder()
                .baseUrl(BASE_URL)
                .client(client)
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
                .create(CoinbaseSpotApi::class.java)
        }
    }
}

interface FrankfurterApi {
    @GET("v1/latest")
    suspend fun getLatestRates(
        @Query("base") base: String = "USD",
        @Query("symbols") symbols: String = "EUR,GBP,JPY,CHF,AUD,CAD,NZD"
    ): FrankfurterResponse

    companion object {
        private const val BASE_URL = "https://api.frankfurter.dev/"

        fun create(): FrankfurterApi {
            val client = OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .build()

            val moshi = Moshi.Builder()
                .addLast(KotlinJsonAdapterFactory())
                .build()

            return Retrofit.Builder()
                .baseUrl(BASE_URL)
                .client(client)
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
                .create(FrankfurterApi::class.java)
        }
    }
}
