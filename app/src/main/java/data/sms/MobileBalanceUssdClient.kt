package com.gebetabirr.ethiopia.data.sms

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.telephony.TelephonyManager
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import com.gebetabirr.ethiopia.domain.model.MobileNetwork
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@Singleton
class MobileBalanceUssdClient @Inject constructor(
    @ApplicationContext private val context: Context
) {
    suspend fun request(network: MobileNetwork): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            throw MobileBalanceUssdException(Failure.UNSUPPORTED)
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            throw MobileBalanceUssdException(Failure.PERMISSION_REQUIRED)
        }
        val telephonyManager = context.getSystemService(TelephonyManager::class.java)
            ?: throw MobileBalanceUssdException(Failure.UNAVAILABLE)

        return try {
            withTimeout(USSD_TIMEOUT_MS) {
                requestUssd(telephonyManager, network.ussdCode)
            }
        } catch (timeout: TimeoutCancellationException) {
            throw MobileBalanceUssdException(Failure.REQUEST_FAILED, timeout)
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    @SuppressLint("MissingPermission")
    private suspend fun requestUssd(telephonyManager: TelephonyManager, code: String): String =
        suspendCancellableCoroutine { continuation ->
            val callback = object : TelephonyManager.UssdResponseCallback() {
                override fun onReceiveUssdResponse(
                    telephonyManager: TelephonyManager,
                    request: String,
                    response: CharSequence
                ) {
                    if (continuation.isActive) continuation.resume(response.toString())
                }

                override fun onReceiveUssdResponseFailed(
                    telephonyManager: TelephonyManager,
                    request: String,
                    failureCode: Int
                ) {
                    if (continuation.isActive) {
                        continuation.resumeWithException(
                            MobileBalanceUssdException(Failure.REQUEST_FAILED)
                        )
                    }
                }
            }
            try {
                telephonyManager.sendUssdRequest(code, callback, Handler(Looper.getMainLooper()))
            } catch (error: SecurityException) {
                if (continuation.isActive) {
                    continuation.resumeWithException(
                        MobileBalanceUssdException(Failure.PERMISSION_REQUIRED, error)
                    )
                }
            } catch (error: Exception) {
                if (continuation.isActive) {
                    continuation.resumeWithException(
                        MobileBalanceUssdException(Failure.REQUEST_FAILED, error)
                    )
                }
            }
        }

    private companion object {
        const val USSD_TIMEOUT_MS = 45_000L
    }

    enum class Failure {
        PERMISSION_REQUIRED,
        UNSUPPORTED,
        UNAVAILABLE,
        REQUEST_FAILED
    }

    class MobileBalanceUssdException(
        val failure: Failure,
        cause: Throwable? = null
    ) : IOException(failure.name, cause)
}
