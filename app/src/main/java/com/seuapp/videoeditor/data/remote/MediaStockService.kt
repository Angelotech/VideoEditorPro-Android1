package com.seuapp.videoeditor.data.remote

import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Query

data class PexelsVideoResponse(val videos: List<PexelsVideo>)
data class PexelsVideo(val id: Int, val width: Int, val height: Int, val image: String, val video_files: List<PexelsVideoFile>)
data class PexelsVideoFile(val id: Int, val quality: String, val file_type: String, val width: Int, val height: Int, val link: String)

data class PixabayVideoResponse(val hits: List<PixabayHit>)
data class PixabayHit(val id: Int, val tags: String, val videos: PixabayVideoSizes)
data class PixabayVideoSizes(val large: PixabayFile?, val medium: PixabayFile?, val small: PixabayFile?)
data class PixabayFile(val url: String, val width: Int, val height: Int)

interface PexelsApi {
    @GET("videos/search")
    suspend fun searchVideos(
        @Header("Authorization") apiKey: String,
        @Query("query") query: String,
        @Query("orientation") orientation: String = "portrait",
        @Query("per_page") perPage: Int = 15
    ): PexelsVideoResponse
}

interface PixabayApi {
    @GET("api/videos/")
    suspend fun searchVideos(
        @Query("key") apiKey: String,
        @Query("q") query: String,
        @Query("per_page") perPage: Int = 15
    ): PixabayVideoResponse
}

object StockMediaClient {
    val pexels: PexelsApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.pexels.com/")
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(PexelsApi::class.java)
    }

    val pixabay: PixabayApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://pixabay.com/")
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(PixabayApi::class.java)
    }
}
