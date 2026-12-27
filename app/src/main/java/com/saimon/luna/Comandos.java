package com.saimon.luna;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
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
import java.text.Normalizer;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Comandos {

    public interface Resposta {
        void dizer(String texto);
    }

    public static void executar(Context ctx, String frase, Resposta r) {
        String f = frase.toLowerCase(Locale.ROOT).trim();

        if (f.contains("quem te criou") || f.contains("quem é o teu criador")) {
            r.dizer("Fui criada por Saímon.");
        } else if (f.contains("que horas") || f.equals("horas")) {
            String hora = new SimpleDateFormat("HH:mm", Locale.ROOT).format(new Date());
            r.dizer("São " + hora + ".");
        } else if (f.contains("que dia") || f.contains("data de hoje")) {
            String dia = new SimpleDateFormat("EEEE, d 'de' MMMM", new Locale("pt", "PT"))
                    .format(new Date());
            r.dizer("Hoje é " + dia + ".");
        } else if (f.contains("lanterna")) {
            boolean ligar = !f.contains("desliga") && !f.contains("apaga");
            lanterna(ctx, ligar, r);
        } else if (f.startsWith("abre ") || f.startsWith("abrir ")) {
            abrirApp(ctx, f.replaceFirst("abr(e|ir) ", "").trim(), r);
        } else if (f.startsWith("liga ") || f.startsWith("ligar ")
                || f.startsWith("telefona ")) {
            String nome = f.replaceFirst("(liga|ligar|telefona) (para |ao |a )?", "").trim();
            ligar(ctx, nome, r);
        } else if (f.contains("mensagem para ")) {
            mensagem(ctx, f, r);
        } else if (f.startsWith("toca ") || f.startsWith("tocar ")
                || f.startsWith("põe música") || f.startsWith("poe musica")) {
            String musica = f.replaceFirst("(toca|tocar) (música |musica )?", "")
                    .replaceFirst("(põe|poe) (música|musica) ?", "").trim();
            tocarMusica(ctx, musica, r);
        } else if (f.equals("olá") || f.equals("ola")) {
            r.dizer("Olá, Saímon. Como posso ajudar?");
        } else {
            pesquisar(ctx, frase, r);
        }
    }

    private static String semAcentos(String s) {
        return Normalizer.normalize(s.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
    }

    private static void lanterna(Context ctx, boolean ligar, Resposta r) {
        try {
            android.hardware.camera2.CameraManager cm =
                    (android.hardware.camera2.CameraManager)
                            ctx.getSystemService(Context.CAMERA_SERVICE);
            for (String id : cm.getCameraIdList()) {
                Boolean flash = cm.getCameraCharacteristics(id).get(
                        android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE);
                if (flash != null && flash) {
                    cm.setTorchMode(id, ligar);
                    r.dizer(ligar ? "Lanterna ligada." : "Lanterna desligada.");
                    return;
                }
            }
            r.dizer("Este telemóvel não tem lanterna.");
        } catch (Exception e) {
            r.dizer("Não consegui mexer na lanterna.");
        }
    }

    private static void abrirApp(Context ctx, String nome, Resposta r) {
        nome = semAcentos(nome.replaceFirst("^(o|a|os|as|um|uma) ", "").trim());
        PackageManager pm = ctx.getPackageManager();
        List<ApplicationInfo> apps = pm.getInstalledApplications(0);
        for (ApplicationInfo app : apps) {
            String rotulo = semAcentos(pm.getApplicationLabel(app).toString());
            if (rotulo.contains(nome)) {
                Intent abrir = pm.getLaunchIntentForPackage(app.packageName);
                if (abrir != null) {
                    abrir.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    r.dizer("A abrir " + rotulo + ".");
                    ctx.startActivity(abrir);
                    return;
                }
            }
        }
        r.dizer("Não encontrei a app " + nome + ".");
    }

    private static String numeroDoContacto(Context ctx, String nome) {
        if (ctx.checkSelfPermission(Manifest.permission.READ_CONTACTS)
                != PackageManager.PERMISSION_GRANTED) {
            return null;
        }
        Cursor c = ctx.getContentResolver().query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                new String[]{ContactsContract.CommonDataKinds.Phone.NUMBER},
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " LIKE ?",
                new String[]{"%" + nome + "%"}, null);
        String numero = null;
        if (c != null) {
            if (c.moveToFirst()) numero = c.getString(0);
            c.close();
        }
        return numero;
    }

    private static void ligar(Context ctx, String nome, Resposta r) {
        String numero = nome.replaceAll("[^0-9+]", "");
        if (numero.length() < 7) {
            numero = numeroDoContacto(ctx, nome);
        }
        if (numero == null) {
            r.dizer("Não encontrei o contacto " + nome + ".");
            return;
        }
        boolean podeLigar = ctx.checkSelfPermission(Manifest.permission.CALL_PHONE)
                == PackageManager.PERMISSION_GRANTED;
        Intent intent = new Intent(
                podeLigar ? Intent.ACTION_CALL : Intent.ACTION_DIAL,
                Uri.parse("tel:" + numero));
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        r.dizer("A ligar para " + nome + ".");
        ctx.startActivity(intent);
    }

    private static void mensagem(Context ctx, String f, Resposta r) {
        Matcher m = Pattern.compile(
                "mensagem para (.+?) (a dizer|dizendo|que diga) (.+)").matcher(f);
        if (!m.find()) {
            r.dizer("Diz assim: manda mensagem para o nome, a dizer, e depois a mensagem.");
            return;
        }
        String nome = m.group(1).trim();
        String texto = m.group(3).trim();
        String numero = numeroDoContacto(ctx, nome);
        if (numero == null) {
            r.dizer("Não encontrei o contacto " + nome + ".");
            return;
        }
        String limpo = numero.replaceAll("[^0-9]", "");
        if (limpo.length() == 9) limpo = "258" + limpo;
        Intent intent = new Intent(Intent.ACTION_VIEW,
                Uri.parse("https://wa.me/" + limpo + "?text=" + Uri.encode(texto)));
        intent.setPackage("com.whatsapp");
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            r.dizer("Mensagem escrita para " + nome + ". É só tocares em enviar.");
            ctx.startActivity(intent);
        } catch (Exception e) {
            Intent sms = new Intent(Intent.ACTION_SENDTO, Uri.parse("sms:" + numero));
            sms.putExtra("sms_body", texto);
            sms.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(sms);
        }
    }

    private static void tocarMusica(Context ctx, String musica, Resposta r) {
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(
                "https://www.youtube.com/results?search_query=" + Uri.encode(musica)));
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        r.dizer("A procurar " + musica + " no YouTube.");
        ctx.startActivity(intent);
    }

    private static void pesquisar(Context ctx, String pergunta, Resposta r) {
        new Thread(() -> {
            String chave = ctx.getSharedPreferences("luna", Context.MODE_PRIVATE)
                    .getString("gemini", "");
            String resposta = null;
            if (!chave.isEmpty()) {
                resposta = gemini(chave, pergunta);
            }
            if (resposta == null) {
                String tema = pergunta.toLowerCase(Locale.ROOT)
                        .replaceFirst("^(quem foi|quem é|quem e|o que é|o que e|onde fica|quando foi) ", "")
                        .replace("?", "").trim();
                resposta = wikipedia(tema);
            }
            if (resposta == null) {
                r.dizer(chave.isEmpty()
                        ? "Ainda não tenho a chave do Gemini guardada."
                        : "Não consegui responder a isso agora.");
            } else {
                r.dizer(resposta);
            }
        }).start();
    }

    private static String gemini(String chave, String pergunta) {
        try {
            URL url = new URL("https://generativelanguage.googleapis.com/v1beta/models/"
                    + "gemini-2.5-flash:generateContent?key=" + chave);
            HttpURLConnection ligacao = (HttpURLConnection) url.openConnection();
            ligacao.setRequestMethod("POST");
            ligacao.setRequestProperty("Content-Type", "application/json");
            ligacao.setConnectTimeout(15000);
            ligacao.setReadTimeout(30000);
            ligacao.setDoOutput(true);

            String prompt = "És a Luna, assistente pessoal criada por Saímon. "
                    + "Responde em português, de forma curta, no máximo 3 frases, "
                    + "sem listas nem símbolos, porque a resposta vai ser lida em voz alta. "
                    + "Pergunta: " + pergunta;

            JSONObject corpo = new JSONObject()
                    .put("contents", new JSONArray()
                            .put(new JSONObject()
                                    .put("parts", new JSONArray()
                                            .put(new JSONObject().put("text", prompt)))));

            OutputStream saida = ligacao.getOutputStream();
            saida.write(corpo.toString().getBytes("UTF-8"));
            saida.close();

            if (ligacao.getResponseCode() != 200) return null;

            BufferedReader leitor = new BufferedReader(
                    new InputStreamReader(ligacao.getInputStream(), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String linha;
            while ((linha = leitor.readLine())
