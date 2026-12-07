package com.example.tools

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.net.toUri
import java.net.URLEncoder

private const val TAG = "AppLinkHelper"

object AppLinkHelper {

    fun openAppOrLink(context: Context, target: String, queryOrValue: String?): Pair<Boolean, String> {
        val cleanTarget = target.trim().lowercase()
        val value = queryOrValue?.trim().orEmpty()

        val intent: Intent = when {
            cleanTarget.startsWith("tel:") || cleanTarget == "phone" || cleanTarget == "call" -> {
                val number = if (cleanTarget.startsWith("tel:")) cleanTarget else "tel:$value"
                Intent(Intent.ACTION_DIAL, number.toUri())
            }
            cleanTarget.startsWith("sms:") || cleanTarget == "sms" || cleanTarget == "text" -> {
                val recipient = cleanTarget.removePrefix("sms:").ifEmpty { value }
                Intent(Intent.ACTION_SENDTO, "smsto:${Uri.encode(recipient)}".toUri())
            }
            cleanTarget.startsWith("mailto:") || cleanTarget == "email" || cleanTarget == "mail" -> {
                val rawTarget = target.trim()
                val mailUri = if (rawTarget.startsWith("mailto:", ignoreCase = true)) {
                    val afterPrefix = rawTarget.substring("mailto:".length)
                    if (afterPrefix.contains('?')) {
                        "mailto:$afterPrefix"
                    } else {
                        "mailto:${Uri.encode(afterPrefix.ifEmpty { value })}"
                    }
                } else {
                    "mailto:${Uri.encode(value)}"
                }
                Intent(Intent.ACTION_SENDTO, mailUri.toUri())
            }
            cleanTarget == "youtube" -> {
                val url = if (value.isNotBlank()) {
                    "https://www.youtube.com/results?search_query=${URLEncoder.encode(value, "UTF-8")}"
                } else {
                    "https://www.youtube.com"
                }
                Intent(Intent.ACTION_VIEW, url.toUri())
            }
            cleanTarget == "spotify" -> {
                val url = if (value.isNotBlank()) {
                    "https://open.spotify.com/search/${URLEncoder.encode(value, "UTF-8")}"
                } else {
                    "https://open.spotify.com"
                }
                Intent(Intent.ACTION_VIEW, url.toUri())
            }
            cleanTarget == "telegram" -> {
                val url = if (value.isNotBlank()) {
                    "https://t.me/share/url?url=${URLEncoder.encode("https://t.me", "UTF-8")}&text=${URLEncoder.encode(value, "UTF-8")}"
                } else {
                    "https://t.me/"
                }
                Intent(Intent.ACTION_VIEW, url.toUri())
            }
            cleanTarget == "whatsapp" -> {
                val url = if (value.startsWith("+") || (value.isNotBlank() && value.all { it.isDigit() || it == ' ' })) {
                    val digits = value.filter { it.isDigit() }
                    "https://wa.me/$digits"
                } else if (value.isNotBlank()) {
                    "https://wa.me/?text=${URLEncoder.encode(value, "UTF-8")}"
                } else {
                    "https://wa.me/"
                }
                Intent(Intent.ACTION_VIEW, url.toUri())
            }
            cleanTarget == "maps" || cleanTarget == "map" || cleanTarget == "navigation" || cleanTarget == "directions" -> {
                val uri = if (value.isNotBlank()) {
                    "geo:0,0?q=${Uri.encode(value)}".toUri()
                } else {
                    "geo:0,0".toUri()
                }
                Intent(Intent.ACTION_VIEW, uri)
            }
            cleanTarget == "flight" || cleanTarget == "flights" -> {
                val q = URLEncoder.encode("flight status $value", "UTF-8")
                Intent(Intent.ACTION_VIEW, "https://www.google.com/search?q=$q".toUri())
            }
            cleanTarget == "package" || cleanTarget == "tracking" -> {
                val q = URLEncoder.encode("track package $value", "UTF-8")
                Intent(Intent.ACTION_VIEW, "https://www.google.com/search?q=$q".toUri())
            }
            cleanTarget.startsWith("http://") || cleanTarget.startsWith("https://") -> {
                Intent(Intent.ACTION_VIEW, target.trim().toUri())
            }
            value.startsWith("http://") || value.startsWith("https://") -> {
                Intent(Intent.ACTION_VIEW, value.toUri())
            }
            else -> {
                val queryUrl = if (value.isNotBlank()) {
                    "https://www.google.com/search?q=${URLEncoder.encode("$cleanTarget $value", "UTF-8")}"
                } else {
                    "https://www.google.com/search?q=${URLEncoder.encode(target, "UTF-8")}"
                }
                Intent(Intent.ACTION_VIEW, queryUrl.toUri())
            }
        }

        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        return try {
            context.startActivity(intent)
            true to "Opened $target"
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "No activity found to handle $target", e)
            false to "No application on this device can handle '$target'."
        } catch (e: Exception) {
            Log.e(TAG, "Failed to launch $target", e)
            false to (e.localizedMessage ?: "Unable to launch $target.")
        }
    }
}
