package com.cryptodivpro.app.updater

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

sealed interface ApkVerificationResult {
    data object Valid : ApkVerificationResult
    data class Invalid(val reason: String) : ApkVerificationResult
}

object ApkVerifier {

    /**
     * Computes lowercase hex SHA-256 checksum of [file].
     */
    fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /**
     * Constant-time-style normalized hex comparison for SHA-256 checksums.
     */
    fun isSha256Match(actualHex: String, expectedHex: String): Boolean {
        val a = actualHex.trim().lowercase()
        val b = expectedHex.trim().lowercase()
        if (a.length != 64 || b.length != 64) return false
        return MessageDigest.isEqual(a.toByteArray(), b.toByteArray())
    }

    /**
     * Verifies SHA-256 checksum, package name, and signing certificate match against the currently
     * installed app before handing the APK to PackageInstaller.
     */
    fun verifyApk(
        context: Context,
        apkFile: File,
        expectedSha256: String,
    ): ApkVerificationResult {
        if (!apkFile.exists() || apkFile.length() == 0L) {
            return ApkVerificationResult.Invalid("Downloaded APK file is missing or empty.")
        }

        val actualSha256 = computeSha256(apkFile)
        if (!isSha256Match(actualSha256, expectedSha256)) {
            return ApkVerificationResult.Invalid("SHA-256 checksum mismatch. File may be corrupted or tampered.")
        }

        val pm = context.packageManager
        val archiveInfo = getPackageArchiveInfoCompat(pm, apkFile.absolutePath)
            ?: return ApkVerificationResult.Invalid("Unable to parse downloaded APK package metadata.")

        if (archiveInfo.packageName != context.packageName) {
            return ApkVerificationResult.Invalid(
                "Package name mismatch: expected ${context.packageName}, got ${archiveInfo.packageName}.",
            )
        }

        val installedInfo = getInstalledPackageInfoCompat(pm, context.packageName)
            ?: return ApkVerificationResult.Invalid("Unable to read installed app signing certificate.")

        val archiveSigners = extractSignerDigests(archiveInfo)
        val installedSigners = extractSignerDigests(installedInfo)
        if (archiveSigners.isEmpty() || installedSigners.isEmpty()) {
            return ApkVerificationResult.Invalid("Missing signing certificate on APK or installed app.")
        }

        val signaturesMatch = archiveSigners.any { it in installedSigners }
        if (!signaturesMatch) {
            return ApkVerificationResult.Invalid("Signing certificate does not match the installed app.")
        }

        return ApkVerificationResult.Valid
    }

    @Suppress("DEPRECATION")
    private fun getPackageArchiveInfoCompat(pm: PackageManager, apkPath: String): PackageInfo? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(
                apkPath,
                PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong()),
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pm.getPackageArchiveInfo(apkPath, PackageManager.GET_SIGNING_CERTIFICATES)
        } else {
            pm.getPackageArchiveInfo(apkPath, PackageManager.GET_SIGNATURES)
        }
    }

    @Suppress("DEPRECATION")
    private fun getInstalledPackageInfoCompat(pm: PackageManager, packageName: String): PackageInfo? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(
                    packageName,
                    PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong()),
                )
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pm.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            } else {
                pm.getPackageInfo(packageName, PackageManager.GET_SIGNATURES)
            }
        }.getOrNull()
    }

    @Suppress("DEPRECATION")
    private fun extractSignerDigests(packageInfo: PackageInfo): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = packageInfo.signingInfo
            when {
                signingInfo == null -> emptyArray()
                signingInfo.hasMultipleSigners() -> signingInfo.apkContentsSigners
                else -> signingInfo.signingCertificateHistory
            }
        } else {
            packageInfo.signatures ?: emptyArray()
        }

        val sha256 = MessageDigest.getInstance("SHA-256")
        return signatures.map { sig ->
            sha256.digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
        }.toSet()
    }
}
