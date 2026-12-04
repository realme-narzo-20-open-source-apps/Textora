package com.textora.app

import android.app.Application
import android.graphics.Bitmap
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.textora.app.core.AppContainer
import java.io.File

class TextoraApp : Application(), ImageLoaderFactory {

  lateinit var container: AppContainer
    private set

  override fun onCreate() {
    super.onCreate()
    container = AppContainer(this)
  }

  override fun newImageLoader(): ImageLoader {
    val profile = container.deviceProfile
    return ImageLoader.Builder(this)
      .memoryCache {
        MemoryCache.Builder(this)
          .maxSizePercent(profile.coilMemoryCachePercent)
          .build()
      }
      .diskCache {
        DiskCache.Builder()
          .directory(File(cacheDir, "media_cache"))
          .maxSizeBytes(profile.coilDiskCacheMb * 1024L * 1024L)
          .build()
      }
      .bitmapConfig(if (profile.useRgb565Images) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888)
      .allowRgb565(profile.useRgb565Images)
      .allowHardware(!profile.useRgb565Images)
      .crossfade(120)
      .build()
  }
}
