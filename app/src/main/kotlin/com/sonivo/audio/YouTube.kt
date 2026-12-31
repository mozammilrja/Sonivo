package com.sonivo.audio

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.sonivo.core.model.VideoSource
import com.sonivo.provider.youtube.YouTubeApi
import com.sonivo.provider.youtube.YouTubeHomeDataSource
import com.sonivo.provider.youtube.YouTubeKey
import java.security.MessageDigest
import okhttp3.OkHttpClient

/** YouTube through the official Data API. A build that should have videos but has no key says so; a release without approval has no video pages. */
fun youTube(client: OkHttpClient, context: Context): VideoSource = YouTubeHomeDataSource(YouTubeApi(client, YouTubeKey(BuildConfig.YOUTUBE_API_KEY, context.packageName, signature(context))), included = BuildConfig.APPROVED_SOURCES == "*" || "youtube" in BuildConfig.APPROVED_SOURCES.split(','))

/** The SHA-1 of the certificate this app was signed with. Google compares it with the restriction of the key; it is no secret. */
@Suppress("DEPRECATION")
@SuppressLint("PackageManagerGetSignatures")
private fun signature(context: Context): String = try {
    val pm = context.packageManager
    val signer = if (Build.VERSION.SDK_INT >= 28) pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo?.apkContentsSigners else pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures
    signer?.firstOrNull()?.let { s -> MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02X".format(it) } }.orEmpty()
} catch (_: PackageManager.NameNotFoundException) { "" }
