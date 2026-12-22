package com.via.ai;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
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
    private TextView attachmentLabel;
    private TextToSpeech tts;
    private String token = "";
    private Uri selectedFile;
    private String selectedName = "";
    private String selectedMime = "application/octet-stream";
    private static final int SPEECH = 41, PICK_FILE = 44;
    private final int BG=0xFF0B0D12, PANEL=0xFF171B24, MUTED=0xFF929BAA, ACCENT=0xFF8B7CFF;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(BG); getWindow().setNavigationBarColor(BG);
        token=getSharedPreferences("via",MODE_PRIVATE).getString("token","");
        tts=new TextToSpeech(this,s->{if(s==TextToSpeech.SUCCESS)tts.setLanguage(Locale.getDefault());});
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(16),dp(12),dp(16),dp(12));root.setBackgroundColor(BG);
        LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);
        TextView logo=new TextView(this);logo.setText("V");logo.setTextColor(Color.WHITE);logo.setTextSize(22);logo.setTypeface(null,Typeface.BOLD);logo.setGravity(Gravity.CENTER);logo.setBackground(round(ACCENT,dp(14)));header.addView(logo,new LinearLayout.LayoutParams(dp(42),dp(42)));
        LinearLayout brandCol=new LinearLayout(this);brandCol.setOrientation(LinearLayout.VERTICAL);brandCol.setPadding(dp(11),0,0,0);
        TextView brand=new TextView(this);brand.setText("VIA AI");brand.setTextColor(Color.WHITE);brand.setTextSize(19);brand.setTypeface(null,Typeface.BOLD);brandCol.addView(brand);
        TextView tagline=new TextView(this);tagline.setText("Your Intelligent World");tagline.setTextColor(MUTED);tagline.setTextSize(11);brandCol.addView(tagline);header.addView(brandCol,new LinearLayout.LayoutParams(0,-2,1));
        Button account=smallButton("Account");account.setOnClickListener(v->showAccount());header.addView(account);root.addView(header);
        TextView status=new TextView(this);status.setText("●  AI assistant");status.setTextColor(0xFF7BD8A6);status.setTextSize(12);status.setPadding(dp(3),dp(13),0,dp(8));root.addView(status);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);messages=new LinearLayout(this);messages.setOrientation(LinearLayout.VERTICAL);messages.setPadding(0,dp(8),0,dp(10));scroll.addView(messages);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        TextView welcome=new TextView(this);welcome.setText("What can I help with?");welcome.setTextColor(Color.WHITE);welcome.setTextSize(25);welcome.setTypeface(null,Typeface.BOLD);welcome.setPadding(dp(4),dp(18),dp(4),dp(8));messages.addView(welcome);
        TextView hint=new TextView(this);hint.setText("Ask a question, share a photo, or upload a file for analysis.");hint.setTextColor(MUTED);hint.setTextSize(14);hint.setPadding(dp(4),0,dp(4),dp(14));messages.addView(hint);
        LinearLayout composerCard=new LinearLayout(this);composerCard.setOrientation(LinearLayout.VERTICAL);composerCard.setPadding(dp(12),dp(8),dp(12),dp(8));composerCard.setBackground(round(PANEL,dp(20)));
        attachmentLabel=new TextView(this);attachmentLabel.setTextColor(ACCENT);attachmentLabel.setTextSize(12);attachmentLabel.setVisibility(View.GONE);composerCard.addView(attachmentLabel);
        prompt=new EditText(this);prompt.setMinLines(1);prompt.setMaxLines(5);prompt.setTextSize(15);prompt.setHint("Message VIA AI");prompt.setHintTextColor(MUTED);prompt.setTextColor(Color.WHITE);prompt.setPadding(dp(4),dp(8),dp(4),dp(8));prompt.setBackgroundColor(Color.TRANSPARENT);composerCard.addView(prompt,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout controls=new LinearLayout(this);controls.setGravity(Gravity.CENTER_VERTICAL);
        Button attach=smallButton("+");attach.setTextSize(20);attach.setOnClickListener(v->pickFile());controls.addView(attach);
        Button voice=smallButton("Voice");voice.setOnClickListener(v->startVoice());controls.addView(voice);
        View spacer=new View(this);controls.addView(spacer,new LinearLayout.LayoutParams(0,1,1));
        Button send=smallButton("Send  ↑");send.setBackground(round(ACCENT,dp(18)));send.setOnClickListener(v->sendMessage());controls.addView(send);composerCard.addView(controls);root.addView(composerCard);
        TextView foot=new TextView(this);foot.setText("VIA AI can make mistakes. Check important information.");foot.setTextColor(0xFF697384);foot.setTextSize(10);foot.setGravity(Gravity.CENTER);foot.setPadding(0,dp(8),0,0);root.addView(foot);
        setContentView(root);
    }

    private GradientDrawable round(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(radius);return d;}
    private int dp(float v){return (int)(v*getResources().getDisplayMetrics().density+0.5f);}
    private Button smallButton(String text){Button b=new Button(this);b.setText(text);b.setAllCaps(false);b.setTextColor(Color.WHITE);b.setTextSize(12);b.setPadding(dp(10),0,dp(10),0);b.setMinHeight(dp(38));b.setBackground(round(0xFF252B38,dp(16)));return b;}
    private TextView addMessage(String who,String body,boolean user){
        TextView t=new TextView(this);t.setText(body);t.setTextColor(Color.WHITE);t.setTextSize(15);t.setLineSpacing(dp(2),1f);t.setPadding(dp(14),dp(12),dp(14),dp(12));t.setBackground(round(user?0xFF34304F:PANEL,dp(17)));
        LinearLayout wrap=new LinearLayout(this);wrap.setOrientation(LinearLayout.VERTICAL);wrap.setGravity(user?Gravity.RIGHT:Gravity.LEFT);
        TextView label=new TextView(this);label.setText(who);label.setTextColor(user?0xFFB9B0FF:MUTED);label.setTextSize(11);label.setPadding(dp(4),dp(7),dp(4),dp(4));wrap.addView(label);
        LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(user? -2: -1,-2);bp.width=user?Math.min(getResources().getDisplayMetrics().widthPixels-dp(90),dp(310)):-1;wrap.addView(t,bp);
        messages.addView(wrap);return t;
    }
    private void showAccount(){
        if(!token.isEmpty()){new android.app.AlertDialog.Builder(this).setTitle("VIA AI account").setMessage("You are signed in.").setPositiveButton("Sign out",(d,w)->{token="";getSharedPreferences("via",MODE_PRIVATE).edit().remove("token").apply();addMessage("Account","Signed out.",false);}).setNegativeButton("Close",null).show();return;}
        LinearLayout form=new LinearLayout(this);form.setOrientation(LinearLayout.VERTICAL);form.setPadding(dp(24),dp(8),dp(24),dp(4));
        EditText email=new EditText(this);email.setHint("Email address");email.setInputType( android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);form.addView(email);
        EditText pass=new EditText(this);pass.setHint("Password (10+ characters)");pass.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);form.addView(pass);
        new android.app.AlertDialog.Builder(this).setTitle("VIA AI account").setView(form).setPositiveButton("Sign in",(d,w)->authenticate(email.getText().toString(),pass.getText().toString(),false)).setNegativeButton("Create account",(d,w)->authenticate(email.getText().toString(),pass.getText().toString(),true)).setNeutralButton("Cancel",null).show();
    }
    private void authenticate(String email,String password,boolean register){
        new Thread(()->{String message;try{JSONObject body=new JSONObject().put("email",email).put("password",password);HttpURLConnection c=(HttpURLConnection)new URL(BuildConfig.API_BASE_URL+(register?"/api/auth/register":"/api/auth/login")).openConnection();c.setRequestMethod("POST");c.setConnectTimeout(15000);c.setReadTimeout(20000);c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json");try(OutputStream os=c.getOutputStream()){os.write(body.toString().getBytes(StandardCharsets.UTF_8));}int code=c.getResponseCode();InputStream in=code<400?c.getInputStream():c.getErrorStream();JSONObject result=new JSONObject(readAll(in));if(code>=400)throw new Exception(result.optString("error","Sign in failed"));token=result.getString("token");getSharedPreferences("via",MODE_PRIVATE).edit().putString("token",token).apply();message="Account connected.";c.disconnect();}catch(Exception e){message=e.getMessage()==null?"Account request failed":e.getMessage();}String m=message;runOnUiThread(()->addMessage("Account",m,false));}).start();
    }
    private String readAll(InputStream in)throws Exception{ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1)out.write(b,0,n);return out.toString("UTF-8");}
    private void pickFile(){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("*/*");i.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"image/jpeg","image/png","image/webp","video/mp4","application/pdf","text/plain","text/markdown","application/vnd.openxmlformats-officedocument.wordprocessingml.document","application/vnd.openxmlformats-officedocument.presentationml.presentation","application/vnd.openxmlformats-officedocument.spreadsheetml.sheet","text/csv"});startActivityForResult(i,PICK_FILE);}
    private String getName(Uri uri){String name="attachment";try(Cursor c=getContentResolver().query(uri,null,null,null,null)){if(c!=null&&c.moveToFirst()){int ix=c.getColumnIndex(OpenableColumns.DISPLAY_NAME);if(ix>=0)name=c.getString(ix);}}catch(Exception ignored){}return name;}
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(result!=RESULT_OK||data==null)return;if(request==PICK_FILE&&data.getData()!=null){selectedFile=data.getData();selectedName=getName(selectedFile);selectedMime=getContentResolver().getType(selectedFile);if(selectedMime==null)selectedMime="application/octet-stream";attachmentLabel.setText("Attached: "+selectedName+"   ×");attachmentLabel.setVisibility(View.VISIBLE);attachmentLabel.setOnClickListener(v->{selectedFile=null;selectedName="";attachmentLabel.setVisibility(View.GONE);});}else if(request==SPEECH){ArrayList<String> r=data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);if(r!=null&&!r.isEmpty()){prompt.setText(r.get(0));sendMessage();}}}
    private void sendMessage(){String text=prompt.getText().toString().trim();if(text.isEmpty()&&selectedFile==null)return;Uri file=selectedFile;String name=selectedName,mime=selectedMime;selectedFile=null;selectedName="";attachmentLabel.setVisibility(View.GONE);prompt.setText("");addMessage("You",(text.isEmpty()?"Please analyze this attachment.":text)+(file==null?"":"\n📎 "+name),true);TextView thinking=addMessage("VIA AI","Analyzing...",false);new Thread(()->{String answer;try{if(file!=null)answer=uploadForAnalysis(file,name,mime,text);else answer=chat(text);}catch(Exception e){answer="I couldn't complete that request. "+(e.getMessage()==null?"Please try again.":e.getMessage());}String a=answer;runOnUiThread(()->{thinking.setText(a);if(tts!=null)tts.speak(a,TextToSpeech.QUEUE_FLUSH,null,"via-answer");});}).start();}
    private String chat(String text)throws Exception{JSONObject body=new JSONObject().put("message",text);HttpURLConnection c=(HttpURLConnection)new URL(BuildConfig.API_BASE_URL+"/api/chat").openConnection();c.setRequestMethod("POST");c.setConnectTimeout(15000);c.setReadTimeout(90000);c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json");if(!token.isEmpty())c.setRequestProperty("Authorization","Bearer "+token);try(OutputStream os=c.getOutputStream()){os.write(body.toString().getBytes(StandardCharsets.UTF_8));}int code=c.getResponseCode();JSONObject r=new JSONObject(readAll(code<400?c.getInputStream():c.getErrorStream()));c.disconnect();if(code>=400)throw new Exception(r.optString("error","Server error"));return r.optString("answer","No response returned.");}
    private String uploadForAnalysis(Uri uri,String name,String mime,String promptText)throws Exception{
        String boundary="VIA"+UUID.randomUUID().toString().replace("-","");HttpURLConnection c=(HttpURLConnection)new URL(BuildConfig.API_BASE_URL+"/api/analyze").openConnection();c.setRequestMethod("POST");c.setConnectTimeout(30000);c.setReadTimeout(240000);c.setDoOutput(true);c.setChunkedStreamingMode(0);c.setRequestProperty("Content-Type","multipart/form-data; boundary="+boundary);if(!token.isEmpty())c.setRequestProperty("Authorization","Bearer "+token);
        try(DataOutputStream out=new DataOutputStream(c.getOutputStream())){
            writeField(out,boundary,"prompt",promptText);
            out.writeBytes("--"+boundary+"\r\nContent-Disposition: form-data; name=\"file\"; filename=\""+name.replace("\"","")+"\r\nContent-Type: "+mime+"\r\n\r\n");
            try(InputStream in=getContentResolver().openInputStream(uri)){if(in==null)throw new IOException("Could not read selected file");byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);}
            out.writeBytes("\r\n--"+boundary+"--\r\n");out.flush();
        }
        int code=c.getResponseCode();JSONObject r=new JSONObject(readAll(code<400?c.getInputStream():c.getErrorStream()));c.disconnect();if(code>=400)throw new Exception(r.optString("error","File analysis failed"));return r.optString("answer","No analysis returned.");
    }
    private void writeField(DataOutputStream out,String boundary,String key,String value)throws Exception{out.writeBytes("--"+boundary+"\r\nContent-Disposition: form-data; name=\""+key+"\"\r\n\r\n"+value+"\r\n");}
    private void startVoice(){if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},42);return;}if(!SpeechRecognizer.isRecognitionAvailable(this)){addMessage("Voice","Speech recognition is unavailable on this device.",false);return;}Intent i=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);i.putExtra(RecognizerIntent.EXTRA_PROMPT,"Speak to VIA AI");try{startActivityForResult(i,SPEECH);}catch(Exception e){addMessage("Voice","Could not start speech recognition.",false);}}
    @Override protected void onDestroy(){if(tts!=null){tts.stop();tts.shutdown();}super.onDestroy();}
}
