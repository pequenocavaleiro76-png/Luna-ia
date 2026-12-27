package com.saimon.luna;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.ContactsContract;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class Comandos {

    public interface Callback {
        void responder(String resposta);
    }

    public static void executar(Context ctx, String comando, Callback cb) {
        String c = normalizar(comando);

        if (c.contains("que horas") || c.equals("horas")) {
            cb.responder("São " + new SimpleDateFormat("HH:mm", Locale.ROOT).format(new Date()) + ".");
            return;
        }
        if (c.contains("que dia") || c.contains("data de hoje")) {
            cb.responder("Hoje é " + new SimpleDateFormat("EEEE, d 'de' MMMM 'de' yyyy",
                    new Locale("pt", "PT")).format(new Date()) + ".");
            return;
        }
        if (c.startsWith("abre ") || c.startsWith("abrir ")) {
            String nome = c.replaceFirst("^(abre|abrir) ", "").trim();
            abrirApp(ctx, nome, cb);
            return;
        }
        if (c.startsWith("liga ") || c.startsWith("ligar ") || c.startsWith("telefona ")) {
            String nome = c.replaceFirst("^(liga|ligar|telefona)( para| ao| a)? ", "").trim();
            ligar(ctx, nome, cb);
            return;
        }
        if (c.contains("o teu nome") || c.contains("quem es")) {
            cb.responder("Sou a Luna, criada pelo Saímon.");
            return;
        }
        perguntarGemini(ctx, comando, cb);
    }

    private static void abrirApp(Context ctx, String nome, Callback cb) {
        PackageManager pm = ctx.getPackageManager();
        String alvo = normalizar(nome);
        Intent abrir = null;
        String nomeReal = null;
        for (android.content.pm.ApplicationInfo app : pm.getInstalledApplications(0)) {
            String rotulo = pm.getApplicationLabel(app).toString();
            if (normalizar(rotulo).contains(alvo)) {
                abrir = pm.getLaunchIntentForPackage(app.packageName);
                nomeReal = rotulo;
                if (abrir != null) break;
            }
        }
        if (abrir == null) {
            cb.responder("Não encontrei a aplicação " + nome + ".");
        } else {
            abrir.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(abrir);
            cb.responder("A abrir " + nomeReal + ".");
        }
    }

    private static void ligar(Context ctx, String nome, Callback cb) {
        String numero = null;
        String nomeReal = null;
        try {
            Cursor cursor = ctx.getContentResolver().query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    new String[]{ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                            ContactsContract.CommonDataKinds.Phone.NUMBER},
                    null, null, null);
            if (cursor != null) {
                while (cursor.moveToNext()) {
                    String contacto = cursor.getString(0);
                    if (contacto != null && normalizar(contacto).contains(normalizar(nome))) {
                        nomeReal = contacto;
                        numero = cursor.getString(1);
                        break;
                    }
                }
                cursor.close();
            }
        } catch (Exception e) {
            cb.responder("Não tenho permissão para ver os contactos.");
            return;
        }
        if (numero == null) {
            cb.responder("Não encontrei " + nome + " nos contactos.");
            return;
        }
        try {
            Intent chamada = new Intent(Intent.ACTION_CALL,
                    Uri.parse("tel:" + numero.replace(" ", "")));
            chamada.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(ch
