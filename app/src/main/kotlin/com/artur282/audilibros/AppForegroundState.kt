package com.artur282.audilibros

import android.app.Activity
import android.app.Application
import android.os.Bundle

/**
 * Estado de primer plano de la app, enchufado a
 * [Application.ActivityLifecycleCallbacks] por [AudilibrosApp]. La cola de
 * conversión lo consulta para no encolar capítulos con la app en segundo plano:
 * en Android 12+ el sistema no deja arrancar ahí un servicio en primer plano
 * `mediaProcessing` y el capítulo fallaría con un error evitable.
 */
internal class AppForegroundState : Application.ActivityLifecycleCallbacks {

    private val counter = ForegroundCounter()

    val isInForeground: Boolean get() = counter.isInForeground

    override fun onActivityStarted(activity: Activity) = counter.onStarted()

    override fun onActivityStopped(activity: Activity) = counter.onStopped()

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit

    override fun onActivityResumed(activity: Activity) = Unit

    override fun onActivityPaused(activity: Activity) = Unit

    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

    override fun onActivityDestroyed(activity: Activity) = Unit
}
