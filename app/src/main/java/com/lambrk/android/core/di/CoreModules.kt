package com.lambrk.android.core.di

import com.lambrk.android.core.config.AppConfig
import android.content.Context
import androidx.room.Room
import com.chuckerteam.chucker.api.ChuckerCollector
import com.chuckerteam.chucker.api.ChuckerInterceptor
import com.chuckerteam.chucker.api.RetentionManager
import com.lambrk.android.BuildConfig
import com.lambrk.android.core.database.dao.ConversationDao
import com.lambrk.android.core.database.LambrkDatabase
import com.lambrk.android.core.database.dao.PostDao
import com.lambrk.android.core.database.dao.SearchDao
import com.lambrk.android.core.network.AuthInterceptor
import com.lambrk.android.core.network.TokenAuthenticator
import com.lambrk.android.core.network.api.*
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        coerceInputValues = true
        isLenient = true
    }

    @Provides
    @Singleton
    fun provideChuckerInterceptor(@ApplicationContext context: Context): ChuckerInterceptor =
        ChuckerInterceptor.Builder(context)
            .collector(
                ChuckerCollector(
                    context = context,
                    showNotification = true,
                    retentionPeriod = RetentionManager.Period.ONE_DAY,
                )
            )
            .redactHeaders("Authorization", "Cookie")
            .build()

    @Provides
    @Singleton
    fun provideOkHttp(
        authInterceptor: AuthInterceptor,
        tokenAuthenticator: TokenAuthenticator,
        chuckerInterceptor: ChuckerInterceptor,
        rateLimitInterceptor: com.lambrk.android.core.network.RateLimitInterceptor,
        offlineStore: com.lambrk.android.core.offline.OfflineStore,
    ): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(rateLimitInterceptor)
        .addInterceptor(authInterceptor)
        // So that work done with the app off screen doesn't show this account as online.
        .addInterceptor { chain ->
            val request = chain.request()
            val onScreen =
                androidx.lifecycle.ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)
            if (onScreen || !request.url.encodedPath.contains("/api/")) chain.proceed(request)
            else chain.proceed(request.newBuilder().header("X-Background", "1").build())
        }
        // Encrypted chat attachments are opened here, for pictures and downloads alike.
        .addInterceptor(com.lambrk.android.core.crypto.E2eeFiles)
        // After the line above, so saved attachments are the locked bytes.
        .addInterceptor(offlineStore)
        // Below the two above, which only pass a file on once they have all of it.
        .addInterceptor(com.lambrk.android.core.network.ProgressInterceptor)
        // After auth so the final request is recorded. Only API calls: the same client loads every image and video
        // (Coil), and copying those bodies into the inspector's database made scrolling stutter in debug builds.
        .addInterceptor { chain ->
            val path = chain.request().url.encodedPath
            if (path.contains("/api/") && !path.endsWith("/attachments")) chuckerInterceptor.intercept(chain) else chain.proceed(chain.request())
        }
        .authenticator(tokenAuthenticator)
        .addInterceptor(
            HttpLoggingInterceptor().apply {
                level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BASIC else HttpLoggingInterceptor.Level.NONE
            }
        )
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS) // media uploads
        .pingInterval(25, TimeUnit.SECONDS)  // keeps the STOMP websocket alive
        .build()

    @Provides
    @Singleton
    fun provideRetrofit(client: OkHttpClient, json: Json): Retrofit = Retrofit.Builder()
        .baseUrl(AppConfig.apiBaseUrl)
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()

    @Provides
    @Singleton
    fun updateApi(r: Retrofit): com.lambrk.android.core.network.api.UpdateApi =
        r.create(com.lambrk.android.core.network.api.UpdateApi::class.java)

    @Provides
    @Singleton
    fun authApi(r: Retrofit): AuthApi = r.create(AuthApi::class.java)
    @Provides
    @Singleton
    fun crashApi(r: Retrofit): com.lambrk.android.core.network.api.CrashApi =
        r.create(com.lambrk.android.core.network.api.CrashApi::class.java)

    @Provides
    @Singleton
    fun e2eeApi(r: Retrofit): com.lambrk.android.core.network.api.E2eeApi =
        r.create(com.lambrk.android.core.network.api.E2eeApi::class.java)

    @Provides
    @Singleton
    fun ageApi(r: Retrofit): com.lambrk.android.core.network.api.AgeApi = r.create(com.lambrk.android.core.network.api.AgeApi::class.java)
    @Provides
    @Singleton
    fun analyticsApi(r: Retrofit): com.lambrk.android.core.network.api.AnalyticsApi =
        r.create(com.lambrk.android.core.network.api.AnalyticsApi::class.java)

    @Provides
    @Singleton
    fun videoApi(r: Retrofit): com.lambrk.android.core.network.api.VideoApi =
        r.create(com.lambrk.android.core.network.api.VideoApi::class.java)

    @Provides
    @Singleton
    fun linkApi(r: Retrofit): com.lambrk.android.core.network.api.LinkApi =
        r.create(com.lambrk.android.core.network.api.LinkApi::class.java)

    @Provides
    @Singleton
    fun postApi(r: Retrofit): PostApi = r.create(PostApi::class.java)
    @Provides
    @Singleton
    fun voteApi(r: Retrofit): VoteApi = r.create(VoteApi::class.java)
    @Provides
    @Singleton
    fun commentApi(r: Retrofit): CommentApi = r.create(CommentApi::class.java)
    @Provides
    @Singleton
    fun communityApi(r: Retrofit): CommunityApi = r.create(CommunityApi::class.java)
    @Provides
    @Singleton
    fun notificationApi(r: Retrofit): NotificationApi = r.create(NotificationApi::class.java)
    @Provides
    @Singleton
    fun bookmarkApi(r: Retrofit): BookmarkApi = r.create(BookmarkApi::class.java)
    @Provides
    @Singleton
    fun mediaApi(r: Retrofit): MediaApi = r.create(MediaApi::class.java)
    @Provides
    @Singleton
    fun reportApi(r: Retrofit): ReportApi = r.create(ReportApi::class.java)
    @Provides
    @Singleton
    fun userApi(r: Retrofit): UserApi = r.create(UserApi::class.java)
    @Provides
    @Singleton
    fun messageApi(r: Retrofit): MessageApi = r.create(MessageApi::class.java)
    @Provides
    @Singleton
    fun searchApi(r: Retrofit): SearchApi = r.create(SearchApi::class.java)
    @Provides
    @Singleton
    fun storyApi(r: Retrofit): StoryApi = r.create(StoryApi::class.java)
}

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): LambrkDatabase =
        Room.databaseBuilder(context, LambrkDatabase::class.java, "lambrk.db")
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()

    @Provides
    fun postDao(db: LambrkDatabase): PostDao = db.postDao()
    @Provides
    fun searchDao(db: LambrkDatabase): SearchDao = db.searchDao()
    @Provides
    fun conversationDao(db: LambrkDatabase): ConversationDao = db.conversationDao()
}
