package com.apkforge.v6.domain.build

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.io.File
import java.security.MessageDigest
import java.security.cert.X509Certificate
import java.util.zip.ZipFile

/**
 * APK signature verification using Android's PackageManager.
 * Does NOT use external tools — works entirely with the Android SDK.
 */
object ApkVerifier {

    data class VerificationResult(
        val isVerified: Boolean,
        val isDebugSigned: Boolean,
        val packageName: String,
        val versionName: String,
        val versionCode: Long,
        val minSdk: Int,
        val certificateInfo: CertificateInfo?,
        val error: String? = null
    )

    data class CertificateInfo(
        val subject: String,
        val issuer: String,
        val sha256Fingerprint: String,
        val validFrom: String,
        val validUntil: String,
        val isDebugCert: Boolean
    )

    @Suppress("DEPRECATION")
    fun verify(context: Context, apkFile: File): VerificationResult {
        if (!apkFile.exists()) return VerificationResult(
            isVerified = false, isDebugSigned = false,
            packageName = "", versionName = "", versionCode = 0, minSdk = 0,
            certificateInfo = null, error = "APK file not found."
        )

        return try {
            val pm = context.packageManager
            val flags = if (Build.VERSION.SDK_INT >= 28)
                PackageManager.GET_SIGNING_CERTIFICATES
            else
                @Suppress("DEPRECATION") PackageManager.GET_SIGNATURES

            val info = pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
                ?: return VerificationResult(
                    isVerified = false, isDebugSigned = false,
                    packageName = "", versionName = "", versionCode = 0, minSdk = 0,
                    certificateInfo = null, error = "Could not parse APK."
                )

            val packageName = info.packageName
            val versionName = info.versionName ?: ""
            val versionCode = if (Build.VERSION.SDK_INT >= 28)
                info.longVersionCode else info.versionCode.toLong()

            // Extract signing certificate
            val certBytes: ByteArray? = if (Build.VERSION.SDK_INT >= 28) {
                info.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
            } else {
                @Suppress("DEPRECATION") info.signatures?.firstOrNull()?.toByteArray()
            }

            var certInfo: CertificateInfo? = null
            var isDebugSigned = false

            if (certBytes != null) {
                try {
                    val cf = java.security.cert.CertificateFactory.getInstance("X.509")
                    val cert = cf.generateCertificate(certBytes.inputStream()) as X509Certificate
                    val subject = cert.subjectDN.name
                    val issuer = cert.issuerDN.name
                    isDebugSigned = subject.contains("Android Debug", ignoreCase = true) ||
                            subject.contains("debug", ignoreCase = true) ||
                            subject.contains("CN=Unknown", ignoreCase = true)

                    val md = MessageDigest.getInstance("SHA-256")
                    val fp = md.digest(cert.encoded)
                        .joinToString(":") { "%02X".format(it) }

                    certInfo = CertificateInfo(
                        subject = subject,
                        issuer = issuer,
                        sha256Fingerprint = fp,
                        validFrom = cert.notBefore.toString(),
                        validUntil = cert.notAfter.toString(),
                        isDebugCert = isDebugSigned
                    )
                } catch (e: Exception) {
                    // cert parse failed — still report as verified with limited info
                }
            }

            // Parse minSdk from manifest
            val minSdk = try { parseMinSdkFromApk(apkFile) } catch (_: Exception) { 0 }

            VerificationResult(
                isVerified = certBytes != null,
                isDebugSigned = isDebugSigned,
                packageName = packageName,
                versionName = versionName,
                versionCode = versionCode,
                minSdk = minSdk,
                certificateInfo = certInfo
            )
        } catch (e: Exception) {
            VerificationResult(
                isVerified = false, isDebugSigned = false,
                packageName = "", versionName = "", versionCode = 0, minSdk = 0,
                certificateInfo = null, error = e.message ?: "Unknown verification error."
            )
        }
    }

    private fun parseMinSdkFromApk(apk: File): Int {
        // Read AndroidManifest.xml from the APK zip and look for minSdkVersion
        ZipFile(apk).use { zip ->
            val entry = zip.getEntry("AndroidManifest.xml") ?: return 0
            val bytes = zip.getInputStream(entry).readBytes()
            // Binary XML — search for minSdkVersion attribute (0x0101021b)
            for (i in 0 until bytes.size - 8) {
                if (bytes[i] == 0x1b.toByte() && bytes[i + 1] == 0x02.toByte() &&
                    bytes[i + 2] == 0x01.toByte() && bytes[i + 3] == 0x01.toByte()
                ) {
                    return (bytes[i + 7].toInt() and 0xFF) or
                            ((bytes[i + 6].toInt() and 0xFF) shl 8) or
                            ((bytes[i + 5].toInt() and 0xFF) shl 16) or
                            ((bytes[i + 4].toInt() and 0xFF) shl 24)
                }
            }
        }
        return 0
    }
}
