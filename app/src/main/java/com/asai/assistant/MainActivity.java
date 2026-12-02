package com.asai.assistant;

import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.content.SharedPreferences;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.view.Gravity;
import android.view.inputmethod.InputMethodManager;
import android.content.Context;
import android.widget.*;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int SPEECH_REQUEST = 41;
    private LinearLayout messages;
    private EditText input, keyInput;
    private TextView status;
    private SharedPreferences prefs;
    private TextToSpeech tts;

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        prefs = getSharedPreferences("as_ai", MODE_PRIVATE);
        tts = new TextToSpeech(this, result -> { if (result == TextToSpeech.SUCCESS) tts.setLanguage(new Locale("ur", "PK")); });
        buildUi();
        addMessage("AS AI Assistant", "السلام علیکم! میں آپ کا AI اسسٹنٹ ہوں۔ اپنا سوال اردو یا English میں لکھیں۔", false);
    }

    private int dp(float v) { return (int)(v * getResources().getDisplayMetrics().density); }
    private TextView text(String s, int size) {
        TextView t = new TextView(this); t.setText(s); t.setTextSize(size);
        t.setTextColor(0xffeaf2ff); return t;
    }
    private void buildUi() {
        LinearLayout page = new LinearLayout(this); page.setOrientation(1);
        page.setBackgroundColor(0xff071426); page.setPadding(dp(14), dp(14), dp(14), dp(10));
        setContentView(page);
        TextView title = text("✦ AS AI Assistant", 23);
        title.setGravity(Gravity.CENTER_VERTICAL); title.setPadding(0, dp(8), 0, dp(8));
        page.addView(title, new LinearLayout.LayoutParams(-1, dp(52)));
        TextView subtitle = text("اردو • English • AI Chat", 13);
        subtitle.setTextColor(0xff83b9ed); page.addView(subtitle);
        LinearLayout keyRow = new LinearLayout(this); keyRow.setOrientation(1);
        keyRow.setPadding(dp(10), dp(8), dp(10), dp(8)); keyRow.setBackgroundColor(0xff10243d);
        keyInput = new EditText(this); keyInput.setSingleLine(true);
        keyInput.setTextColor(0xffffffff); keyInput.setHintTextColor(0xff9db2c9);
        keyInput.setHint("Gemini API key (اپنی key یہاں درج کریں)");
        keyInput.setText(prefs.getString("api_key", ""));
        keyRow.addView(keyInput, new LinearLayout.LayoutParams(-1, dp(48)));
        Button save = new Button(this); save.setText("Save API Key");
        save.setOnClickListener(v -> {
            prefs.edit().putString("api_key", keyInput.getText().toString().trim()).apply();
            toast("API key موبائل میں محفوظ ہوگئی");
        });
        keyRow.addView(save); page.addView(keyRow);
        ScrollView scroll = new ScrollView(this);
        messages = new LinearLayout(this); messages.setOrientation(1);
        messages.setPadding(0, dp(8), 0, dp(8)); scroll.addView(messages);
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        status = text("تیار", 12); status.setTextColor(0xff83b9ed); page.addView(status);
        LinearLayout controls = new LinearLayout(this); controls.setGravity(Gravity.CENTER_VERTICAL);
        input = new EditText(this); input.setSingleLine(false); input.setMinLines(1); input.setMaxLines(3);
        input.setTextColor(0xffffffff); input.setHintTextColor(0xff9db2c9);
        input.setHint("اپنا سوال لکھیں..."); input.setBackgroundColor(0xff142a44);
        controls.addView(input, new LinearLayout.LayoutParams(0, dp(54), 1));
        Button mic = new Button(this); mic.setText("🎙");
        mic.setOnClickListener(v -> startSpeech()); controls.addView(mic);
        Button send = new Button(this); send.setText("Send");
        send.setOnClickListener(v -> sendMessage()); controls.addView(send);
        page.addView(controls);
    }

    private void addMessage(String who, String body, boolean user) {
        TextView bubble = text(who + "\n" + body, 15);
        bubble.setPadding(dp(12), dp(10), dp(12), dp(10));
        bubble.setBackgroundColor(user ? 0xff164b72 : 0xff132b45);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(5), 0, dp(5)); messages.addView(bubble, lp);
    }
    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    private void sendMessage() {
        String prompt = input.getText().toString().trim();
        String key = keyInput.getText().toString().trim();
        if (prompt.isEmpty()) return;
        if (key.isEmpty()) { toast("پہلے Gemini API key درج کریں"); return; }
        input.setText(""); addMessage("آپ", prompt, true); status.setText("جواب تیار ہو رہا ہے...");
        ((InputMethodManager)getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(input.getWindowToken(), 0);
        new Thread(() -> {
            String answer = askGemini(key, prompt);
            runOnUiThread(() -> {
                status.setText("تیار"); addMessage("AS AI", answer, false);
                if (!answer.startsWith("Error:") && tts != null) tts.speak(answer, TextToSpeech.QUEUE_FLUSH, null, "as_ai_reply");
            });
        }).start();
    }

    private String askGemini(String key, String prompt) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent?key=" + key);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST"); conn.setConnectTimeout(20000); conn.setReadTimeout(40000);
            conn.setDoOutput(true); conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            JSONObject part = new JSONObject();
            part.put("text", "You are AS AI Assistant. Reply naturally in the same language as the user, especially Urdu when asked. Be helpful and concise. User: " + prompt);
            JSONArray parts = new JSONArray(); parts.put(part);
            JSONObject content = new JSONObject(); content.put("parts", parts);
            JSONArray contents = new JSONArray(); contents.put(content);
            JSONObject body = new JSONObject(); body.put("contents", contents);
            try (OutputStream os = conn.getOutputStream()) { os.write(body.toString().getBytes(StandardCharsets.UTF_8)); }
            int code = conn.getResponseCode();
            InputStream is = code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096]; int n;
            while ((n = is.read(buf)) != -1) out.write(buf, 0, n);
            JSONObject result = new JSONObject(out.toString("UTF-8"));
            if (code < 200 || code >= 300) {
                JSONObject err = result.optJSONObject("error");
                return "Error: " + (err == null ? "API request failed" : err.optString("message", "API request failed"));
            }
            return result.getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text");
        } catch (Exception e) { return "Error: " + e.getMessage(); }
        finally { if (conn != null) conn.disconnect(); }
    }

    private void startSpeech() {
        try {
            Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ur-PK");
            i.putExtra(RecognizerIntent.EXTRA_PROMPT, "بولیں...");
            startActivityForResult(i, SPEECH_REQUEST);
        } catch (Exception e) { toast("اس فون پر voice input دستیاب نہیں"); }
    }
    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == SPEECH_REQUEST && result == RESULT_OK && data != null) {
            ArrayList<String> results = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (results != null && !results.isEmpty()) input.setText(results.get(0));
        }
    }
    @Override protected void onDestroy() {
        if (tts != null) { tts.stop(); tts.shutdown(); }
        super.onDestroy();
    }
}