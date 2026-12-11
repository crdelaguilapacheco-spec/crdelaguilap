package com.dpcr.skillforge;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Typeface;
import android.view.View;
import android.widget.*;
import android.text.InputType;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import androidx.security.crypto.EncryptedSharedPreferences;
import androidx.security.crypto.MasterKey;

public class MainActivity extends Activity {
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private EditText apiKey, model, prompt;
    private TextView transcript, status;
    private android.content.SharedPreferences prefs;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        try {
            MasterKey masterKey = new MasterKey.Builder(this)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build();
            prefs = EncryptedSharedPreferences.create(this, "skillforge_secure", masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM);
        } catch (Exception e) {
            Toast.makeText(this, "No se pudo inicializar el almacén cifrado.", Toast.LENGTH_LONG).show();
            finish(); return;
        }
        buildUi();
    }

    private TextView label(String text, int size, boolean bold) {
        TextView v = new TextView(this); v.setText(text); v.setTextSize(size);
        v.setTextColor(0xFF24212B); if (bold) v.setTypeface(null, Typeface.BOLD);
        v.setPadding(0, 10, 0, 8); return v;
    }
    private EditText field(String hint, String value, boolean secret) {
        EditText e = new EditText(this); e.setSingleLine(true); e.setText(value); e.setHint(hint);
        e.setTextSize(14); e.setPadding(14, 8, 14, 8);
        if (secret) e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        return e;
    }
    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(22, 22, 22, 22); root.setBackgroundColor(0xFFF7F5FC);
        scroll.addView(root); setContentView(scroll);
        root.addView(label("SkillForge", 28, true));
        root.addView(label("Asistente de IA · OpenRouter", 14, false));
        root.addView(label("API Key de OpenRouter", 14, true));
        apiKey = field("sk-or-…", prefs.getString("key", ""), true); root.addView(apiKey);
        root.addView(label("Modelo", 14, true));
        model = field("openai/gpt-4o-mini", prefs.getString("model", "openai/gpt-4o-mini"), false); root.addView(model);
        Button save = new Button(this); save.setText("Guardar configuración"); root.addView(save);
        save.setOnClickListener(v -> {
            prefs.edit().putString("key", apiKey.getText().toString().trim())
                .putString("model", model.getText().toString().trim()).apply();
            status.setText("Configuración guardada cifrada en este dispositivo.");
        });
        root.addView(label("Conversación", 18, true));
        transcript = label("¡Hola! Introduce tu clave de OpenRouter y escribe un mensaje.", 15, false);
        transcript.setBackgroundColor(0xFFFFFFFF); transcript.setPadding(14, 14, 14, 14); root.addView(transcript);
        prompt = field("Escribe tu mensaje…", "", false); prompt.setSingleLine(false); prompt.setMinLines(2); root.addView(prompt);
        Button send = new Button(this); send.setText("Enviar mensaje"); root.addView(send);
        send.setOnClickListener(v -> sendMessage());
        status = label("Listo", 12, false); root.addView(status);
        root.addView(label("La clave se almacena cifrada con Android Keystore. No compartas tu API Key. El modelo debe estar disponible en tu cuenta de OpenRouter.", 12, false));
    }
    private void sendMessage() {
        final String text = prompt.getText().toString().trim();
        final String key = apiKey.getText().toString().trim();
        final String mdl = model.getText().toString().trim();
        if (text.isEmpty()) return;
        if (key.isEmpty()) { status.setText("Introduce tu API Key de OpenRouter."); return; }
        if (mdl.isEmpty()) { status.setText("Indica un modelo de OpenRouter."); return; }
        prefs.edit().putString("key", key).putString("model", mdl).apply();
        transcript.append("\n\nTú: " + text); prompt.setText(""); status.setText("Consultando OpenRouter…");
        worker.execute(() -> {
            HttpURLConnection c = null;
            try {
                JSONObject body = new JSONObject(); body.put("model", mdl);
                JSONArray messages = new JSONArray();
                messages.put(new JSONObject().put("role", "user").put("content", text));
                body.put("messages", messages);
                c = (HttpURLConnection)new URL("https://openrouter.ai/api/v1/chat/completions").openConnection();
                c.setRequestMethod("POST"); c.setConnectTimeout(20000); c.setReadTimeout(60000); c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json");
                c.setRequestProperty("Authorization", "Bearer " + key);
                c.setRequestProperty("HTTP-Referer", "https://skillforge.app");
                c.setRequestProperty("X-OpenRouter-Title", "SkillForge Android");
                try (OutputStream os = c.getOutputStream()) { os.write(body.toString().getBytes(StandardCharsets.UTF_8)); }
                int code = c.getResponseCode();
                InputStream in = code < 400 ? c.getInputStream() : c.getErrorStream();
                ByteArrayOutputStream out = new ByteArrayOutputStream(); byte[] buf = new byte[8192]; int n;
                if (in != null) { while ((n = in.read(buf)) != -1) out.write(buf, 0, n); in.close(); }
                String raw = out.toString("UTF-8");
                if (code < 200 || code >= 300) {
                    String detail = raw;
                    try {
                        JSONObject err = new JSONObject(raw);
                        if (err.has("error")) {
                            Object e = err.get("error");
                            detail = e instanceof JSONObject ? ((JSONObject)e).optString("message", raw) : String.valueOf(e);
                        }
                    } catch (Exception ignored) {}
                    final String message = "HTTP " + code + " — " + detail;
                    runOnUiThread(() -> status.setText("Error OpenRouter: " + message));
                    return;
                }
                JSONObject result = new JSONObject(raw);
                String answer = result.getJSONArray("choices").getJSONObject(0)
                    .getJSONObject("message").getString("content");
                runOnUiThread(() -> { transcript.append("\n\nSkillForge: " + answer); status.setText("Respuesta recibida."); });
            } catch (Exception ex) {
                String msg = ex.getClass().getSimpleName() + ": " + ex.getMessage();
                runOnUiThread(() -> status.setText("Error de conexión: " + msg));
            } finally { if (c != null) c.disconnect(); }
        });
    }
    @Override protected void onDestroy() { super.onDestroy(); worker.shutdownNow(); }
}
