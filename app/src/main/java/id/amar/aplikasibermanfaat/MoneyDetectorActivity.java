package id.amar.aplikasibermanfaat;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.pm.PackageManager;
import android.media.Image;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.util.Log;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.common.util.concurrent.ListenableFuture;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import id.amar.aplikasibermanfaat.databinding.ActivityMoneyDetectorBinding;

public class MoneyDetectorActivity extends AppCompatActivity implements TextToSpeech.OnInitListener {

    private static final int REQUEST_CODE_PERMISSIONS = 10;
    private static final String[] REQUIRED_PERMISSIONS = new String[]{Manifest.permission.CAMERA};

    private ActivityMoneyDetectorBinding binding;
    private ExecutorService cameraExecutor;
    private TextToSpeech tts;
    private TextRecognizer textRecognizer;

    private String lastDetectedMoney = "";
    private long lastSpokenTime = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        binding = ActivityMoneyDetectorBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        tts = new TextToSpeech(this, this);
        textRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        cameraExecutor = Executors.newSingleThreadExecutor();

        if (allPermissionsGranted()) {
            startCamera();
        } else {
            ActivityCompat.requestPermissions(this, REQUIRED_PERMISSIONS, REQUEST_CODE_PERMISSIONS);
        }
    }

    private void startCamera() {
        ListenableFuture<ProcessCameraProvider> cameraProviderFuture = ProcessCameraProvider.getInstance(this);

        cameraProviderFuture.addListener(() -> {
            try {
                ProcessCameraProvider cameraProvider = cameraProviderFuture.get();

                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(binding.viewFinder.getSurfaceProvider());

                ImageAnalysis imageAnalysis = new ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build();

                imageAnalysis.setAnalyzer(cameraExecutor, this::processImage);

                CameraSelector cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA;

                cameraProvider.unbindAll();
                cameraProvider.bindToLifecycle(this, cameraSelector, preview, imageAnalysis);

            } catch (ExecutionException | InterruptedException e) {
                Log.e("MoneyDetector", "Use case binding failed", e);
            }
        }, ContextCompat.getMainExecutor(this));
    }

    @SuppressLint("UnsafeOptInUsageError")
    private void processImage(@NonNull ImageProxy imageProxy) {
        Image mediaImage = imageProxy.getImage();
        if (mediaImage != null) {
            InputImage image = InputImage.fromMediaImage(mediaImage, imageProxy.getImageInfo().getRotationDegrees());
            
            textRecognizer.process(image)
                    .addOnSuccessListener(visionText -> {
                        String text = visionText.getText().replaceAll("[^0-9]", "");
                        checkMoneyDenomination(text);
                    })
                    .addOnFailureListener(e -> Log.e("MoneyDetector", "Text recognition failed", e))
                    .addOnCompleteListener(task -> imageProxy.close());
        } else {
            imageProxy.close();
        }
    }

    private void checkMoneyDenomination(String text) {
        String detectedMoney = "";
        String textToSpeak = "";

        if (text.contains("100000")) {
            detectedMoney = "100000";
            textToSpeak = "Seratus ribu rupiah";
        } else if (text.contains("50000")) {
            detectedMoney = "50000";
            textToSpeak = "Lima puluh ribu rupiah";
        } else if (text.contains("20000")) {
            detectedMoney = "20000";
            textToSpeak = "Dua puluh ribu rupiah";
        } else if (text.contains("10000")) {
            detectedMoney = "10000";
            textToSpeak = "Sepuluh ribu rupiah";
        } else if (text.contains("5000")) {
            detectedMoney = "5000";
            textToSpeak = "Lima ribu rupiah";
        } else if (text.contains("2000")) {
            detectedMoney = "2000";
            textToSpeak = "Dua ribu rupiah";
        } else if (text.contains("1000")) {
            detectedMoney = "1000";
            textToSpeak = "Seribu rupiah";
        }

        if (!detectedMoney.isEmpty()) {
            long currentTime = System.currentTimeMillis();
            
            // Jeda 3 detik jika mendeteksi uang yang sama agar tidak spam suara
            if (!detectedMoney.equals(lastDetectedMoney) || (currentTime - lastSpokenTime > 3000)) {
                speak(textToSpeak);
                lastDetectedMoney = detectedMoney;
                lastSpokenTime = currentTime;
                
                String finalDetectedMoney = detectedMoney;
                runOnUiThread(() -> binding.tvStatus.setText("Terdeteksi: Rp " + finalDetectedMoney));
            }
        }
    }

    private boolean allPermissionsGranted() {
        for (String permission : REQUIRED_PERMISSIONS) {
            if (ContextCompat.checkSelfPermission(this, permission) != PackageManager.PERMISSION_GRANTED) {
                return false;
            }
        }
        return true;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_CODE_PERMISSIONS) {
            if (allPermissionsGranted()) {
                startCamera();
            } else {
                Toast.makeText(this, "Izin kamera tidak diberikan.", Toast.LENGTH_SHORT).show();
                finish();
            }
        }
    }

    private void speak(String text) {
        if (tts != null) {
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, null);
        }
    }

    @Override
    public void onInit(int status) {
        if (status == TextToSpeech.SUCCESS) {
            tts.setLanguage(new Locale("id", "ID"));
            speak("Pendeteksi uang siap. Arahkan kamera ke uang kertas.");
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (cameraExecutor != null) {
            cameraExecutor.shutdown();
        }
        if (tts != null) {
            tts.stop();
            tts.shutdown();
        }
        if (textRecognizer != null) {
            textRecognizer.close();
        }
    }
}
