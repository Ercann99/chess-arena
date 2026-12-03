package com.chessarena.app;

import android.app.Activity;
import android.os.Bundle;
import android.webkit.WebChromeClient;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.JavascriptInterface;
import android.view.Window;
import android.graphics.Color;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import java.util.HashMap;
import java.util.Map;

public class MainActivity extends Activity {
    private WebView web;
    private FirebaseAuth auth;
    private FirebaseFirestore db;

    @Override public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        auth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();
        Window w = getWindow();
        w.setStatusBarColor(Color.rgb(6,19,38));
        w.setNavigationBarColor(Color.rgb(4,12,24));
        w.getDecorView().setSystemUiVisibility(0);
        web = new WebView(this);
        web.setBackgroundColor(Color.rgb(6,19,38));
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.addJavascriptInterface(new AuthBridge(), "ChessAuth");
        web.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                AuthBridge bridge = new AuthBridge();
                bridge.currentUser();
            }
        });
        web.setWebChromeClient(new WebChromeClient());
        setContentView(web);
        web.loadUrl("file:///android_asset/index.html");
    }

    private void js(String function, String... args) {
        StringBuilder call = new StringBuilder("window.").append(function).append(" && window.")
            .append(function).append("(");
        for (int i=0;i<args.length;i++) {
            if (i>0) call.append(",");
            if ("onNativeAuthResult".equals(function) && i == 0) call.append(args[i]);
            else call.append(org.json.JSONObject.quote(args[i] == null ? "" : args[i]));
        }
        call.append(");");
        runOnUiThread(() -> web.evaluateJavascript(call.toString(), null));
    }

    private void sendAuthResult(boolean ok, String message, FirebaseUser user) {
        js("onNativeAuthResult", ok ? "true" : "false", message, user == null ? "" : user.getEmail());
        if (ok && user != null) loadCloudProfile(user);
    }

    private void loadCloudProfile(FirebaseUser user) {
        db.collection("users").document(user.getUid()).get().addOnSuccessListener(doc -> {
            String name = doc.exists() ? doc.getString("displayName") : null;
            String avatar = doc.exists() ? doc.getString("avatar") : null;
            if (name == null || name.trim().isEmpty()) name = "Satranç Oyuncusu";
            if (avatar == null || avatar.isEmpty()) avatar = "♞";
            Map<String,Object> initial = new HashMap<>();
            initial.put("displayName", name);
            initial.put("avatar", avatar);
            initial.put("email", user.getEmail());
            initial.put("updatedAt", com.google.firebase.firestore.FieldValue.serverTimestamp());
            if (!doc.exists()) db.collection("users").document(user.getUid()).set(initial);
            js("onCloudProfileLoaded", name, avatar);
        }).addOnFailureListener(e -> js("onCloudProfileError", e.getLocalizedMessage()));
    }

    private class AuthBridge {
        @JavascriptInterface public void signIn(String email, String password) {
            auth.signInWithEmailAndPassword(email.trim(), password).addOnCompleteListener(task -> {
                if (task.isSuccessful()) sendAuthResult(true, "Giriş başarılı.", auth.getCurrentUser());
                else sendAuthResult(false, "Giriş başarısız: " + error(task.getException()), null);
            });
        }
        @JavascriptInterface public void signUp(String email, String password) {
            auth.createUserWithEmailAndPassword(email.trim(), password).addOnCompleteListener(task -> {
                if (task.isSuccessful()) sendAuthResult(true, "Hesabınız oluşturuldu.", auth.getCurrentUser());
                else sendAuthResult(false, "Kayıt başarısız: " + error(task.getException()), null);
            });
        }
        @JavascriptInterface public void resetPassword(String email) {
            auth.sendPasswordResetEmail(email.trim()).addOnCompleteListener(task -> {
                if (task.isSuccessful()) js("onNativeAuthResult", "true", "Şifre sıfırlama bağlantısı e-posta adresinize gönderildi.", "");
                else js("onNativeAuthResult", "false", "İşlem başarısız: " + error(task.getException()), "");
            });
        }
        @JavascriptInterface public void signOut() {
            auth.signOut();
            js("onNativeAuthResult", "true", "Oturum kapatıldı.", "");
        }
        @JavascriptInterface public void currentUser() {
            FirebaseUser user = auth.getCurrentUser();
            sendAuthResult(user != null, user == null ? "Oturum açılmadı." : "Oturum açık.", user);
        }
        @JavascriptInterface public void saveProfile(String name, String avatar) {
            FirebaseUser user = auth.getCurrentUser();
            if (user == null) { js("onCloudProfileError", "Profilinizi buluta kaydetmek için giriş yapın."); return; }
            Map<String,Object> data = new HashMap<>();
            data.put("displayName", name);
            data.put("avatar", avatar);
            data.put("email", user.getEmail());
            data.put("updatedAt", com.google.firebase.firestore.FieldValue.serverTimestamp());
            db.collection("users").document(user.getUid()).set(data, com.google.firebase.firestore.SetOptions.merge())
                .addOnSuccessListener(v -> js("onCloudProfileSaved", "Profil buluta kaydedildi."))
                .addOnFailureListener(e -> js("onCloudProfileError", error(e)));
        }
    }

    private String error(Exception e) {
        return e == null || e.getLocalizedMessage() == null ? "Lütfen bilgilerinizi kontrol edin." : e.getLocalizedMessage();
    }

    @Override public void onBackPressed() { super.onBackPressed(); }
}
