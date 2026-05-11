/*
 * Copyright 2026 chaosenze
 * SPDX-License-Identifier: gpl3
 */

package com.chaosenze.fluidtrack.backup

import android.content.Context
import android.net.Uri
import com.chaosenze.fluidtrack.R
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

object BackupHelper {

    private const val DB_NAME = "fluid_track.db"

    fun suggestedFileName(): String {
        val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.getDefault()).format(Date())
        return "FluidTrack_Backup_$stamp.zip"
    }

    /**
     * Sichert alle drei DB-Dateien (.db, .db-shm, .db-wal) als ZIP.
     * Kein Checkpoint nötig – alle drei Dateien zusammen sind konsistent.
     */
    fun createBackup(context: Context, destUri: Uri): Result<Int> {
        return runCatching {
            val dbDir = context.getDatabasePath(DB_NAME).parentFile
                ?: error(context.getString(R.string.error_db_dir_not_found))

            val filesToBackup = listOf(
                File(dbDir, DB_NAME),
                File(dbDir, "$DB_NAME-shm"),
                File(dbDir, "$DB_NAME-wal")
            ).filter { it.exists() }

            if (filesToBackup.isEmpty()) error(context.getString(R.string.error_no_db_files))

            context.contentResolver.openOutputStream(destUri)!!.use { out ->
                ZipOutputStream(out.buffered()).use { zip ->
                    for (file in filesToBackup) {
                        zip.putNextEntry(ZipEntry("db/${file.name}"))
                        FileInputStream(file).use { it.copyTo(zip) }
                        zip.closeEntry()
                    }
                }
            }

            filesToBackup.size
        }
    }

    /**
     * Stellt die DB-Dateien aus einem ZIP wieder her.
     * Die App wird danach neu gestartet.
     */
    fun restoreBackup(context: Context, sourceUri: Uri): Result<Unit> {
        return runCatching {
            val dbDir = context.getDatabasePath(DB_NAME).parentFile
                ?: error(context.getString(R.string.error_db_dir_not_found))
            dbDir.mkdirs()

            val dbDirCanonical = dbDir.canonicalPath + File.separator
            context.contentResolver.openInputStream(sourceUri)!!.use { input ->
                ZipInputStream(input.buffered()).use { zip ->
                    var entry = zip.nextEntry
                    var restored = 0
                    while (entry != null) {
                        if (!entry.isDirectory && entry.name.startsWith("db/")) {
                            val relativeName = entry.name.removePrefix("db/")
                            val targetFile = File(dbDir, relativeName)
                            if (!targetFile.canonicalPath.startsWith(dbDirCanonical)) {
                                error(context.getString(R.string.error_invalid_zip_path, entry.name))
                            }
                            FileOutputStream(targetFile).use { zip.copyTo(it) }
                            restored++
                        }
                        zip.closeEntry()
                        entry = zip.nextEntry
                    }
                    if (restored == 0) {
                        error(context.getString(R.string.error_no_db_files_in_backup))
                    }
                }
            }
        }
    }
}
