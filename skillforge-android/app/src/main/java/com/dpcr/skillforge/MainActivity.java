package com.dpcr.skillforge;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.Typeface;
import android.content.Intent;
import android.net.Uri;
import android.text.InputType;
import android.view.View;
import android.widget.*;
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
  private static final int PICK_IMAGE=4101;
  private final ExecutorService worker=Executors.newSingleThreadExecutor();
  private android.content.SharedPreferences prefs;
  private LinearLayout content;
  private EditText apiKey,chatModel,chatPrompt,videoPrompt;
  private TextView status,transcript;
  private ImageView preview;
  private Uri selectedImage;
  private Spinner videoModel;

  @Override public void onCreate(Bundle b) {
    super.onCreate(b);
    try {
      MasterKey mk=new MasterKey.Builder(this).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build();
      prefs=EncryptedSharedPreferences.create(this,"skillforge_secure",mk,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM);
    } catch(Exception e) { Toast.makeText(this,"No se pudo inicializar el almacén cifrado.",Toast.LENGTH_LONG).show(); finish(); return; }
    showVideoStudio();
  }
  private TextView label(String s,int size,boolean bold) {
    TextView t=new TextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(0xFF24212B);
    if(bold)t.setTypeface(null,Typeface.BOLD); t.setPadding(0,10,0,8); return t;
  }
  private EditText field(String hint,String value,boolean secret,boolean multi) {
    EditText e=new EditText(this); e.setText(value); e.setHint(hint); e.setTextSize(15); e.setPadding(14,8,14,8);
    e.setSingleLine(!multi); if(multi){e.setMinLines(3);e.setGravity(android.view.Gravity.TOP);}
    if(secret)e.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD); return e;
  }
  private Button button(String s){Button b=new Button(this);b.setText(s);return b;}
  private void base(String subtitle) {
    ScrollView sc=new ScrollView(this); LinearLayout outer=new LinearLayout(this); outer.setOrientation(1);
    outer.setPadding(22,18,22,24); outer.setBackgroundColor(0xFFF7F5FC); sc.addView(outer); setContentView(sc);
    outer.addView(label("SkillForge",28,true)); outer.addView(label(subtitle,14,false));
    LinearLayout tabs=new LinearLayout(this); Button v=button("FOTO A VIDEO"), c=button("CHAT IA");
    tabs.addView(v,new LinearLayout.LayoutParams(0,-2,1)); tabs.addView(c,new LinearLayout.LayoutParams(0,-2,1)); outer.addView(tabs);
    v.setOnClickListener(x->showVideoStudio()); c.setOnClickListener(x->showChat());
    content=new LinearLayout(this); content.setOrientation(1); outer.addView(content);
  }
  private void showVideoStudio() {
    base("Estudio creativo · Animación de fotografías");
    content.addView(label("Crea un video desde tu fotografía",21,true));
    content.addView(label("1. Selecciona una fotografía",16,true));
    Button pick=button("SELECCIONAR FOTO"); content.addView(pick);
    preview=new ImageView(this); preview.setAdjustViewBounds(true); preview.setScaleType(ImageView.ScaleType.FIT_CENTER); preview.setBackgroundColor(Color.WHITE);
    LinearLayout.LayoutParams ip=new LinearLayout.LayoutParams(-1,520); ip.setMargins(0,10,0,10); content.addView(preview,ip);
    pick.setOnClickListener(x->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("image/*");startActivityForResult(i,PICK_IMAGE);});
    content.addView(label("2. Describe cómo quieres animarla",16,true));
    videoPrompt=field("Ejemplo: caminar naturalmente, cámara cinematográfica, conservar exactamente los rostros originales…","",false,true); content.addView(videoPrompt);
    content.addView(label("3. Modelo de generación",16,true));
    videoModel=new Spinner(this);
    String[] choices={"Seleccionar proveedor de video","Kling AI (requiere API compatible)","Runway (requiere API compatible)","Luma (requiere API compatible)","Otro proveedor"};
    ArrayAdapter<String> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,choices); a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item); videoModel.setAdapter(a); content.addView(videoModel);
    content.addView(label("Formato: vertical 9:16 · Prioridad: conservar identidad y rostros",13,false));
    Button gen=button("GENERAR VIDEO"); content.addView(gen); status=label("Selecciona una foto para comenzar.",13,false); content.addView(status);
    gen.setOnClickListener(x->{
      if(selectedImage==null){status.setText("Primero selecciona una fotografía.");return;}
      if(videoPrompt.getText().toString().trim().isEmpty()){status.setText("Escribe un prompt para animar la fotografía.");return;}
      if(videoModel.getSelectedItemPosition()==0){status.setText("Selecciona un proveedor de generación de video.");return;}
      status.setText("Interfaz lista. Falta configurar la API oficial del proveedor para generar videos. OpenRouter se conserva para chat y no genera videos.");
    });
    content.addView(label("OpenRouter sirve para chat de texto; no convierte fotografías en videos. Se necesita una API de video compatible y sus credenciales.",12,false));
  }
  @Override protected void onActivityResult(int req,int res,Intent data) {
    super.onActivityResult(req,res,data);
    if(req==PICK_IMAGE&&res==RESULT_OK&&data!=null&&data.getData()!=null){
      selectedImage=data.getData(); try{getContentResolver().takePersistableUriPermission(selectedImage,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}
      if(preview!=null)preview.setImageURI(selectedImage); if(status!=null)status.setText("Fotografía cargada correctamente.");
    }
  }
  private void showChat() {
    base("Asistente de IA · OpenRouter");
    content.addView(label("Configuración de OpenRouter",18,true)); content.addView(label("API Key",14,true));
    apiKey=field("sk-or-…",prefs.getString("key",""),true,false); content.addView(apiKey);
    content.addView(label("Modelo de chat",14,true)); chatModel=field("openai/gpt-4o-mini",prefs.getString("model","openai/gpt-4o-mini"),false,false); content.addView(chatModel);
    Button save=button("GUARDAR CONFIGURACIÓN"); content.addView(save);
    save.setOnClickListener(x->{prefs.edit().putString("key",apiKey.getText().toString().trim()).putString("model",chatModel.getText().toString().trim()).apply();status.setText("Configuración guardada cifrada en este dispositivo.");});
    content.addView(label("Conversación",18,true)); transcript=label("¡Hola! Introduce tu clave de OpenRouter y escribe un mensaje.",15,false);
    transcript.setBackgroundColor(Color.WHITE);transcript.setPadding(14,14,14,14);content.addView(transcript);
    chatPrompt=field("Escribe tu mensaje…","",false,true);content.addView(chatPrompt);
    Button send=button("ENVIAR MENSAJE");content.addView(send);status=label("Configuración guardada cifrada en este dispositivo.",12,false);content.addView(status);
    send.setOnClickListener(x->sendMessage());content.addView(label("La clave se almacena cifrada con Android Keystore. No compartas tu API Key.",12,false));
  }
  private void sendMessage() {
    final String text=chatPrompt.getText().toString().trim(), key=apiKey.getText().toString().trim(), mdl=chatModel.getText().toString().trim();
    if(text.isEmpty())return;if(key.isEmpty()){status.setText("Introduce tu API Key de OpenRouter.");return;}if(mdl.isEmpty()){status.setText("Indica un modelo de OpenRouter.");return;}
    prefs.edit().putString("key",key).putString("model",mdl).apply();transcript.append("\n\nTú: "+text);chatPrompt.setText("");status.setText("Consultando OpenRouter…");
    worker.execute(()->{HttpURLConnection c=null;try{
      JSONObject body=new JSONObject();body.put("model",mdl);JSONArray msgs=new JSONArray();msgs.put(new JSONObject().put("role","user").put("content",text));body.put("messages",msgs);
      c=(HttpURLConnection)new URL("https://openrouter.ai/api/v1/chat/completions").openConnection();c.setRequestMethod("POST");c.setConnectTimeout(20000);c.setReadTimeout(60000);c.setDoOutput(true);
      c.setRequestProperty("Content-Type","application/json");c.setRequestProperty("Authorization","Bearer "+key);c.setRequestProperty("HTTP-Referer","https://skillforge.app");c.setRequestProperty("X-OpenRouter-Title","SkillForge Android");
      try(OutputStream os=c.getOutputStream()){os.write(body.toString().getBytes(StandardCharsets.UTF_8));}
      int code=c.getResponseCode();InputStream in=code<400?c.getInputStream():c.getErrorStream();ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buf=new byte[8192];int n;
      if(in!=null){while((n=in.read(buf))!=-1)out.write(buf,0,n);in.close();}String raw=out.toString("UTF-8");
      if(code<200||code>=300){final String msg="HTTP "+code+" — "+raw;runOnUiThread(()->status.setText("Error OpenRouter: "+msg));return;}
      String answer=new JSONObject(raw).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content");
      runOnUiThread(()->{transcript.append("\n\nSkillForge: "+answer);status.setText("Respuesta recibida.");});
    }catch(Exception e){String msg=e.getClass().getSimpleName()+": "+e.getMessage();runOnUiThread(()->status.setText("Error de conexión: "+msg));}
    finally{if(c!=null)c.disconnect();}});
  }
  @Override protected void onDestroy(){super.onDestroy();worker.shutdownNow();}
}
