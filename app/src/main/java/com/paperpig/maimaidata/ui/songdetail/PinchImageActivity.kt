package com.paperpig.maimaidata.ui.songdetail

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ObjectAnimator
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.transition.ChangeBounds
import android.transition.ChangeClipBounds
import android.transition.ChangeImageTransform
import android.transition.ChangeTransform
import android.transition.Fade
import android.transition.Transition
import android.transition.TransitionSet
import android.transition.TransitionValues
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.core.graphics.drawable.toBitmap
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import androidx.lifecycle.lifecycleScope
import com.bumptech.glide.Glide
import com.bumptech.glide.load.DataSource
import com.bumptech.glide.load.engine.GlideException
import com.bumptech.glide.request.RequestListener
import com.bumptech.glide.request.target.Target
import com.paperpig.maimaidata.R
import com.paperpig.maimaidata.databinding.ActivityPinchImageBinding
import com.paperpig.maimaidata.network.MaimaiDataClient
import com.paperpig.maimaidata.utils.PermissionHelper
import com.paperpig.maimaidata.utils.PictureUtils
import com.paperpig.maimaidata.utils.setDebouncedClickListener
import com.paperpig.maimaidata.utils.toDp
import com.paperpig.maimaidata.widgets.PinchImageView
import kotlinx.coroutines.launch
import java.io.File

class PinchImageActivity : AppCompatActivity() {
    private lateinit var binding: ActivityPinchImageBinding

    private lateinit var permissionHelper: PermissionHelper

    private var coverDrawable: Drawable? = null
    private var previewUri: Uri? = null
    private var candidateUrls: List<String> = emptyList()
    private var thumbnailUrl: String? = null
    private var saveFileName: String = "cover"

    val requestPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            permissionHelper.onRequestPermissionsResult(result)
        }

    companion object {
        const val IMAGE_URL = "url"
        const val COVER_ID = "id"
        private const val PREVIEW_NAME = "preview_name"

        fun actionStart(context: Context, url: String, id: String, bundle: Bundle) {
            val intent = Intent(context, PinchImageActivity::class.java).apply {
                putExtra(IMAGE_URL, url)
                putExtra(COVER_ID, id)
            }
            context.startActivity(intent, bundle)
        }

        /** 通过缓存图片的 URI 打开 B50 大图，让页面重建后也能重新加载。 */
        fun openPreview(context: Context, file: File, fileName: String) {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(context, PinchImageActivity::class.java).apply {
                data = uri
                putExtra(PREVIEW_NAME, fileName)
            }
            context.startActivity(intent)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        window.requestFeature(Window.FEATURE_ACTIVITY_TRANSITIONS)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        previewUri = intent.data
        if (previewUri == null) {
            setupSharedElementTransitions()
        }

        binding = ActivityPinchImageBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val initialTop = binding.topBarContainer.paddingTop
        ViewCompat.setOnApplyWindowInsetsListener(binding.topBarContainer) { v, insets ->
            val statusBars = insets.getInsets(WindowInsetsCompat.Type.statusBars())
            v.updatePadding(top = initialTop + statusBars.top)
            insets
        }

        val initialBottom = binding.coverButtonGroup.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(binding.coverButtonGroup) { v, insets ->
            val navBars = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            v.updatePadding(bottom = initialBottom + navBars.bottom)
            insets
        }

        permissionHelper = PermissionHelper.with(this)

        val uri = previewUri
        if (uri != null) {
            saveFileName = intent.getStringExtra(PREVIEW_NAME) ?: "best50"
            // B50 使用原图尺寸和软件位图，便于缩放查看和保存原始分辨率
            Glide.with(this)
                .load(uri)
                .override(Target.SIZE_ORIGINAL)
                .disallowHardwareConfig()
                .addListener(object : RequestListener<Drawable> {
                    override fun onLoadFailed(
                        e: GlideException?,
                        model: Any?,
                        target: Target<Drawable>,
                        isFirstResource: Boolean
                    ): Boolean {
                        Toast.makeText(
                            this@PinchImageActivity,
                            R.string.best50_preview_load_error,
                            Toast.LENGTH_SHORT
                        ).show()
                        return false
                    }

                    override fun onResourceReady(
                        resource: Drawable,
                        model: Any,
                        target: Target<Drawable>?,
                        dataSource: DataSource,
                        isFirstResource: Boolean
                    ): Boolean {
                        coverDrawable = resource
                        binding.coverButtonGroup.visibility = View.VISIBLE
                        return false
                    }
                })
                .into(binding.pinchImageView)
        } else {
            thumbnailUrl = intent.getStringExtra(IMAGE_URL)
            val rawCoverId = intent.getStringExtra(COVER_ID)?.trim()
            saveFileName = rawCoverId?.padStart(5, '0') ?: "cover"
            candidateUrls = buildCoverCandidateUrls(rawCoverId, thumbnailUrl)

            if (candidateUrls.isNotEmpty()) {
                loadCoverCandidate(0)
            } else {
                Toast.makeText(this, R.string.download_cover_error, Toast.LENGTH_SHORT).show()
            }
        }

        binding.closePreviewBtn.setOnClickListener {
            closePreview()
        }

        // 图片下载保存
        binding.saveCoverBtn.setDebouncedClickListener {
            val drawable = coverDrawable ?: return@setDebouncedClickListener
            val saveAction = {
                lifecycleScope.launch {
                    val bitmap = if (previewUri != null) {
                        (drawable as? BitmapDrawable)?.bitmap ?: drawableToHighResBitmap(drawable)
                    } else {
                        drawableToHighResBitmap(drawable)
                    }
                    val path = if (previewUri != null) PictureUtils.imagePath else PictureUtils.coverPath
                    PictureUtils.savePicture(
                        this@PinchImageActivity,
                        bitmap,
                        path,
                        saveFileName
                    )
                }
            }

            // Android 10+ 写入 MediaStore 公共图片目录无需存储权限
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                saveAction()
            } else {
                permissionHelper.registerLauncher(requestPermissionLauncher)
                    .checkStoragePermission(object : PermissionHelper.PermissionCallback {
                        override fun onAllGranted() {
                            saveAction()
                        }

                        override fun onDenied(deniedPermissions: List<String>) {
                            Toast.makeText(
                                this@PinchImageActivity,
                                getString(R.string.storage_permission_denied),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    })
            }
        }

        // 图片分享
        binding.shareCoverBtn.setDebouncedClickListener {
            val drawable = coverDrawable ?: return@setDebouncedClickListener
            lifecycleScope.launch {
                val shareUri = previewUri ?: PictureUtils.saveCacheBitmap(
                    this@PinchImageActivity,
                    drawableToHighResBitmap(drawable)
                )?.let { file ->
                    FileProvider.getUriForFile(
                        this@PinchImageActivity,
                        "${application.packageName}.fileprovider",
                        file
                    )
                } ?: return@launch

                PictureUtils.shareImage(this@PinchImageActivity, shareUri)
            }
        }

        binding.pinchImageView.setOnClickListener {
            closePreview()
        }
    }

    private fun closePreview() {
        if (previewUri != null) {
            finish()
        } else {
            finishAfterTransition()
        }
    }

    private fun buildCoverCandidateUrls(coverId: String?, fallbackThumbUrl: String?): List<String> {
        val urls = LinkedHashSet<String>()
        val numericId = coverId?.toIntOrNull()
        if (numericId != null && numericId > 0) {
            val baseId = numericId % 10000
            if (baseId > 0) {
                urls.add("${MaimaiDataClient.LXNS_COVER_URL}$baseId.png")
            }
            val rawPad5 = numericId.toString().padStart(5, '0')
            urls.add("${MaimaiDataClient.DIVING_FISH_COVER_URL}$rawPad5.png")
            if (baseId > 0) {
                val basePad5 = baseId.toString().padStart(5, '0')
                urls.add("${MaimaiDataClient.DIVING_FISH_COVER_URL}$basePad5.png")
            }
        } else if (!coverId.isNullOrBlank()) {
            val rawPad5 = coverId.padStart(5, '0')
            urls.add("${MaimaiDataClient.DIVING_FISH_COVER_URL}$rawPad5.png")
        }

        if (!fallbackThumbUrl.isNullOrBlank()) {
            urls.add(fallbackThumbUrl)
        }
        return urls.toList()
    }

    private fun loadCoverCandidate(index: Int) {
        if (isFinishing || isDestroyed || index !in candidateUrls.indices) return

        val url = candidateUrls[index]
        val request = Glide.with(this).load(url)

        val thumb = thumbnailUrl
        if (!thumb.isNullOrBlank() && thumb != url) {
            request.thumbnail(
                Glide.with(this)
                    .load(thumb)
                    .addListener(object : RequestListener<Drawable> {
                        override fun onLoadFailed(
                            e: GlideException?,
                            model: Any?,
                            target: Target<Drawable>,
                            isFirstResource: Boolean
                        ): Boolean = false

                        override fun onResourceReady(
                            resource: Drawable,
                            model: Any,
                            target: Target<Drawable>?,
                            dataSource: DataSource,
                            isFirstResource: Boolean
                        ): Boolean {
                            if (coverDrawable == null) {
                                coverDrawable = resource
                                binding.coverButtonGroup.visibility = View.VISIBLE
                            }
                            return false
                        }
                    })
            )
        }

        request.addListener(object : RequestListener<Drawable> {
            override fun onLoadFailed(
                e: GlideException?,
                model: Any?,
                target: Target<Drawable>,
                isFirstResource: Boolean
            ): Boolean {
                val nextIndex = index + 1
                if (nextIndex < candidateUrls.size) {
                    binding.pinchImageView.post {
                        loadCoverCandidate(nextIndex)
                    }
                    return true
                }
                if (coverDrawable == null) {
                    Toast.makeText(
                        this@PinchImageActivity,
                        R.string.download_cover_error,
                        Toast.LENGTH_SHORT
                    ).show()
                }
                return false
            }

            override fun onResourceReady(
                resource: Drawable,
                model: Any,
                target: Target<Drawable>?,
                dataSource: DataSource,
                isFirstResource: Boolean
            ): Boolean {
                coverDrawable = resource
                binding.coverButtonGroup.visibility = View.VISIBLE
                return false
            }
        }).into(binding.pinchImageView)
    }

    private fun drawableToHighResBitmap(drawable: Drawable): Bitmap {
        val w = if (drawable.intrinsicWidth > 0) drawable.intrinsicWidth else 400
        val h = if (drawable.intrinsicHeight > 0) drawable.intrinsicHeight else 400
        return drawable.toBitmap(w, h)
    }

    private fun setupSharedElementTransitions() {
        val jacketCornerRadiusPx = 16.toDp()
        window.sharedElementEnterTransition = buildSharedElementTransition(
            startRadius = jacketCornerRadiusPx,
            endRadius = 0f
        )
        window.sharedElementReturnTransition = buildSharedElementTransition(
            startRadius = 0f,
            endRadius = jacketCornerRadiusPx
        )

        val windowFade = Fade().apply {
            duration = 220L
            excludeTarget(android.R.id.statusBarBackground, true)
            excludeTarget(android.R.id.navigationBarBackground, true)
        }
        window.enterTransition = windowFade
        window.returnTransition = Fade().apply {
            duration = 200L
            excludeTarget(android.R.id.statusBarBackground, true)
            excludeTarget(android.R.id.navigationBarBackground, true)
        }
    }

    private fun buildSharedElementTransition(startRadius: Float, endRadius: Float): TransitionSet {
        return TransitionSet().apply {
            ordering = TransitionSet.ORDERING_TOGETHER
            duration = 280L
            interpolator = FastOutSlowInInterpolator()
            addTransition(ChangeBounds())
            addTransition(ChangeTransform())
            addTransition(ChangeClipBounds())
            addTransition(ChangeImageTransform())
            addTransition(PinchCornerRadiusTransition(startRadius, endRadius))
        }
    }

    private class PinchCornerRadiusTransition(
        private val startRadius: Float,
        private val endRadius: Float
    ) : Transition() {

        override fun captureStartValues(transitionValues: TransitionValues) {
            if (transitionValues.view is PinchImageView) {
                transitionValues.values[PROP_CORNER_RADIUS] = startRadius
            }
        }

        override fun captureEndValues(transitionValues: TransitionValues) {
            if (transitionValues.view is PinchImageView) {
                transitionValues.values[PROP_CORNER_RADIUS] = endRadius
            }
        }

        override fun createAnimator(
            sceneRoot: ViewGroup,
            startValues: TransitionValues?,
            endValues: TransitionValues?
        ): Animator? {
            val pinchView =
                (endValues?.view ?: startValues?.view) as? PinchImageView ?: return null
            pinchView.cornerRadius = startRadius
            return ObjectAnimator.ofFloat(pinchView, "cornerRadius", startRadius, endRadius).apply {
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        pinchView.cornerRadius = endRadius
                    }
                })
            }
        }

        companion object {
            private const val PROP_CORNER_RADIUS = "maimaidata:pinch:cornerRadius"
        }
    }

    override fun finishAfterTransition() {
        binding.topBarContainer.animate().alpha(0f).setDuration(90L).start()
        binding.coverButtonGroup.animate().alpha(0f).setDuration(90L).start()
        binding.pinchImageView.reset()
        super.finishAfterTransition()
    }
}
