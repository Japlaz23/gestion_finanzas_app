package com.gestionfinanzas.mobile

import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

data class AuthUser(val id: String, val name: String, val email: String)
data class AuthRequest(val name: String? = null, val email: String, val password: String)
data class Transaction(
    val id: String,
    val type: String,
    val amount: Double,
    val category: String,
    val description: String?,
    val occurredAt: String
)
data class CreateTransaction(
    val userId: String,
    val type: String,
    val amount: Double,
    val category: String,
    val description: String,
    val occurredAt: String
)
data class Category(val id: String, val name: String, val defaultCategory: Boolean)
data class Summary(
    val totalIncome: Double,
    val totalExpenses: Double,
    val balance: Double,
    val byCategory: List<CategoryTotal> = emptyList()
)
data class CategoryTotal(val category: String, val type: String, val total: Double)

interface FinanceApi {
    @POST("auth/register")
    suspend fun register(@Body request: AuthRequest): AuthUser

    @POST("auth/login")
    suspend fun login(@Body request: AuthRequest): AuthUser

    @GET("transactions")
    suspend fun transactions(@Query("userId") userId: String): List<Transaction>

    @POST("transactions")
    suspend fun createTransaction(@Body transaction: CreateTransaction): Transaction

    @DELETE("transactions/{id}")
    suspend fun deleteTransaction(@Path("id") id: String, @Query("userId") userId: String)

    @GET("categories")
    suspend fun categories(@Query("userId") userId: String): List<Category>

    @GET("summary")
    suspend fun summary(
        @Query("userId") userId: String,
        @Query("from") from: String,
        @Query("to") to: String
    ): Summary
}
