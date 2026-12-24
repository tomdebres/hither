package com.tomdebres.hither.session

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.CompletableDeferred

/**
 * Whether Hither may reach the home network (DECISIONS 418). Android 17 blocks an app's calls to the TV's own network until
 * the person allows them (`ACCESS_LOCAL_NETWORK`, for apps that target it); before that every app may.
 */
interface HomeNetworkAccess {
    val allowed: Boolean

    /** Asks the person, once; whether it is allowed after. Android itself stops asking after two refusals. */
    suspend fun ask(): Boolean

    /** Before Android 17, and in tests that are not about it. */
    object Open : HomeNetworkAccess {
        override val allowed = true
        override suspend fun ask() = true
    }
}

/** The system's own question, put by whichever activity is up ([attach]). */
class SystemHomeNetworkAccess(private val context: Context) : HomeNetworkAccess {
    private var launcher: ActivityResultLauncher<String>? = null
    private var asked: CompletableDeferred<Unit>? = null

    override val allowed: Boolean
        get() = Build.VERSION.SDK_INT < Build.VERSION_CODES.CINNAMON_BUN ||
            context.checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED

    override suspend fun ask(): Boolean {
        if (allowed) return true
        val question = asked ?: launcher?.let { up ->
            CompletableDeferred<Unit>().also {
                asked = it
                up.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
            }
        }
        question?.await()
        return allowed
    }

    /** Called from [activity]'s `onCreate`: a question still up when the activity is made again is answered to the new one. */
    fun attach(activity: ComponentActivity) {
        val mine = activity.registerForActivityResult(ActivityResultContracts.RequestPermission()) { answered() }
        launcher = mine
        activity.lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) {
                if (launcher === mine) launcher = null
                // Gone for good, its question with it: nobody is left waiting.
                if (!activity.isChangingConfigurations) answered()
            }
        })
    }

    private fun answered() {
        asked?.complete(Unit)
        asked = null
    }
}
