package com.chessarena.app;

import android.app.Activity;
import android.os.Bundle;
import android.webkit.WebChromeClient;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.JavascriptInterface;
import android.view.Window;
import android.view.WindowManager;
import android.graphics.Color;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

public class MainActivity extends Activity {
    private WebView web;
    private FirebaseAuth auth;

    @Override public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        auth = FirebaseAuth.getInstance();
        Window w = getWindow();
        w.setStatusBarColor(Color.rgb(6,19,38));
        w.setNavigationBarColor(Color.rgb(4,12,24));
        w.getDecorView().setSystemUiVisibility(0);
        web = new WebView(this);
        web.setBackgroundColor(Color.rgb(6,19,38));
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.addJavascriptInterface(new AuthBridge(), "ChessAuth");
        web.setWebViewClient(new WebViewClient());
        web.setWebChromeClient(new WebChromeClient());
        setContentView(web);
        web.loadUrl("file:///android_asset/index.html");
    }

    private void sendAuthResult(boolean ok, String message, FirebaseUser user) {
        String email = user == null ? "" : user.getEmail();
        String script = "window.onNativeAuthResult && window.onNativeAuthResult("
            + ok + "," + org.json.JSONObject.quote(message) + ","
            + org.json.JSONObject.quote(email) + ");";
        runOnUiThread(() -> web.evaluateJavascript(script, null));
    }

    private class AuthBridge {
        @JavascriptInterface public void signIn(String email, String password) {
            auth.signInWithEmailAndPassword(email.trim(), password)
                .addOnCompleteListener(task -> {
                    if (task.isSuccessful()) sendAuthResult(true, "Giriş başarılı.", auth.getCurrentUser());
                    else sendAuthResult(false, "Giriş başarısız: " + (task.getException()==null ? "Bilgileri kontrol edin." : task.getException().getLocalizedMessage()), null);
                });
        }
        @JavascriptInterface public void signUp(String email, String password) {
            auth.createUserWithEmailAndPassword(email.trim(), password)
                .addOnCompleteListener(task -> {
                    if (task.isSuccessful()) sendAuthResult(true, "Hesabınız oluşturuldu.", auth.getCurrentUser());
                    else sendAuthResult(false, "Kayıt başarısız: " + (task.getException()==null ? "Bilgileri kontrol edin." : task.getException().getLocalizedMessage()), null);
                });
        }
        @JavascriptInterface public void resetPassword(String email) {
            auth.sendPasswordResetEmail(email.trim()).addOnCompleteListener(task -> {
                if (task.isSuccessful()) sendAuthResult(true, "Şifre sıfırlama bağlantısı e-posta adresinize gönderildi.", null);
                else sendAuthResult(false, "İşlem başarısız: " + (task.getException()==null ? "E-posta adresini kontrol edin." : task.getException().getLocalizedMessage()), null);
            });
        }
        @JavascriptInterface public void signOut() {
            auth.signOut();
            sendAuthResult(true, "Oturum kapatıldı.", null);
        }
        @JavascriptInterface public void currentUser() {
            FirebaseUser user = auth.getCurrentUser();
            sendAuthResult(user != null, user == null ? "Oturum açılmadı." : "Oturum açık.", user);
        }
    }

    @Override public void onBackPressed() { super.onBackPressed(); }
}
