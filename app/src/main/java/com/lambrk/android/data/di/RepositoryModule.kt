package com.lambrk.android.data.di

import com.lambrk.android.data.repository.*
import com.lambrk.android.domain.repository.*
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
    @Binds
    abstract fun auth(impl: AuthRepositoryImpl): AuthRepository

    @Binds
    abstract fun posts(impl: PostRepositoryImpl): PostRepository

    @Binds
    abstract fun comments(impl: CommentRepositoryImpl): CommentRepository

    @Binds
    abstract fun communities(impl: CommunityRepositoryImpl): CommunityRepository

    @Binds
    abstract fun users(impl: UserRepositoryImpl): UserRepository

    @Binds
    abstract fun notifications(impl: NotificationRepositoryImpl): NotificationRepository

    @Binds
    abstract fun messages(impl: MessageRepositoryImpl): MessageRepository

    @Binds
    abstract fun search(impl: SearchRepositoryImpl): SearchRepository

    @Binds
    abstract fun discover(impl: DiscoverRepositoryImpl): DiscoverRepository

    @Binds
    abstract fun files(impl: FileRepositoryImpl): FileRepository
}
