package com.via.ai;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import org.json.JSONObject;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class MainActivity extends Activity {
    private LinearLayout messages;
    private EditText prompt;
    private TextToSpeech tts;
    private String token = "";
    private static final int SPEECH = 41;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(0xFF090B12); getWindow().setNavigationBarColor(0xFF090B12);\n        token = getSharedPreferences("via", MODE_PRIVATE).getString("token", "");
        tts = new TextToSpeech(this, status -> { if(status == TextToSpeech.SUCCESS) tts.setLanguage(Locale.getDefault()); });
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setPadding(18,22,18,14); root.setBackgroundColor(0xFF090B12);
        TextView brand = new TextView(this); brand.setText("VIA AI   •   Your Intelligent World"); brand.setTextColor(0xFFFFFFFF); brand.setTextSize(21); brand.setPadding(4,8,4,16); root.addView(brand);
        TextView status = new TextView(this); status.setText("AI assistant  ·  Connect your backend to start"); status.setTextColor(0xFF9AA4B2); root.addView(status);
        ScrollView scroll = new ScrollView(this); messages = new LinearLayout(this); messages.setOrientation(LinearLayout.VERTICAL); scroll.addView(messages); root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        addMessage("VIA AI", "Hello! Ask me anything, or use the microphone for voice input.");
        LinearLayout actions = new LinearLayout(this); actions.setOrientation(LinearLayout.HORIZONTAL);
        Button voice = button("Voice"); voice.setOnClickListener(v -> startVoice()); actions.addView(voice,new LinearLayout.LayoutParams(0,-2,1));
        Button share = button("Screen share"); share.setOnClickListener(v -> addMessage("Screen share", "Screen sharing is planned for a later tested release. This build does not capture or upload your screen.")); actions.addView(share,new LinearLayout.LayoutParams(0,-2,1));\n        Button account = button("Account"); account.setOnClickListener(v -> showAccount()); actions.addView(account,new LinearLayout.LayoutParams(0,-2,1));
        root.addView(actions);
        LinearLayout composer = new LinearLayout(this); composer.setGravity(Gravity.CENTER_VERTICAL);
        prompt = new EditText(this); prompt.setSingleLine(false); prompt.setHint("Message VIA AI..."); prompt.setHintTextColor(0xFF7C8797); prompt.setTextColor(0xFFFFFFFF); prompt.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF64748B)); composer.addView(prompt,new LinearLayout.LayoutParams(0,-2,1));
        Button send=button("Send"); send.setOnClickListener(v -> sendMessage()); composer.addView(send); root.addView(composer); setContentView(root);
    }

    private void showAccount() {
        if (!token.isEmpty()) {
            new android.app.AlertDialog.Builder(this).setTitle("VIA AI account").setMessage("You are signed in.").setPositiveButton("Sign out",(d,w)->{token="";getSharedPreferences("via",MODE_PRIVATE).edit().remove("token").apply();addMessage("Account","Signed out.");}).setNegativeButton("Close",null).show();
            return;
        }
        LinearLayout form=new LinearLayout(this); form.setOrientation(LinearLayout.VERTICAL); form.setPadding(28,8,28,4);
        EditText email=new EditText(this); email.setHint("Email address"); email.setInputType( android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS); form.addView(email);
        EditText pass=new EditText(this); pass.setHint("Password (10+ characters)"); pass.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD); form.addView(pass);
        new android.app.AlertDialog.Builder(this).setTitle("VIA AI account").setView(form).setPositiveButton("Sign in",(d,w)->authenticate(email.getText().toString(),pass.getText().toString(),false)).setNegativeButton("Create account",(d,w)->authenticate(email.getText().toString(),pass.getText().toString(),true)).setNeutralButton("Cancel",null).show();
    }
    private void authenticate(String email,String password,boolean register) {
        new Thread(()->{String message;try{
            JSONObject body=new JSONObject().put("email",email).put("password",password);
            HttpURLConnection c=(HttpURLConnection)new URL(BuildConfig.API_BASE_URL+(register?"/api/auth/register":"/api/auth/login")).openConnection();
            c.setRequestMethod("POST");c.setConnectTimeout(15000);c.setReadTimeout(20000);c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json");
            try(OutputStream os=c.getOutputStream()){os.write(body.toString().getBytes(StandardCharsets.UTF_8));}
            int code=c.getResponseCode();InputStream in=code<400?c.getInputStream():c.getErrorStream();ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[2048];int n;while((n=in.read(b))!=-1)out.write(b,0,n);
            JSONObject result=new JSONObject(out.toString("UTF-8"));if(code>=400)throw new Exception(result.optString("error","Sign in failed"));
            token=result.getString("token");getSharedPreferences("via",MODE_PRIVATE).edit().putString("token",token).apply();message="Account connected.";c.disconnect();
        }catch(Exception e){message=e.getMessage()==null?"Account request failed":e.getMessage();}
        final String m=message;runOnUiThread(()->addMessage("Account",m));}).start();
    }
\n    private Button button(String text) { Button b=new Button(this); b.setText(text); b.setTextColor(0xFFFFFFFF); b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF6547D9)); return b; }
    private void addMessage(String who,String body) { TextView t=new TextView(this); t.setText(who+"\n"+body); t.setTextColor(0xFFE8ECF3); t.setTextSize(15); t.setPadding(14,12,14,12); t.setBackgroundColor(0xFF171C28); LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2); lp.setMargins(0,8,0,8); messages.addView(t,lp); }
    private void sendMessage() { String text=prompt.getText().toString().trim(); if(text.isEmpty()) return; prompt.setText(""); addMessage("You",text); addMessage("VIA AI","Thinking..."); new Thread(() -> { String answer; try { JSONObject body=new JSONObject().put("message",text); HttpURLConnection c=(HttpURLConnection)new URL(BuildConfig.API_BASE_URL+"/api/chat").openConnection(); c.setRequestMethod("POST"); c.setConnectTimeout(15000); c.setReadTimeout(60000); c.setDoOutput(true); c.setRequestProperty("Content-Type","application/json"); if(!token.isEmpty()) c.setRequestProperty("Authorization","Bearer "+token); try(OutputStream os=c.getOutputStream()){os.write(body.toString().getBytes(StandardCharsets.UTF_8));} int code=c.getResponseCode(); InputStream in=code<400?c.getInputStream():c.getErrorStream(); ByteArrayOutputStream out=new ByteArrayOutputStream(); byte[] buffer=new byte[4096]; int n; while((n=in.read(buffer))!=-1){out.write(buffer,0,n);} JSONObject result=new JSONObject(out.toString("UTF-8")); answer=result.optString("answer",result.optString("error","Server error ("+code+")")); c.disconnect(); } catch(Exception e){ answer="Could not reach VIA AI. Check your backend URL and connection. Details: "+e.getMessage(); } final String a=answer; runOnUiThread(() -> { addMessage("VIA AI",a); if(tts!=null) tts.speak(a,TextToSpeech.QUEUE_FLUSH,null,"via-answer"); }); }).start(); }
    private void startVoice() { if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},42);return;} if(!SpeechRecognizer.isRecognitionAvailable(this)){addMessage("Voice","Speech recognition is unavailable on this device.");return;} Intent i=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH); i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM); i.putExtra(RecognizerIntent.EXTRA_PROMPT,"Speak to VIA AI"); try{startActivityForResult(i,SPEECH);}catch(Exception e){addMessage("Voice","Could not start speech recognition.");} }
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==SPEECH&&result==RESULT_OK&&data!=null){ArrayList<String> r=data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);if(r!=null&&!r.isEmpty()){prompt.setText(r.get(0));sendMessage();}}}
    @Override protected void onDestroy(){if(tts!=null){tts.stop();tts.shutdown();}super.onDestroy();}
}
