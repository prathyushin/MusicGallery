package com.prathyushin.musicgallery.radio

import android.content.ContentUris
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.prathyushin.musicgallery.recommendation.intelligence.AudioEmbeddingEngine
import com.prathyushin.musicgallery.recommendation.policy.RecommendationPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

class LibraryIndexWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val db = SmartQueueDatabase.getInstance(applicationContext)
        val pending = db.getTracksNeedingEmbeddingUpgrade(
            modelVersion = AudioEmbeddingEngine.MODEL_VERSION,
            limit = BATCH_SIZE
        )
        if (pending.isEmpty()) return@withContext Result.success()

        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        for (track in pending) {
            if (isStopped) break
            // Tier 2 hybrid rule: exclude unplayed remote/streamed tracks from eager background sweeps
            if (track.mediaStoreId <= 0L ||
                track.contentKey.startsWith("open:") ||
                track.contentKey.startsWith("selfhosted:") ||
                track.contentKey.startsWith("plugin:") ||
                track.contentKey.startsWith("remote:")
            ) {
                continue
            }
            if (!RecommendationPolicy.isDurationEligible(track.durationMs, durationIsVerified = true)) {
                db.updateAcousticFeatures(track.id, -60f, 0f)
                continue
            }
            val contentUri = ContentUris.withAppendedId(collection, track.mediaStoreId).toString()
            val summary = AudioSliceAnalyzer.analyzeMiddleSlices(
                context = applicationContext,
                contentUri = contentUri,
                durationMs = track.durationMs
            )
            if (summary != null) {
                db.updateAcousticFeatures(track.id, summary.rmsDb, summary.energyProxy)
                val dsp = summary.dspFeatures
                if (dsp != null) {
                    val embedding = AudioEmbeddingEngine.buildEmbedding(dsp)
                    db.upsertTrackFeatures(track.id, dsp)
                    db.upsertEmbedding(track.id, embedding.modelVersion, embedding.vector)
                }
            } else {
                db.updateAcousticFeatures(track.id, -24f, 0.35f)
            }
            // Brief thermal breather between MediaCodec decodes
            delay(120L)
        }

        if (db.getTracksNeedingEmbeddingUpgrade(AudioEmbeddingEngine.MODEL_VERSION, limit = 1).isNotEmpty()) {
            schedule(applicationContext, ExistingWorkPolicy.APPEND_OR_REPLACE)
        }
        Result.success()
    }

    companion object {
        private const val WORK_NAME = "smart_queue_audio_indexer"
        private const val BATCH_SIZE = 10

        fun schedule(
            context: Context,
            policy: ExistingWorkPolicy = ExistingWorkPolicy.KEEP
        ) {
            val constraints = Constraints.Builder()
                .setRequiresCharging(true)
                .setRequiresBatteryNotLow(true)
                .build()
            val request = OneTimeWorkRequestBuilder<LibraryIndexWorker>()
                .setConstraints(constraints)
                .build()
            runCatching {
                WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, policy, request)
            }
        }
    }
}
