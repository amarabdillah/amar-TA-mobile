package id.amar.aplikasibermanfaat;

import android.content.Intent;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import java.util.Locale;

import id.amar.aplikasibermanfaat.databinding.ActivityMainBinding;

public class MainActivity extends AppCompatActivity implements TextToSpeech.OnInitListener {

    private ActivityMainBinding binding;
    private TextToSpeech tts;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        ViewCompat.setOnApplyWindowInsetsListener(binding.main, (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        tts = new TextToSpeech(this, this);

        binding.btnMoneyDetector.setOnClickListener(v -> {
            speak("Membuka Pendeteksi Uang");
            startActivity(new Intent(MainActivity.this, MoneyDetectorActivity.class));
        });

        binding.btnIndoorNavigation.setOnClickListener(v -> {
            speak("Membuka Navigasi Ruangan");
            startActivity(new Intent(MainActivity.this, IndoorNavigationActivity.class));
        });

        binding.btnDocumentReader.setOnClickListener(v -> {
            speak("Membuka Pembaca Dokumen");
            startActivity(new Intent(MainActivity.this, DocumentReaderActivity.class));
        });
    }

    private void speak(String text) {
        if (tts != null) {
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, null);
        }
    }

    @Override
    public void onInit(int status) {
        if (status == TextToSpeech.SUCCESS) {
            int result = tts.setLanguage(new Locale("id", "ID"));
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                Toast.makeText(this, "Bahasa Indonesia tidak didukung untuk TTS ini", Toast.LENGTH_SHORT).show();
            } else {
                speak("Aplikasi Bermanfaat siap digunakan. Silakan pilih fitur.");
            }
        }
    }

    @Override
    protected void onDestroy() {
        if (tts != null) {
            tts.stop();
            tts.shutdown();
        }
        super.onDestroy();
    }
}