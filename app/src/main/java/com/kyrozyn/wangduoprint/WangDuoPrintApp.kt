package com.kyrozyn.wangduoprint

import android.app.Application
import com.kyrozyn.wangduoprint.di.AppContainer

class WangDuoPrintApp : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
}
