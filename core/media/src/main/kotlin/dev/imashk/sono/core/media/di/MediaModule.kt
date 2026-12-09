package dev.imashk.sono.core.media.di

import dagger.BindsOptionalOf
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.imashk.sono.core.media.PlaybackWidgetNotifier

@Module
@InstallIn(SingletonComponent::class)
abstract class MediaModule {

    @BindsOptionalOf
    abstract fun bindPlaybackWidgetNotifier(): PlaybackWidgetNotifier
}
