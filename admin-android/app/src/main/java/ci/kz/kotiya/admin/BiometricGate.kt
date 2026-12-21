package ci.kz.kotiya.admin

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal

/**
 * 指纹锁：用系统 BiometricPrompt（不加 androidx.biometric 依赖，
 * 也不要求 FragmentActivity）。API 30+ 用强生物识别（BIOMETRIC_STRONG，
 * 弱面容不算数）或设备凭据（PIN/图案/密码）；API 29 系统不给强度选择，
 * 只能弱生物识别 + 设备凭据；API 28 只有指纹 + 取消按钮、无密码兜底，
 * 可用性从严判防锁死（见 availability）；更低版本不支持（设置里会提示）。
 */
object BiometricGate {

    /**
     * 返回 (是否可用, 不可用原因)。
     * 个别 OEM 的 canAuthenticate/系统服务会抛异常：锁屏自动解锁路径
     * 若在此崩溃会冷启动崩溃循环把人锁死，故兜底为不可用。
     * 注意不可用 != 放行：上层 tryUnlock 保持锁定（fail-closed），
     * 只提示原因；逃生口是锁屏页「退出登录并关闭指纹锁」（清会话）。
     */
    fun availability(context: Context): Pair<Boolean, String> =
        try {
            availabilityInternal(context)
        } catch (e: Exception) {
            false to "生物识别不可用（${e.message ?: "系统异常"}）"
        }

    @Suppress("DEPRECATION") // API 28 FingerprintManager、API 29 canAuthenticate() 均为旧 API
    private fun availabilityInternal(context: Context): Pair<Boolean, String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return false to "系统版本太低，指纹锁需要 Android 9 以上"
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val manager = context.getSystemService(BiometricManager::class.java)
                ?: return false to "设备不支持生物识别"
            val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                manager.canAuthenticate(
                    BiometricManager.Authenticators.BIOMETRIC_STRONG or
                        BiometricManager.Authenticators.DEVICE_CREDENTIAL,
                )
            } else {
                manager.canAuthenticate()
            }
            return when (result) {
                BiometricManager.BIOMETRIC_SUCCESS -> true to ""
                BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE ->
                    false to "设备没有指纹/面容硬件"
                BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE ->
                    false to "生物识别硬件暂时不可用"
                BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED ->
                    false to "还没录入强生物识别（指纹/面容）或锁屏密码，请先到系统设置里录入"
                else -> false to "生物识别不可用（$result）"
            }
        }
        // API 28：BiometricPrompt 只有指纹、没有锁屏密码兜底，指纹被删/
        // 硬件损坏/永久锁定时若还判可用，就会把人锁死在锁屏外（只能重试
        // 一个永远过不了的验证）。可用性从严判：硬件在、已录入指纹、且设了
        // 锁屏密码（指纹永久锁定时靠锁屏密码解锁手机重置生物识别）三者齐全
        // 才算可用；任一不满足返回不可用——开启时被拦下，已开启的保持锁定
        // 并提示（不再自动关锁放行），逃生口是锁屏页退出登录清会话。
        val hasFingerprint = context.packageManager
            .hasSystemFeature(PackageManager.FEATURE_FINGERPRINT)
        if (!hasFingerprint) return false to "设备没有指纹硬件"
        // 指纹是否已录入：compileSdk 37 已移除 FingerprintManager 的编译引用，
        // 但 API 28 设备运行时该类还在，用反射调 hasEnrolledFingerprints 真查，
        // 不再硬编码 enrolled=true 假检查。反射失败/查不到一律按未录入处理
        // （fail-closed：宁可拦下开启，也不把人锁死或假装已录入）。
        if (!hasEnrolledFingerprintReflective(context)) {
            return false to "还没录入指纹，请先到系统设置里录入" +
                "（Android 9 无锁屏密码兜底，未录入不能开指纹锁）"
        }
        val deviceSecure = context.getSystemService(KeyguardManager::class.java)
            ?.isDeviceSecure == true
        if (!deviceSecure) {
            return false to "还没设锁屏密码：Android 9 指纹锁无密码兜底，" +
                "请先设锁屏密码再开，防指纹失效锁死"
        }
        return true to ""
    }

    /**
     * API 28 反射查指纹录入状态：getSystemService("fingerprint") 拿到
     * FingerprintManager 后反射调 isHardwareDetected/hasEnrolledFingerprints。
     * 任一步失败返回 false（按未录入/不可用处理，不假装可用）。
     */
    private fun hasEnrolledFingerprintReflective(context: Context): Boolean =
        try {
            val manager = context.getSystemService("fingerprint") ?: return false
            val clazz = manager.javaClass
            val hardware = clazz.getMethod("isHardwareDetected")
                .invoke(manager) as? Boolean ?: false
            if (!hardware) {
                false
            } else {
                clazz.getMethod("hasEnrolledFingerprints")
                    .invoke(manager) as? Boolean ?: false
            }
        } catch (e: Exception) {
            false
        }

    /**
     * 弹出验证。onSuccess / onError 都在主线程回调。
     * 用户取消也走 onError（带系统文案）。
     */
    fun authenticate(
        activity: Activity,
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            onError("系统版本太低，指纹锁需要 Android 9 以上")
            return
        }
        // Activity 正在销毁/个别 OEM 构建或调起验证会抛异常，转 onError 不崩
        try {
            authenticateInternal(activity, title, subtitle, onSuccess, onError)
        } catch (e: Exception) {
            onError("无法调起验证：${e.message ?: "系统异常"}")
        }
    }

    private fun authenticateInternal(
        activity: Activity,
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
    ) {
        val executor = activity.mainExecutor
        val builder = BiometricPrompt.Builder(activity)
            .setTitle(title)
            .setSubtitle(subtitle)
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
                builder.setAllowedAuthenticators(
                    BiometricManager.Authenticators.BIOMETRIC_STRONG or
                        BiometricManager.Authenticators.DEVICE_CREDENTIAL,
                )
            }
            Build.VERSION.SDK_INT == Build.VERSION_CODES.Q -> {
                @Suppress("DEPRECATION")
                builder.setDeviceCredentialAllowed(true)
            }
            else -> {
                builder.setNegativeButton("取消", executor) { _, _ ->
                    onError("已取消验证")
                }
            }
        }
        val prompt = builder.build()
        prompt.authenticate(
            CancellationSignal(),
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(
                    result: BiometricPrompt.AuthenticationResult?,
                ) {
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                    onError(errString?.toString()?.takeIf { it.isNotBlank() } ?: "验证失败")
                }

                override fun onAuthenticationFailed() {
                    // 单次识别失败不结束，系统提示继续重试
                }
            },
        )
    }
}
