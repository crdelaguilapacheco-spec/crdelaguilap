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
    private EditText endpoint, apiKey, model, prompt;
    private Spinner provider;
    private TextView transcript, status;
    private Button sendButton;
    private boolean providerInitialized = false;
    private android.content.SharedPreferences prefs;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        try {
            MasterKey masterKey = new MasterKey.Builder(this).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build();
            prefs = EncryptedSharedPreferences.create(this, "skillforge_secure", masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM);
        } catch (Exception e) {
            Toast.makeText(this, "No se pudo inicializar el almacén seguro: " + e.getMessage(), Toast.LENGTH_LONG).show();
            finish(); return;
        }
        buildUi();
    }

    private TextView label(String text, int size, boolean bold) {
        TextView v = new TextView(this); v.setText(text); v.setTextSize(size); v.setTextColor(0xFF24212B);
        if (bold) v.setTypeface(null, Typeface.BOLD); v.setPadding(0, 10, 0, 8); return v;
    }
    private EditText field(String hint, String value, boolean secret) {
        EditText e = new EditText(this); e.setSingleLine(true); e.setText(value); e.setHint(hint); e.setTextSize(14);
        e.setPadding(14, 8, 14, 8); e.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF8A8298));
        if (secret) e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        return e;
    }
    private void buildUi() {
        ScrollView scroll = new ScrollView(this); scroll.setFillViewport(true);
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setPadding(22,22,22,22);
        root.setBackgroundColor(0xFFF7F5FC); scroll.addView(root); setContentView(scroll);
        root.addView(label("SkillForge",28,true)); root.addView(label("Asistente de IA · nube + Ollama",14,false));
        root.addView(label("Proveedor",15,true)); provider = new Spinner(this);
        String[] providers = {"OpenAI","OpenRouter","Ollama (red local)","Gemini","DeepSeek","Groq","Mistral","Together","Cerebras","xAI","Fireworks","Perplexity","GeminiProChat","Servidor personalizado"};
        provider.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,providers)); root.addView(provider);
        endpoint = field("URL del servicio",prefs.getString("endpoint","https://openrouter.ai/api/v1/chat/completions"),false);
        root.addView(label("Endpoint",14,true)); root.addView(endpoint);
        apiKey = field("Pega tu clave OpenRouter (sk-or-v1-...)",prefs.getString("key",""),true);
        root.addView(label("Clave API",14,true)); root.addView(apiKey);
        model = field("Modelo",prefs.getString("model","openai/gpt-4o-mini"),false);
        root.addView(label("Modelo",14,true)); root.addView(model);
        Button save = new Button(this); save.setText("Guardar configuración"); root.addView(save);
        save.setOnClickListener(v -> {
            prefs.edit().putString("endpoint",endpoint.getText().toString().trim()).putString("key",normalizeKey(apiKey.getText().toString())).putString("model",model.getText().toString().trim()).apply();
            apiKey.setText(normalizeKey(apiKey.getText().toString())); status.setText("Configuración guardada de forma cifrada en este dispositivo.");
        });
        root.addView(label("Conversación",18,true)); transcript = label("¡Hola! Configura tu proveedor y escribe un mensaje.",15,false);
        transcript.setBackgroundColor(0xFFFFFFFF); transcript.setPadding(14,14,14,14); root.addView(transcript);
        prompt = field("Escribe tu mensaje…","",false); prompt.setSingleLine(false); prompt.setMinLines(2); root.addView(prompt);
        sendButton = new Button(this); sendButton.setText("Enviar mensaje"); root.addView(sendButton); sendButton.setOnClickListener(v -> sendMessage());
        status = label("Listo",12,false); root.addView(status);
        root.addView(label("La clave se guarda cifrada. Usa una clave API propia y activa. No pegues la palabra 'Bearer' ni compartas tu clave. OpenRouter requiere una clave sk-or-v1-… y saldo/créditos disponibles.",12,false));
        String savedEndpoint = prefs.getString("endpoint", "https://openrouter.ai/api/v1/chat/completions");
        int savedProvider = 1;
        String[] endpointOptions = {"https://api.openai.com/v1/chat/completions","https://openrouter.ai/api/v1/chat/completions","http://192.168.1.100:11434/v1/chat/completions","https://generativelanguage.googleapis.com/v1beta/openai/chat/completions","https://api.deepseek.com/v1/chat/completions","https://api.groq.com/openai/v1/chat/completions","https://api.mistral.ai/v1/chat/completions","https://api.together.xyz/v1/chat/completions","https://api.cerebras.ai/v1/chat/completions","https://api.x.ai/v1/chat/completions","https://api.fireworks.ai/inference/v1/chat/completions","https://api.perplexity.ai/chat/completions","http://127.0.0.1:3000/v1/chat/completions","http://127.0.0.1:8000/v1/chat/completions"};
        for (int i=0; i<endpointOptions.length; i++) if (savedEndpoint.equals(endpointOptions[i])) savedProvider=i;
        provider.setSelection(savedProvider);
        provider.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onNothingSelected(AdapterView<?> a) {}
            public void onItemSelected(AdapterView<?> a, View v, int pos, long id) {
                if (!providerInitialized) { providerInitialized = true; return; }
                String[] urls = {"https://api.openai.com/v1/chat/completions","https://openrouter.ai/api/v1/chat/completions","http://192.168.1.100:11434/v1/chat/completions","https://generativelanguage.googleapis.com/v1beta/openai/chat/completions","https://api.deepseek.com/v1/chat/completions","https://api.groq.com/openai/v1/chat/completions","https://api.mistral.ai/v1/chat/completions","https://api.together.xyz/v1/chat/completions","https://api.cerebras.ai/v1/chat/completions","https://api.x.ai/v1/chat/completions","https://api.fireworks.ai/inference/v1/chat/completions","https://api.perplexity.ai/chat/completions","http://127.0.0.1:3000/v1/chat/completions","http://127.0.0.1:8000/v1/chat/completions"};
                String[] models = {"gpt-4o-mini","openai/gpt-4o-mini","llama3.2:3b","gemini-2.5-flash","deepseek-chat","llama-3.3-70b-versatile","mistral-small-latest","meta-llama/Llama-3.3-70B-Instruct-Turbo","llama3.3-70b","grok-3-mini","accounts/fireworks/models/llama-v3p3-70b-instruct","sonar","gemini-2.5-flash","your-model-id"};
                endpoint.setText(urls[pos]); model.setText(models[pos]);
            }
        });
    }
    private String normalizeKey(String value) {
        String k = value == null ? "" : value.trim();
        if (k.regionMatches(true,0,"Bearer ",0,7)) k = k.substring(7).trim();
        if (k.length() >= 2 && ((k.startsWith("\"") && k.endsWith("\"")) || (k.startsWith("'") && k.endsWith("'")))) k = k.substring(1,k.length()-1).trim();
        return k;
    }
    private void sendMessage() {
        final String text = prompt.getText().toString().trim(); if (text.isEmpty()) return;
        if (sendButton != null) sendButton.setEnabled(false);
        final String url = endpoint.getText().toString().trim(); final String key = normalizeKey(apiKey.getText().toString());
        final String mdl = model.getText().toString().trim();
        if (url.isEmpty() || mdl.isEmpty()) { status.setText("Completa el endpoint y el modelo."); if(sendButton!=null)sendButton.setEnabled(true); return; }
        if (url.startsWith("https://openrouter.ai/") && !key.startsWith("sk-or-v1-")) {
            status.setText("Clave OpenRouter no reconocida: debe comenzar con sk-or-v1-. Revisa que sea una API key activa."); if(sendButton!=null)sendButton.setEnabled(true); return;
        }
        if (key.isEmpty() && !url.startsWith("http://")) { status.setText("Falta la clave API del proveedor."); if(sendButton!=null)sendButton.setEnabled(true); return; }
        prefs.edit().putString("endpoint",url).putString("key",key).putString("model",mdl).apply();
        transcript.append("\n\nTú: " + text); prompt.setText(""); status.setText("Consultando modelo…");
        worker.execute(() -> {
            HttpURLConnection c = null;
            try {
                JSONObject body = new JSONObject(); body.put("model",mdl);
                body.put("messages",new JSONArray().put(new JSONObject().put("role","user").put("content",text)));
                c = (HttpURLConnection)new URL(url).openConnection(); c.setRequestMethod("POST"); c.setConnectTimeout(20000); c.setReadTimeout(60000); c.setDoOutput(true);
                c.setRequestProperty("Content-Type","application/json; charset=utf-8"); c.setRequestProperty("Accept","application/json");
                if (!key.isEmpty()) c.setRequestProperty("Authorization","Bearer " + key);
                if (url.startsWith("https://openrouter.ai/")) { c.setRequestProperty("HTTP-Referer","https://skillforge.app"); c.setRequestProperty("X-OpenRouter-Title","SkillForge Android"); }
                try (OutputStream os = c.getOutputStream()) { os.write(body.toString().getBytes(StandardCharsets.UTF_8)); }
                int code = c.getResponseCode(); InputStream in = code < 400 ? c.getInputStream() : c.getErrorStream();
                ByteArrayOutputStream out = new ByteArrayOutputStream(); byte[] buf = new byte[8192]; int n;
                if (in != null) { while ((n=in.read(buf))!=-1) out.write(buf,0,n); in.close(); }
                String raw = out.toString("UTF-8");
                if (code < 200 || code >= 300) {
                    String detail = raw;
                    try { JSONObject err = new JSONObject(raw); if (err.has("error")) { Object e=err.get("error"); detail=e instanceof JSONObject?((JSONObject)e).optString("message",raw):String.valueOf(e); } } catch(Exception ignored) {}
                    final String msg = "HTTP " + code + " — " + detail;
                    runOnUiThread(() -> { status.setText(code==401 ? "Autenticación rechazada: " + msg + " Comprueba la clave del proveedor." : "Error del proveedor: " + msg); if(sendButton!=null)sendButton.setEnabled(true); }); return;
                }
                JSONObject result = new JSONObject(raw); String answer = result.getJSONArray("choices").getJSONObject(0).getJSONObject("message").optString("content","(respuesta vacía)");
                runOnUiThread(() -> { transcript.append("\n\nSkillForge: " + answer); status.setText("Respuesta recibida."); if(sendButton!=null)sendButton.setEnabled(true); });
            } catch(Exception ex) { String msg=ex.getClass().getSimpleName()+": "+ex.getMessage(); runOnUiThread(() -> { status.setText("Error de conexión: "+msg); if(sendButton!=null)sendButton.setEnabled(true); }); }
            finally { if(c!=null)c.disconnect(); }
        });
    }
    @Override protected void onDestroy() { super.onDestroy(); worker.shutdownNow(); }
}
