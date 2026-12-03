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
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.functions.FirebaseFunctions;
import com.google.android.gms.tasks.Task;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.HashMap;
import java.util.Map;
import java.util.Date;
import java.util.Locale;
import java.util.Calendar;
import java.util.TimeZone;
import java.text.SimpleDateFormat;

public class MainActivity extends Activity {
    private WebView web;
    private FirebaseAuth auth;
    private FirebaseFirestore db;
    private FirebaseFunctions cloud;
    private ListenerRegistration gameListener, queueListener, inviteListener;

    @Override public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        auth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();
        cloud = FirebaseFunctions.getInstance();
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
            initial.put("uid", user.getUid());
            initial.put("elo", 1000); initial.put("rank", "Piyon");
            initial.put("wins", 0); initial.put("losses", 0); initial.put("draws", 0);
            initial.put("totalGames", 0); initial.put("gold", 0);
            initial.put("dailyKey", periodKey(false)); initial.put("dailyPoints", 0); initial.put("weeklyKey", periodKey(true)); initial.put("weeklyPoints", 0); initial.put("allTimePoints", 0);
            initial.put("createdAt", com.google.firebase.firestore.FieldValue.serverTimestamp());
            initial.put("updatedAt", com.google.firebase.firestore.FieldValue.serverTimestamp());
            if (!doc.exists()) db.collection("users").document(user.getUid()).set(initial);
            js("onCloudProfileLoaded", name, avatar);
            JSONObject stats=new JSONObject(); try { stats.put("elo",doc.exists()&&doc.getLong("elo")!=null?doc.getLong("elo"):1000); stats.put("rank",doc.exists()&&doc.getString("rank")!=null?doc.getString("rank"):"Piyon"); stats.put("wins",doc.exists()&&doc.getLong("wins")!=null?doc.getLong("wins"):0); stats.put("losses",doc.exists()&&doc.getLong("losses")!=null?doc.getLong("losses"):0); stats.put("draws",doc.exists()&&doc.getLong("draws")!=null?doc.getLong("draws"):0); stats.put("totalGames",doc.exists()&&doc.getLong("totalGames")!=null?doc.getLong("totalGames"):0); stats.put("gold",doc.exists()&&doc.getLong("gold")!=null?doc.getLong("gold"):0); jsJson("onCloudStatsLoaded",stats.toString()); } catch(Exception ignored) {}
        }).addOnFailureListener(e -> js("onCloudProfileError", e.getLocalizedMessage()));
    }


    private void jsJson(String function, String json) {
        String call = "window." + function + " && window." + function + "(" + json + ");";
        runOnUiThread(() -> web.evaluateJavascript(call, null));
    }
    private void callCloud(String name, Map<String,Object> data, String callback) {
        cloud.getHttpsCallable(name).call(data).addOnSuccessListener(result -> {
            Object value = result.getData();
            jsJson(callback, value == null ? "{}" : org.json.JSONObject.wrap(value).toString());
        }).addOnFailureListener(e -> {
            JSONObject err = new JSONObject();
            try { err.put("error", e.getLocalizedMessage() == null ? "İşlem başarısız" : e.getLocalizedMessage()); } catch(Exception ignored) {}
            jsJson(callback, err.toString());
        });
    }
    private String safeJson(Object value) {
        try { return org.json.JSONObject.quote(value == null ? "" : String.valueOf(value)); }
        catch(Exception e) { return "\"\""; }
    }
    private void loadLeaderboard(String tab) {
        String field = "allTimePoints", key = null;
        if ("daily".equals(tab)) { field = "dailyPoints"; key = periodKey(false); }
        else if ("weekly".equals(tab)) { field = "weeklyPoints"; key = periodKey(true); }
        final String sortField = field;
        Query query = db.collection("users");
        if (key != null) query = query.whereEqualTo("daily".equals(tab) ? "dailyKey" : "weeklyKey", key);
        query = query.orderBy(sortField, Query.Direction.DESCENDING).limit(50);
        query.get().addOnSuccessListener(snapshot -> {
            JSONArray arr = new JSONArray();
            for (com.google.firebase.firestore.DocumentSnapshot d : snapshot.getDocuments()) {
                JSONObject o = new JSONObject();
                try {
                    o.put("uid", d.getId()); o.put("name", d.getString("displayName"));
                    o.put("avatar", d.getString("avatar")); o.put("elo", d.getLong("elo") == null ? 1000 : d.getLong("elo"));
                    o.put("rank", d.getString("rank")); o.put("points", d.getLong(sortField) == null ? 0 : d.getLong(sortField));
                    arr.put(o);
                } catch(Exception ignored) {}
            }
            jsJson("onLeaderboardLoaded", arr.toString());
        }).addOnFailureListener(e -> js("onCloudError", e.getLocalizedMessage()));
    }
    private String periodKey(boolean weekly) {
        TimeZone tz=TimeZone.getTimeZone("Europe/Istanbul");
        SimpleDateFormat fmt=new SimpleDateFormat("yyyy-MM-dd",Locale.US);fmt.setTimeZone(tz);
        Calendar cal=Calendar.getInstance(tz);if(weekly){int day=cal.get(Calendar.DAY_OF_WEEK);int back=(day+5)%7;cal.add(Calendar.DAY_OF_MONTH,-back);}
        return fmt.format(cal.getTime());
    }
    private void loadFriendRequests() {
        FirebaseUser user=auth.getCurrentUser(); if(user==null)return;
        db.collection("friendRequests").whereEqualTo("to",user.getUid()).whereEqualTo("status","pending").get()
          .addOnSuccessListener(s->{JSONArray a=new JSONArray();for(com.google.firebase.firestore.DocumentSnapshot d:s.getDocuments()){JSONObject o=new JSONObject();try{o.put("id",d.getId());o.put("from",d.getString("from"));a.put(o);}catch(Exception ignored){}}jsJson("onFriendRequestsLoaded",a.toString());});
    }
    private void loadFriends() {
        FirebaseUser user=auth.getCurrentUser(); if(user==null)return;
        db.collection("friends").whereEqualTo("userId",user.getUid()).get().addOnSuccessListener(s->{
            JSONArray a=new JSONArray(); for(com.google.firebase.firestore.DocumentSnapshot d:s.getDocuments()) {
                String friend=d.getString("friendId"); if(friend!=null) {
                    db.collection("users").document(friend).get().addOnSuccessListener(p->{JSONObject o=new JSONObject();try{o.put("uid",friend);o.put("name",p.getString("displayName"));o.put("avatar",p.getString("avatar"));o.put("elo",p.getLong("elo")==null?1000:p.getLong("elo"));jsJson("onFriendItem",o.toString());}catch(Exception ignored){}});
                }
            }
            js("onFriendsLoaded","true");
        });
    }

    private void searchPlayers(String term) {
        String q=term==null?"":term.trim(); if(q.length()<2){jsJson("onPlayerSearchLoaded","[]");return;}
        db.collection("users").orderBy("displayName").startAt(q).endAt(q+Character.toString((char)0xf8ff)).limit(20).get().addOnSuccessListener(s->{
            JSONArray a=new JSONArray();FirebaseUser me=auth.getCurrentUser();
            for(com.google.firebase.firestore.DocumentSnapshot d:s.getDocuments()){if(me!=null&&d.getId().equals(me.getUid()))continue;JSONObject o=new JSONObject();try{o.put("uid",d.getId());o.put("name",d.getString("displayName"));o.put("avatar",d.getString("avatar"));o.put("elo",d.getLong("elo")==null?1000:d.getLong("elo"));a.put(o);}catch(Exception ignored){}}
            jsJson("onPlayerSearchLoaded",a.toString());
        }).addOnFailureListener(e->js("onCloudError",e.getLocalizedMessage()));
    }
    private void loadGameInvites() {
        FirebaseUser u=auth.getCurrentUser();if(u==null)return;
        db.collection("gameInvites").whereEqualTo("to",u.getUid()).whereEqualTo("status","pending").get().addOnSuccessListener(s->{JSONArray a=new JSONArray();for(com.google.firebase.firestore.DocumentSnapshot d:s.getDocuments()){JSONObject o=new JSONObject();try{o.put("id",d.getId());o.put("from",d.getString("from"));o.put("timeControl",d.getLong("timeControl"));a.put(o);}catch(Exception ignored){}}jsJson("onGameInvitesLoaded",a.toString());});
    }
    private void watchQueue() {
        FirebaseUser user=auth.getCurrentUser(); if(user==null)return;
        if(queueListener!=null)queueListener.remove();
        queueListener=db.collection("matchmaking").document(user.getUid()).addSnapshotListener((doc,error)->{
            if(error!=null){js("onCloudError",error.getLocalizedMessage());return;}
            if(doc!=null&&doc.exists()&&"matched".equals(doc.getString("status"))){
                JSONObject o=new JSONObject();try{o.put("status","matched");o.put("gameId",doc.getString("gameId"));o.put("color","black");jsJson("onQueueResult",o.toString());}catch(Exception ignored){}
                queueListener.remove();queueListener=null;
            }
        });
    }
    private void watchInvite(String inviteId) {
        if(inviteListener!=null)inviteListener.remove();
        inviteListener=db.collection("gameInvites").document(inviteId).addSnapshotListener((doc,error)->{
            if(error!=null){js("onCloudError",error.getLocalizedMessage());return;}
            if(doc==null||!doc.exists())return;
            String status=doc.getString("status");
            if("accepted".equals(status)&&doc.getString("gameId")!=null){
                JSONObject o=new JSONObject();try{o.put("gameId",doc.getString("gameId"));o.put("color","white");jsJson("onOutgoingInviteAccepted",o.toString());}catch(Exception ignored){}
                inviteListener.remove();inviteListener=null;
            } else if("declined".equals(status)){js("onCloudError","Arkadaşın daveti kabul etmedi.");inviteListener.remove();inviteListener=null;}
        });
    }
    private void watchGame(String gameId) {
        if(gameListener!=null)gameListener.remove();
        gameListener=db.collection("games").document(gameId).addSnapshotListener((doc,error)->{
            if(error!=null){js("onCloudError",error.getLocalizedMessage());return;}
            if(doc==null||!doc.exists())return;
            JSONObject o=new JSONObject();
            try{o.put("id",doc.getId());o.put("fen",doc.getString("fen"));o.put("status",doc.getString("status"));o.put("turn",doc.getString("turn"));o.put("result",doc.getString("result"));o.put("moves",doc.get("moves"));o.put("players",doc.get("players"));o.put("timeControl",doc.getLong("timeControl"));jsJson("onGameUpdate",o.toString());}catch(Exception ignored){}
        });
    }

    private class AuthBridge {

        @JavascriptInterface public void loadLeaderboard(String tab) { MainActivity.this.loadLeaderboard(tab); }
        @JavascriptInterface public void loadFriends() { MainActivity.this.loadFriends(); }
        @JavascriptInterface public void searchPlayers(String q) { MainActivity.this.searchPlayers(q); }
        @JavascriptInterface public void loadGameInvites() { MainActivity.this.loadGameInvites(); }
        @JavascriptInterface public void loadFriendRequests() { MainActivity.this.loadFriendRequests(); }
        @JavascriptInterface public void watchGame(String gameId) { MainActivity.this.watchGame(gameId); }
        @JavascriptInterface public void watchInvite(String inviteId) { MainActivity.this.watchInvite(inviteId); }
        @JavascriptInterface public void watchQueue() { MainActivity.this.watchQueue(); }
        @JavascriptInterface public void joinQueue(String timeControl, String rated) {
            Map<String,Object> d=new HashMap<>(); d.put("timeControl",Integer.parseInt(timeControl)); d.put("rated",Boolean.parseBoolean(rated)); callCloud("joinQueue",d,"onQueueResult");
        }
        @JavascriptInterface public void leaveQueue() { callCloud("leaveQueue",new HashMap<>(),"onQueueResult"); }
        @JavascriptInterface public void submitMove(String gameId,String from,String to,String promotion) {
            Map<String,Object>d=new HashMap<>();d.put("gameId",gameId);d.put("from",from);d.put("to",to);d.put("promotion",promotion);callCloud("submitMove",d,"onMoveResult");
        }
        @JavascriptInterface public void sendFriendRequest(String targetUid) { Map<String,Object>d=new HashMap<>();d.put("targetUid",targetUid);callCloud("sendFriendRequest",d,"onFriendAction"); }
        @JavascriptInterface public void respondFriendRequest(String requestId,String accept) { Map<String,Object>d=new HashMap<>();d.put("requestId",requestId);d.put("accept",Boolean.parseBoolean(accept));callCloud("respondFriendRequest",d,"onFriendAction"); }
        @JavascriptInterface public void sendGameInvite(String targetUid,String timeControl) { Map<String,Object>d=new HashMap<>();d.put("targetUid",targetUid);d.put("timeControl",Integer.parseInt(timeControl));callCloud("sendGameInvite",d,"onInviteAction"); }
        @JavascriptInterface public void respondGameInvite(String inviteId,String accept) { Map<String,Object>d=new HashMap<>();d.put("inviteId",inviteId);d.put("accept",Boolean.parseBoolean(accept));callCloud("respondGameInvite",d,"onInviteAction"); }

        @JavascriptInterface public void deleteAccount() {
            FirebaseUser user=auth.getCurrentUser();
            if(user==null){js("onNativeAuthResult","false","Önce giriş yapın.","");return;}
            String uid=user.getUid();
            db.collection("users").document(uid).delete().addOnCompleteListener(cleanup ->
                user.delete().addOnCompleteListener(task -> {
                    if(task.isSuccessful()) js("onNativeAuthResult","true","Hesap silindi.","");
                    else js("onNativeAuthResult","false","Hesap silinemedi. Güvenlik nedeniyle yeniden giriş yapmanız gerekebilir.","");
                })
            );
        }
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
