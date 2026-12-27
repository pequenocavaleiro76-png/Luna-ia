package com.saimon.luna;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {

    private TextView texto;
    private Button botaoEscuta;
    private TextToSpeech voz;
    private SpeechRecognizer ouvido;
    private SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("luna", MODE_PRIVATE);

        LinearLayout tela = new LinearLayout(this);
        tela.setOrientation(LinearLayout.VERTICAL);
        tela.setGravity(Gravity.CENTER);
        tela.setPadding(60, 60, 60, 60);

        TextView titulo = new TextView(this);
        titulo.setText("Luna");
        titulo.setTextSize(42);
        titulo.setGravity(Gravity.CENTER);
        tela.addView(titulo);

        TextView credito = new TextView(this);
        credito.setText("Criado por Saímon");
        credito.setTextSize(16);
        credito.setGravity(Gravity.CENTER);
        tela.addView(credito);

        texto = new TextView(this);
        texto.setText("\nToca em Falar, ou ativa a escuta e diz \"Luna\".\n");
        texto.setTextSize(18);
        texto.setGravity(Gravity.CENTER);
        tela.addView(texto);

        Button falar = new Button(this);
        falar.setText("Falar");
        falar.setTextSize(22);
        falar.setOnClickListener(v -> ouvir());
        tela.addView(falar);

        botaoEscuta = new Button(this);
        botaoEscuta.setTextSize(18);
        atualizarBotaoEscuta();
        botaoEscuta.setOnClickListener(v -> alternarEscuta());
        tela.addView(botaoEscuta);

        Button sobre = new Button(this);
        sobre.setText("Sobre");
        sobre.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("Sobre")
                .setMessage("Luna\nAssistente pessoal por voz\n\nVersão 1.1\nCriado por Saímon")
                .setPositiveButton("Fechar", null)
                .show());
        tela.addView(sobre);

        setContentView(tela);

        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1);
        }
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 2);
        }

        voz = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                voz.setLanguage(new Locale("pt", "PT"));
            }
        });
    }

    private void atualizarBotaoEscuta() {
        boolean ligada = prefs.getBoolean("escuta", false);
        botaoEscuta.setText(ligada ? "Desativar escuta \"Luna\"" : "Ativar escuta \"Luna\"");
    }

    private void alternarEscuta() {
        boolean ligada = prefs.getBoolean("escuta", false);
        Intent servico = new Intent(this, EscutaService.class);
        if (ligada) {
            stopService(servico);
            prefs.edit().putBoolean("escuta", false).apply();
            texto.setText("Escuta desativada.");
        } else {
            if (Build.VERSION.SDK_INT >= 26) {
                startForegroundService(servico);
            } else {
                startService(servico);
            }
            prefs.edit().putBoolean("escuta", true).apply();
            texto.setText("Escuta ativada. Diz \"Luna\" quando quiseres.");
        }
        atualizarBotaoEscuta();
    }

    private void ouvir() {
        if (ouvido != null) ouvido.destroy();
        ouvido = SpeechRecognizer.createSpeechRecognizer(this);
        ouvido.setRecognitionListener(new RecognitionListener() {
            public void onReadyForSpeech(Bundle p) { texto.setText("A ouvir..."); }
            public void onBeginningOfSpeech() {}
            public void onRmsChanged(float rms) {}
            public void onBufferReceived(byte[] b) {}
            public void onEndOfSpeech() {}
            public void onError(int erro) { responder("Não percebi. Tenta outra vez."); }
            public void onResults(Bundle resultados) {
                ArrayList<String> lista = resultados.getStringArrayList(
                        SpeechRecognizer.RESULTS_RECOGNITION);
                if (lista != null && !lista.isEmpty()) {
                    pensar(lista.get(0));
                }
            }
            public void onPartialResults(Bundle p) {}
            public void onEvent(int tipo, Bundle p) {}
        });

        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-PT");
        ouvido.startListening(intent);
    }

    private void pensar(String frase) {
        String f = frase.toLowerCase(Locale.ROOT);
        texto.setText("Tu disseste: " + frase);

        if (f.contains("quem te criou") || f.contains("quem é o teu criador")) {
            responder("Fui criada por Saímon.");
        } else if (f.contains("que horas") || f.contains("hora")) {
            String hora = new SimpleDateFormat("HH:mm", Locale.ROOT).format(new Date());
            responder("São " + hora + ".");
        } else if (f.startsWith("abre ") || f.startsWith("abrir ")) {
            abrirApp(f.replaceFirst("abr(e|ir) ", "").trim());
        } else if (f.contains("olá") || f.contains("ola")) {
            responder("Olá, Saímon. Como posso ajudar?");
        } else {
            responder("Disseste: " + frase);
        }
    }

    private void abrirApp(String nome) {
        PackageManager pm = getPackageManager();
        List<ApplicationInfo> apps = pm.getInstalledApplications(0);
        for (ApplicationInfo app : apps) {
            String rotulo = pm.getApplicationLabel(app).toString().toLowerCase(Locale.ROOT);
            if (rotulo.contains(nome)) {
                Intent abrir = pm.getLaunchIntentForPackage(app.packageName);
                if (abrir != null) {
                    responder("A abrir " + rotulo + ".");
                    startActivity(abrir);
                    return;
                }
            }
        }
        responder("Não encontrei a app " + nome + ".");
    }

    private void responder(String resposta) {
        texto.setText(resposta);
        if (voz != null) {
            voz.speak(resposta, TextToSpeech.QUEUE_FLUSH, null, "luna");
        }
    }

    @Override
    protected void onDestroy() {
        if (ouvido != null) ouvido.destroy();
        if (voz != null) voz.shutdown();
        super.onDestroy();
    }
}
