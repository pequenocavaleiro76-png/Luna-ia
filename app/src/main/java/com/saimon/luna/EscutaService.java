package com.saimon.luna;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class EscutaService extends Service {

    private SpeechRecognizer ouvido;
    private TextToSpeech voz;
    private Handler handler;
    private boolean ativo = false;
    private boolean falando = false;
    private boolean aguardandoComando = false;

    @Override
    public void onCreate() {
        super.onCreate();
        handler = new Handler(Looper.getMainLooper());

        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(
                "escuta", "Escuta da Luna", NotificationManager.IMPORTANCE_LOW));

        Intent abrir = new Intent(this, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(this, 0, abrir,
                PendingIntent.FLAG_IMMUTABLE);

        Notification notificacao = new Notification.Builder(this, "escuta")
                .setContentTitle("Luna à escuta")
                .setContentText("Diz \"Luna\" para falar comigo")
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setContentIntent(pi)
                .build();

        if (Build.VERSION.SDK_INT >= 30) {
            startForeground(1, notificacao,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
        } else {
            startForeground(1, notificacao);
        }

        voz = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                voz.setLanguage(new Locale("pt", "PT"));
                voz.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                    public void onStart(String id) {}
                    public void onDone(String id) {
                        falando = false;
                        handler.post(() -> ouvir());
                    }
                    public void onError(String id) {
                        falando = false;
                        handler.post(() -> ouvir());
                    }
                });
            }
        });

        ativo = true;
        ouvir();
    }

    private void ouvir() {
        if (!ativo || falando) return;
        if (ouvido != null) ouvido.destroy();
        ouvido = SpeechRecognizer.createSpeechRecognizer(this);
        ouvido.setRecognitionListener(new RecognitionListener() {
            public void onReadyForSpeech(Bundle p) {}
            public void onBeginningOfSpeech() {}
            public void onRmsChanged(float rms) {}
            public void onBufferReceived(byte[] b) {}
            public void onEndOfSpeech() {}
            public void onError(int erro) {
                handler.postDelayed(() -> ouvir(), 600);
            }
            public void onResults(Bundle resultados) {
                ArrayList<String> lista = resultados.getStringArrayList(
                        SpeechRecognizer.RESULTS_RECOGNITION);
                if (lista != null && !lista.isEmpty()) {
                    escutou(lista.get(0));
                } else {
                    handler.postDelayed(() -> ouvir(), 300);
                }
            }
            public void onPartialResults(Bundle p) {}
            public void onEvent(int tipo, Bundle p) {}
        });

        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-PT");
        intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false);
        ouvido.startListening(intent);
    }

    private void escutou(String frase) {
        String f = frase.toLowerCase(Locale.ROOT).trim();

        if (aguardandoComando) {
            aguardandoComando = false;
            pensar(f);
            return;
        }

        int pos = f.indexOf("luna");
        if (pos >= 0) {
            String resto = f.substring(pos + 4).replaceAll("^[,.:!? ]+", "").trim();
            if (resto.length() > 2) {
                pensar(resto);
            } else {
                aguardandoComando = true;
                responder("Estou a ouvir.");
            }
        } else {
            handler.postDelayed(() -> ouvir(), 300);
        }
    }

    private void pensar(String f) {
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
            responder("Disseste: " + f);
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
                    abrir.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    responder("A abrir " + rotulo + ".");
                    startActivity(abrir);
                    return;
                }
            }
        }
        responder("Não encontrei a app " + nome + ".");
    }

    private void responder(String resposta) {
        falando = true;
        if (ouvido != null) ouvido.stopListening();
        voz.speak(resposta, TextToSpeech.QUEUE_FLUSH, null, "luna");
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        ativo = false;
        if (ouvido != null) ouvido.destroy();
        if (voz != null) voz.shutdown();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
