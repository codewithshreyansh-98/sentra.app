package com.example.data.remote

import com.example.data.model.PoliceStation
import com.example.location.LocationTracker
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.POST
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class OverpassResponse(
    val elements: List<OverpassElement> = emptyList()
)

@JsonClass(generateAdapter = true)
data class OverpassCenter(
    val lat: Double = 0.0,
    val lon: Double = 0.0
)

@JsonClass(generateAdapter = true)
data class OverpassElement(
    val type: String = "",
    val id: Long = 0L,
    val lat: Double? = null,
    val lon: Double? = null,
    val center: OverpassCenter? = null,
    val tags: Map<String, String>? = null
)

interface OverpassRetrofitApi {
    @FormUrlEncoded
    @POST("api/interpreter")
    suspend fun queryNearbyPolice(
        @Field("data") query: String
    ): OverpassResponse
}

class PoliceDiscoveryRepository {
    private val api: OverpassRetrofitApi by lazy {
        val client = OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
        val moshi = Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
        Retrofit.Builder()
            .baseUrl("https://overpass-api.de/")
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(OverpassRetrofitApi::class.java)
    }

    suspend fun findNearbyPoliceStations(
        latitude: Double,
        longitude: Double,
        radiusMeters: Int = 8000
    ): Result<List<PoliceStation>> = withContext(Dispatchers.IO) {
        try {
            val query = """
                [out:json][timeout:12];
                (
                  node["amenity"="police"](around:$radiusMeters,$latitude,$longitude);
                  way["amenity"="police"](around:$radiusMeters,$latitude,$longitude);
                );
                out center 20;
            """.trimIndent()

            val response = api.queryNearbyPolice(query)
            val stations = response.elements.mapNotNull { el ->
                val elLat = el.lat ?: el.center?.lat ?: return@mapNotNull null
                val elLon = el.lon ?: el.center?.lon ?: return@mapNotNull null
                val tags = el.tags.orEmpty()
                val name = tags["name"]?.takeIf { it.isNotBlank() } ?: "Police Station"
                val addressParts = listOfNotNull(
                    tags["addr:housenumber"],
                    tags["addr:street"],
                    tags["addr:suburb"] ?: tags["addr:neighbourhood"],
                    tags["addr:city"] ?: tags["addr:town"],
                    tags["addr:state"]
                ).filter { it.isNotBlank() }
                val address = if (addressParts.isNotEmpty()) {
                    addressParts.joinToString(", ")
                } else {
                    tags["addr:full"]?.takeIf { it.isNotBlank() }
                        ?: String.format("%.4f, %.4f", elLat, elLon)
                }
                val phone = tags["phone"]
                    ?: tags["contact:phone"]
                    ?: tags["emergency:phone"]
                val distance = LocationTracker.haversineMeters(latitude, longitude, elLat, elLon)
                PoliceStation(
                    id = "${el.type}_${el.id}",
                    name = name,
                    address = address,
                    latitude = elLat,
                    longitude = elLon,
                    distanceMeters = distance,
                    phoneNumber = phone?.takeIf { it.isNotBlank() },
                    openingHours = tags["opening_hours"]
                )
            }.sortedBy { it.distanceMeters }

            Result.success(stations)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
