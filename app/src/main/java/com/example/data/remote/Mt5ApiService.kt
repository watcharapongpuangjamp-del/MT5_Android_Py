package com.example.data.remote

import com.example.data.model.AccountSummaryResponse
import com.example.data.model.LoginRequest
import com.example.data.model.MarketHistoryResponse
import com.example.data.model.OrderCloseResponse
import com.example.data.model.OrderExecuteRequest
import com.example.data.model.OrderModifyRequest
import com.example.data.model.OrderResponse
import com.example.data.model.PositionDto
import com.example.data.model.TelegramAlertPreferences
import com.example.data.model.TelegramStatusResponse
import com.example.data.model.TelegramTestRequest
import com.example.data.model.TelegramTestResponse
import com.example.data.model.TokenResponse
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Retrofit contract interface aligned with FastAPI backend endpoints (/api/v1/...).
 */
interface Mt5ApiService {

  @POST("api/v1/auth/login")
  suspend fun login(@Body request: LoginRequest): Response<TokenResponse>

  @GET("api/v1/account/summary")
  suspend fun getAccountSummary(
    @Header("Authorization") bearerToken: String
  ): Response<AccountSummaryResponse>

  @POST("api/v1/orders")
  suspend fun executeOrder(
    @Header("Authorization") bearerToken: String,
    @Body request: OrderExecuteRequest,
  ): Response<OrderResponse>

  @PATCH("api/v1/orders/{ticket}")
  suspend fun modifyOrder(
    @Header("Authorization") bearerToken: String,
    @Path("ticket") ticket: Long,
    @Body request: OrderModifyRequest,
  ): Response<PositionDto>

  @DELETE("api/v1/orders/{ticket}")
  suspend fun closeOrder(
    @Header("Authorization") bearerToken: String,
    @Path("ticket") ticket: Long,
    @Query("volume") volume: Double? = null,
  ): Response<OrderCloseResponse>

  @GET("api/v1/telegram/settings")
  suspend fun getTelegramSettings(
    @Header("Authorization") bearerToken: String
  ): Response<TelegramStatusResponse>

  @PUT("api/v1/telegram/settings")
  suspend fun updateTelegramSettings(
    @Header("Authorization") bearerToken: String,
    @Body request: TelegramAlertPreferences,
  ): Response<TelegramStatusResponse>

  @POST("api/v1/telegram/test")
  suspend fun sendTelegramTest(
    @Header("Authorization") bearerToken: String,
    @Body request: TelegramTestRequest = TelegramTestRequest(),
  ): Response<TelegramTestResponse>

  @GET("api/v1/market/history")
  suspend fun getMarketHistory(
    @Header("Authorization") bearerToken: String,
    @Query("symbol") symbol: String,
    @Query("timeframe") timeframe: String,
    @Query("count") count: Int = 60,
  ): Response<MarketHistoryResponse>
}
