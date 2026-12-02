package com.college.uniformcompliance

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.content.Intent
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import com.college.uniformcompliance.databinding.ActivityScannerBinding
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class ScannerActivity : AppCompatActivity() {

    private lateinit var binding: ActivityScannerBinding
    private lateinit var cameraExecutor: ExecutorService

    @Volatile
    private var barcodeHandled = false

    private val barcodeScanner by lazy {
        BarcodeScanning.getClient()
    }

    private val cameraPermissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->
            if (granted) {
                startCamera()
            } else {
                binding.scannerStatusText.text =
                    "Camera permission denied. Allow camera access in Settings to scan."
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        binding = ActivityScannerBinding.inflate(layoutInflater)
        setContentView(binding.root)

        cameraExecutor = Executors.newSingleThreadExecutor()

        binding.closeScannerButton.setOnClickListener {
            finish()
        }

        checkCameraPermission()
    }

    private fun checkCameraPermission() {
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            startCamera()
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    private fun startCamera() {
        binding.scannerStatusText.text = "Starting camera..."

        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)

        cameraProviderFuture.addListener({
            try {
                val cameraProvider = cameraProviderFuture.get()

                val preview = Preview.Builder()
                    .build()
                    .also {
                        it.surfaceProvider = binding.barcodePreview.surfaceProvider
                    }

                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(
                        ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
                    )
                    .build()

                analysis.setAnalyzer(cameraExecutor) { imageProxy ->
                    analyzeImage(imageProxy)
                }

                cameraProvider.unbindAll()

                cameraProvider.bindToLifecycle(
                    this,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    analysis
                )

                binding.scannerStatusText.text =
                    "Point the camera at a student's enrollment barcode."

            } catch (e: Exception) {
                binding.scannerStatusText.text =
                    "Unable to start camera: ${e.localizedMessage ?: "Unknown error"}"
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun analyzeImage(imageProxy: ImageProxy) {
        if (barcodeHandled) {
            imageProxy.close()
            return
        }

        val mediaImage = imageProxy.image

        if (mediaImage == null) {
            imageProxy.close()
            return
        }

        val inputImage = InputImage.fromMediaImage(
            mediaImage,
            imageProxy.imageInfo.rotationDegrees
        )

        barcodeScanner.process(inputImage)
            .addOnSuccessListener { barcodes ->
                val barcode = barcodes.firstOrNull {
                    !it.rawValue.isNullOrBlank()
                }

                if (barcode != null && !barcodeHandled) {
                    barcodeHandled = true

                    runOnUiThread {
                        binding.scannerStatusText.text =
                            "Barcode detected: ${barcode.rawValue}"

                        // Student lookup will be connected in the next step.

                        val enrollmentNumber = barcode.rawValue?.trim()

                        if (enrollmentNumber.isNullOrBlank()) {
                            barcodeHandled = false
                            binding.scannerStatusText.text = "Empty barcode. Try again."
                        } else {
                            val detailsIntent = Intent(
                                this,
                                StudentDetailsActivity::class.java
                            ).apply {
                                putExtra("enrollmentNumber", enrollmentNumber)
                            }

                            startActivity(detailsIntent)
                            finish()
                        }

                    }
                }
            }
            .addOnFailureListener {
                runOnUiThread {
                    if (!barcodeHandled) {
                        binding.scannerStatusText.text =
                            "Unable to read barcode. Try again."
                    }
                }
            }
            .addOnCompleteListener {
                imageProxy.close()
            }
    }

    override fun onDestroy() {
        super.onDestroy()

        if (::cameraExecutor.isInitialized) {
            cameraExecutor.shutdown()
        }

        barcodeScanner.close()
    }
}
