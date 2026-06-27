package id.amar.aplikasibermanfaat;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.pm.PackageManager;
import android.graphics.Rect;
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
import com.google.mlkit.vision.label.ImageLabel;
import com.google.mlkit.vision.label.ImageLabeler;
import com.google.mlkit.vision.label.ImageLabeling;
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions;
import com.google.mlkit.vision.objects.DetectedObject;
import com.google.mlkit.vision.objects.ObjectDetection;
import com.google.mlkit.vision.objects.ObjectDetector;
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import id.amar.aplikasibermanfaat.databinding.ActivityIndoorNavigationBinding;

public class IndoorNavigationActivity extends AppCompatActivity implements TextToSpeech.OnInitListener {

    private static final int REQUEST_CODE_PERMISSIONS = 10;
    private static final String[] REQUIRED_PERMISSIONS = new String[]{Manifest.permission.CAMERA};

    private ActivityIndoorNavigationBinding binding;
    private ExecutorService cameraExecutor;
    private TextToSpeech tts;
    private ObjectDetector objectDetector;
    private ImageLabeler imageLabeler;

    private long lastWarningTime = 0;
    private final Map<String, String> dictionary = new HashMap<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        binding = ActivityIndoorNavigationBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        initDictionary();

        tts = new TextToSpeech(this, this);

        // Setup Object Detector in Stream Mode
        ObjectDetectorOptions options = new ObjectDetectorOptions.Builder()
                .setDetectorMode(ObjectDetectorOptions.STREAM_MODE)
                .enableMultipleObjects()
                .build();
        objectDetector = ObjectDetection.getClient(options);

        // Setup Image Labeler
        imageLabeler = ImageLabeling.getClient(ImageLabelerOptions.DEFAULT_OPTIONS);

        cameraExecutor = Executors.newSingleThreadExecutor();

        if (allPermissionsGranted()) {
            startCamera();
        } else {
            ActivityCompat.requestPermissions(this, REQUIRED_PERMISSIONS, REQUEST_CODE_PERMISSIONS);
        }
    }

    private void initDictionary() {
        // Kendaraan
        dictionary.put("Motorcycle", "motor");
        dictionary.put("Motor scooter", "motor");
        dictionary.put("Car", "mobil");
        dictionary.put("Bicycle", "sepeda");
        dictionary.put("Bus", "bus");
        dictionary.put("Truck", "truk");

        // Perabotan
        dictionary.put("Chair", "kursi");
        dictionary.put("Table", "meja");
        dictionary.put("Desk", "meja");
        dictionary.put("Coffee table", "meja");
        dictionary.put("Dining table", "meja");
        dictionary.put("Sofa", "sofa");
        dictionary.put("Bed", "kasur");
        
        // Manusia
        dictionary.put("Person", "orang");
        dictionary.put("Man", "orang");
        dictionary.put("Woman", "orang");
        dictionary.put("Boy", "orang");
        dictionary.put("Girl", "orang");
        dictionary.put("Human", "orang");

        // Elemen Bangunan & Navigasi
        dictionary.put("Door", "pintu");
        dictionary.put("Wall", "tembok");
        dictionary.put("Stairs", "tangga");
        dictionary.put("Escalator", "eskalator");
        dictionary.put("Elevator", "lift");
        dictionary.put("Window", "jendela");

        // Hewan (Bisa jadi rintangan)
        dictionary.put("Dog", "anjing");
        dictionary.put("Cat", "kucing");
        dictionary.put("Bird", "burung");

        // Benda Tajam & Berbahaya
        dictionary.put("Knife", "pisau");
        dictionary.put("Scissors", "gunting");
        dictionary.put("Blade", "pisau silet");
        dictionary.put("Axe", "kapak");

        // Rintangan Umum Lainnya
        dictionary.put("Trash can", "tempat sampah");
        dictionary.put("Waste container", "tempat sampah");
        dictionary.put("Potted plant", "tanaman pot");
        dictionary.put("Fire hydrant", "hidran");
        dictionary.put("Traffic light", "lampu lalu lintas");
        dictionary.put("Stop sign", "rambu berhenti");

        // Elektronik
        dictionary.put("Television", "televisi");
        dictionary.put("Laptop", "laptop");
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
                Log.e("IndoorNav", "Use case binding failed", e);
            }
        }, ContextCompat.getMainExecutor(this));
    }

    @SuppressLint("UnsafeOptInUsageError")
    private void processImage(@NonNull ImageProxy imageProxy) {
        Image mediaImage = imageProxy.getImage();
        if (mediaImage != null) {
            InputImage image = InputImage.fromMediaImage(mediaImage, imageProxy.getImageInfo().getRotationDegrees());
            
            int imageHeight = image.getHeight();
            int imageWidth = image.getWidth();
            int imageArea = imageWidth * imageHeight;

            objectDetector.process(image)
                    .addOnSuccessListener(detectedObjects -> {
                        boolean obstacleVeryClose = false;

                        for (DetectedObject obj : detectedObjects) {
                            Rect boundingBox = obj.getBoundingBox();
                            int objHeight = boundingBox.height();
                            int objWidth = boundingBox.width();
                            int objArea = objWidth * objHeight;

                            if (objArea > (imageArea * 0.4) || objHeight > (imageHeight * 0.6)) {
                                obstacleVeryClose = true;
                                break;
                            }
                        }

                        if (obstacleVeryClose) {
                            // Jika objek sangat dekat, cari tahu apa benda tersebut
                            imageLabeler.process(image)
                                    .addOnSuccessListener(labels -> {
                                        String objName = "rintangan besar"; // default fallback
                                        for (ImageLabel label : labels) {
                                            if (label.getConfidence() > 0.7f) {
                                                String englishLabel = label.getText();
                                                if (dictionary.containsKey(englishLabel)) {
                                                    objName = dictionary.get(englishLabel);
                                                    break; // Ambil label dengan confidence tertinggi yang ada di kamus
                                                }
                                            }
                                        }
                                        
                                        long currentTime = System.currentTimeMillis();
                                        if (currentTime - lastWarningTime > 2500) {
                                            String warning = "Awas, ada " + objName + " di depan Anda!";
                                            speak(warning);
                                            String finalObjName = objName;
                                            runOnUiThread(() -> binding.tvStatus.setText("AWAS! Ada " + finalObjName + " sangat dekat!"));
                                            lastWarningTime = currentTime;
                                        }
                                    })
                                    .addOnCompleteListener(t -> imageProxy.close());
                        } else {
                            runOnUiThread(() -> binding.tvStatus.setText("Pendeteksi aktif. Teruslah berjalan perlahan."));
                            imageProxy.close();
                        }
                    })
                    .addOnFailureListener(e -> {
                        Log.e("IndoorNav", "Object detection failed", e);
                        imageProxy.close();
                    });
        } else {
            imageProxy.close();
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
            speak("Navigasi Ruangan aktif. Pegang ponsel mengarah ke depan.");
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
        if (objectDetector != null) {
            objectDetector.close();
        }
        if (imageLabeler != null) {
            imageLabeler.close();
        }
    }
}
