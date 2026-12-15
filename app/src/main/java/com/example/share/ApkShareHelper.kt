package com.example.share

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.example.R
import com.example.auth.findActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object ApkShareHelper {

    suspend fun shareAppApk(context: Context): Result<Unit> {
        return try {
            val apkFile = withContext(Dispatchers.IO) {
                val sourcePath = context.applicationInfo.publicSourceDir
                    ?: context.applicationInfo.sourceDir
                    ?: error("Caminho do APK indisponível.")
                val sourceFile = File(sourcePath)
                if (!sourceFile.exists() || !sourceFile.canRead()) {
                    error("Ficheiro APK inacessível.")
                }

                val shareDir = File(context.cacheDir, "share").apply { mkdirs() }
                val destFile = File(shareDir, "Nao_te_errites.apk")
                sourceFile.inputStream().use { input ->
                    destFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                destFile
            }

            val authority = "${context.packageName}.fileprovider"
            val uri = FileProvider.getUriForFile(context, authority, apkFile)

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/vnd.android.package-archive"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Não te errites (APK)")
                putExtra(Intent.EXTRA_TEXT, "Instala e joga Não te errites comigo!")
                clipData = ClipData.newRawUri("Não te errites APK", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            val chooserTitle = context.getString(R.string.share_apk_chooser)
            val chooser = Intent.createChooser(shareIntent, chooserTitle)
            val activity = context.findActivity()
            if (activity != null) {
                activity.startActivity(chooser)
            } else {
                chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(chooser)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
