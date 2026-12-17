package com.muse.orbitagen;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaPlayer;
import android.media.MediaRecorder;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public class MainActivity extends Activity {
    static final int BG = 0xFF07131A, CARD = 0xFF0D222B, CARD2 = 0xFF12303A;
    static final int TEAL = 0xFF14E0C8, TEAL_D = 0xFF0B3B3A, TXT = 0xFFF2FBF9, MUT = 0xFF9DB8B4;
    static final int[] GRADS = {0xFF0EA5A4, 0xFF7C3AED, 0xFFDB2777, 0xFFF59E0B, 0xFF2563EB, 0xFF059669, 0xFFDC2626, 0xFF0891B2};

    SharedPreferences sp;
    JSONArray agents, messages, tasks;
    String tab = "Deck";
    String chatRoom = null; // "group" or agent id
    FrameLayout root;
    LinearLayout content;
    TextToSpeech tts;
    boolean ttsReady = false;
    MediaRecorder recorder;
    File recFile;
    long recStart;
    MediaPlayer player;
    final Handler ui = new Handler(Looper.getMainLooper());

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        sp = getSharedPreferences("orbit", MODE_PRIVATE);
        load();
        tts = new TextToSpeech(this, s -> { ttsReady = s == TextToSpeech.SUCCESS; if (ttsReady) tts.setLanguage(new Locale("id", "ID")); });
        root = new FrameLayout(this);
        root.setBackgroundColor(BG);
        setContentView(root);
        showMain();
    }

    @Override protected void onDestroy() {
        if (tts != null) tts.shutdown();
        stopPlayer();
        super.onDestroy();
    }

    // ---------- data ----------
    void load() {
        try {
            agents = new JSONArray(sp.getString("agents", "[]"));
            messages = new JSONArray(sp.getString("messages", "[]"));
            tasks = new JSONArray(sp.getString("tasks", "[]"));
        } catch (Exception e) { agents = new JSONArray(); messages = new JSONArray(); tasks = new JSONArray(); }
        if (agents.length() == 0) {
            addAgentRaw("Naura", "Automation", "Otomasi", "Kamu Naura, agen otomasi yang ringkas dan sigap. Bantu membuat langkah otomatis, checklist, dan pengingat.");
            addAgentRaw("Alina", "Asisten Pribadi", "Automation", "Kamu Alina, asisten pribadi yang hangat dan rapi. Bantu mengatur jadwal, catatan, dan rencana harian.");
            addAgentRaw("Ishani", "Testing", "QA", "Kamu Ishani, agen testing yang teliti. Cari bug, buat kasus uji, dan laporkan hasil dengan jelas.");
            addAgentRaw("Ayana", "AI", "Riset", "Kamu Ayana, agen riset AI. Jelaskan topik rumit dengan sederhana dan beri kesimpulan.");
            addAgentRaw("Lynora", "Writing", "Penulis & Language", "Kamu Lynora, penulis dan penerjemah. Bantu caption, naskah, dan terjemahan yang natural.");
            addAgentRaw("Aura-X1", "AI", "Video Prompt", "Kamu Aura-X1, spesialis prompt video. Buat prompt siap salin yang detail dan sinematik.");
            addAgentRaw("Evelisse", "Kreator", "Konten", "Kamu Evelisse, agen kreator konten. Beri ide konten, hook, dan strategi posting.");
            save();
        }
    }
    void addAgentRaw(String n, String r, String s, String p) {
        try {
            JSONObject a = new JSONObject();
            a.put("id", UUID.randomUUID().toString()); a.put("name", n); a.put("role", r);
            a.put("skill", s); a.put("persona", p); a.put("active", true); a.put("level", 1);
            agents.put(a);
        } catch (Exception ignored) {}
    }
    void save() {
        sp.edit().putString("agents", agents.toString())
            .putString("messages", messages.toString())
            .putString("tasks", tasks.toString()).apply();
    }
    JSONObject agentById(String id) {
        for (int i = 0; i < agents.length(); i++) {
            JSONObject a = agents.optJSONObject(i);
            if (a != null && id.equals(a.optString("id"))) return a;
        }
        return null;
    }
    String ownerName() { return sp.getString("owner", "Yuzan Muzan"); }
    String ownerUser() { return sp.getString("ownerUser", "@yuzan"); }
    int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    // ---------- ui helpers ----------
    GradientDrawable bg(int color, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color); g.setCornerRadius(dp(radius));
        return g;
    }
    GradientDrawable bgStroke(int color, int radius, int stroke) {
        GradientDrawable g = bg(color, radius);
        g.setStroke(dp(1), stroke);
        return g;
    }
    TextView tv(String s, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(size); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }
    LinearLayout col() { LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); return l; }
    LinearLayout row() { LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.HORIZONTAL); l.setGravity(Gravity.CENTER_VERTICAL); return l; }
    LinearLayout.LayoutParams lp(int w, int h) { return new LinearLayout.LayoutParams(w, h); }
    LinearLayout.LayoutParams lpM(int w, int h, int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(dp(l), dp(t), dp(r), dp(b)); return p;
    }
    Button btn(String s, boolean primary) {
        Button b = new Button(this);
        b.setText(s); b.setAllCaps(false); b.setTextSize(14);
        b.setTextColor(primary ? 0xFF04211D : TEAL);
        b.setBackground(primary ? bg(TEAL, 16) : bgStroke(TEAL_D, 16, TEAL));
        b.setPadding(dp(14), dp(8), dp(14), dp(8));
        return b;
    }
    EditText input(String hint, String value, boolean multi) {
        EditText e = new EditText(this);
        e.setHint(hint); e.setText(value == null ? "" : value);
        e.setHintTextColor(MUT); e.setTextColor(TXT); e.setTextSize(15);
        e.setBackground(bgStroke(CARD2, 14, 0xFF1E4A52));
        e.setPadding(dp(14), dp(12), dp(14), dp(12));
        if (multi) { e.setMinLines(3); e.setGravity(Gravity.TOP); }
        return e;
    }
    View avatar(String name, int size) {
        TextView t = tv(name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase(Locale.ROOT), size / 2, Color.WHITE, true);
        t.setGravity(Gravity.CENTER);
        int c = GRADS[Math.abs(name.hashCode()) % GRADS.length];
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{c, TEAL_D});
        g.setCornerRadius(dp(size / 2));
        t.setBackground(g);
        t.setLayoutParams(lp(dp(size), dp(size)));
        return t;
    }
    LinearLayout card() {
        LinearLayout c = col();
        c.setBackground(bgStroke(CARD, 20, 0xFF17424B));
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        return c;
    }
    void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    // ---------- main shell ----------
    void showMain() {
        chatRoom = null;
        root.removeAllViews();
        LinearLayout shell = col();
        ScrollView sv = new ScrollView(this);
        content = col();
        content.setPadding(dp(16), dp(14), dp(16), dp(16));
        sv.addView(content);
        shell.addView(sv, lp(ViewGroup.LayoutParams.MATCH_PARENT, 0));
        ((LinearLayout.LayoutParams) sv.getLayoutParams()).weight = 1;
        shell.addView(bottomNav());
        root.addView(shell, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        renderTab();
    }
    View bottomNav() {
        LinearLayout nav = row();
        nav.setBackground(bgStroke(0xFF0A1E26, 24, 0xFF17424B));
        nav.setPadding(dp(8), dp(8), dp(8), dp(8));
        String[] tabs = {"Deck", "Skill", "Top Up", "Shop", "Profile"};
        String[] icons = {"◉", "★", "＋", "▣", "◐"};
        for (int i = 0; i < tabs.length; i++) {
            final String t = tabs[i];
            TextView v = tv(icons[i] + "\n" + t, 12, t.equals(tab) ? 0xFF04211D : MUT, t.equals(tab));
            v.setGravity(Gravity.CENTER);
            v.setPadding(dp(4), dp(8), dp(4), dp(8));
            if (t.equals(tab)) v.setBackground(bg(TEAL, 18));
            v.setOnClickListener(x -> { tab = t; showMain(); });
            LinearLayout.LayoutParams p = lp(0, ViewGroup.LayoutParams.WRAP_CONTENT);
            p.weight = 1;
            nav.addView(v, p);
        }
        LinearLayout wrap = col();
        wrap.setPadding(dp(12), dp(4), dp(12), dp(12));
        wrap.addView(nav);
        return wrap;
    }
    void renderTab() {
        content.removeAllViews();
        switch (tab) {
            case "Skill": renderSkill(); break;
            case "Top Up": renderTopUp(); break;
            case "Shop": renderShop(); break;
            case "Profile": renderProfile(); break;
            default: renderDeck();
        }
    }

    int activeAgents() { int n = 0; for (int i = 0; i < agents.length(); i++) if (agents.optJSONObject(i).optBoolean("active", true)) n++; return n; }
    int doneTasks() { int n = 0; for (int i = 0; i < tasks.length(); i++) if (tasks.optJSONObject(i).optBoolean("done")) n++; return n; }

    void renderDeck() {
        LinearLayout head = card();
        LinearLayout hr = row();
        hr.addView(avatar(ownerName(), 56));
        LinearLayout hi = col(); hi.setPadding(dp(12), 0, 0, 0);
        hi.addView(tv(ownerName(), 22, TXT, true));
        hi.addView(tv(ownerUser() + "  ·  👑 Owner", 13, MUT, false));
        hr.addView(hi, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT));
        ((LinearLayout.LayoutParams) hi.getLayoutParams()).weight = 1;
        Button plus = btn("+ Agen", true);
        plus.setOnClickListener(v -> agentDialog(null));
        hr.addView(plus);
        head.addView(hr);
        Button invite = btn("Invite an agent — tambah agen baru, satu ketuk", false);
        invite.setOnClickListener(v -> agentDialog(null));
        head.addView(invite, lpM(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 12, 0, 0));
        content.addView(head);

        LinearLayout stats = row();
        stats.addView(statBox(String.valueOf(activeAgents()), "AGEN AKTIF"), statLp());
        stats.addView(statBox("1", "MANUSIA AKTIF"), statLp());
        stats.addView(statBox(String.valueOf(agents.length()), "TOTAL AGEN"), statLp());
        stats.addView(statBox(String.valueOf(messages.length()), "PESAN"), statLp());
        content.addView(stats, lpM(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 12, 0, 0));

        LinearLayout menu1 = row();
        menu1.addView(menuBtn("🏆 Leaderboard", v -> leaderboard()), statLp());
        menu1.addView(menuBtn("☑ Tasks (" + doneTasks() + "/" + tasks.length() + ")", v -> renderTasks()), statLp());
        menu1.addView(menuBtn("📊 Statistics", v -> statistics()), statLp());
        content.addView(menu1, lpM(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 10, 0, 0));
        LinearLayout menu2 = row();
        menu2.addView(menuBtn("🎛 Control Center", v -> settingsDialog()), statLp());
        menu2.addView(menuBtn("💼 Work", v -> renderTasks()), statLp());
        content.addView(menu2, lpM(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 10, 0, 0));

        // target
        LinearLayout target = card();
        String tName = sp.getString("targetName", "Kejar 10 juta sebulan");
        int tPct = sp.getInt("targetPct", 60);
        LinearLayout tr = row();
        TextView tt = tv("◎  " + tName, 16, TXT, true);
        tr.addView(tt, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT));
        ((LinearLayout.LayoutParams) tt.getLayoutParams()).weight = 1;
        tr.addView(tv(tPct + "%", 16, TEAL, true));
        target.addView(tr);
        ProgressBar pb = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        pb.setMax(100); pb.setProgress(tPct);
        pb.getProgressDrawable().setColorFilter(TEAL, android.graphics.PorterDuff.Mode.SRC_IN);
        target.addView(pb, lpM(ViewGroup.LayoutParams.MATCH_PARENT, dp(10), 0, 10, 0, 0));
        target.setOnClickListener(v -> targetDialog());
        content.addView(target, lpM(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 12, 0, 0));

        content.addView(tv("AGENTS IN ORBIT", 13, MUT, true), lpM(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 2, 18, 0, 8));
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout orbit = row();
        for (int i = 0; i < agents.length(); i++) {
            JSONObject a = agents.optJSONObject(i);
            LinearLayout c = card();
            c.setGravity(Gravity.CENTER_HORIZONTAL);
            c.addView(tv("Lv " + a.optInt("level", 1), 11, MUT, false));
            View av = avatar(a.optString("name"), 64);
            c.addView(av, lpM(dp(64), dp(64), 0, 6, 0, 6));
            c.addView(tv((a.optBoolean("active", true) ? "● " : "○ ") + a.optString("name"), 15, TXT, true));
            c.addView(tv(a.optString("role"), 12, MUT, false));
            final String id = a.optString("id");
            c.setOnClickListener(v -> openChat(id));
            c.setOnLongClickListener(v -> { agentDialog(agentById(id)); return true; });
            orbit.addView(c, lpM(dp(128), ViewGroup.LayoutParams.WRAP_CONTENT, 0, 0, 10, 0));
        }
        hs.addView(orbit);
        content.addView(hs);

        content.addView(tv("ROOMS & PRIVATE MESSAGE", 13, MUT, true), lpM(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 2, 18, 0, 8));
        LinearLayout group = card();
        group.addView(tv("EVERYONE JOINED", 11, TEAL, true));
        group.addView(tv("All Agents", 20, TXT, true));
        group.addView(tv(lastMessageText("group"), 14, MUT, false));
        group.addView(tv((agents.length() + 1) + " members · ketuk untuk masuk grup", 12, MUT, false));
        group.setOnClickListener(v -> openChat("group"));
        content.addView(group);
        for (int i = 0; i < agents.length(); i++) {
            JSONObject a = agents.optJSONObject(i);
            LinearLayout c = card();
            LinearLayout r = row();
            r.addView(avatar(a.optString("name"), 44));
            LinearLayout info = col(); info.setPadding(dp(12), 0, 0, 0);
            info.addView(tv(a.optString("name") + "  ·  " + a.optString("role"), 16, TXT, true));
            info.addView(tv(lastMessageText(a.optString("id")), 13, MUT, false));
            r.addView(info);
            c.addView(r);
            final String id = a.optString("id");
            c.setOnClickListener(v -> openChat(id));
            content.addView(c, lpM(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 10, 0, 0));
        }
        if (sp.getString("apiKey", "").isEmpty()) {
            LinearLayout warn = card();
            warn.addView(tv("⚠ Gemini API key belum diisi", 16, 0xFFFBBF24, true));
            warn.addView(tv("Agen baru bisa membalas sungguhan setelah API key gratis dimasukkan di Control Center. Ambil key gratis di Google AI Studio (aistudio.google.com/apikey), lalu tempel di sini. Key hanya tersimpan di HP ini.", 14, MUT, false));
            Button b = btn("Isi API Key", true);
            b.setOnClickListener(v -> settingsDialog());
            warn.addView(b, lpM(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 10, 0, 0));
            content.addView(warn, lpM(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 14, 0, 0));
        }
    }
    LinearLayout.LayoutParams statLp() {
        LinearLayout.LayoutParams p = lp(0, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.weight = 1; p.setMargins(dp(3), 0, dp(3), 0); return p;
    }
    View statBox(String num, String label) {
        LinearLayout c = card(); c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(dp(6), dp(12), dp(6), dp(12));
        c.addView(tv(num, 20, TEAL, true));
        TextView l = tv(label, 10, MUT, true); l.setGravity(Gravity.CENTER);
        c.addView(l);
        return c;
    }
    Button menuBtn(String s, View.OnClickListener l) {
        Button b = btn(s, false); b.setOnClickListener(l); return b;
    }
    String lastMessageText(String room) {
        for (int i = messages.length() - 1; i >= 0; i--) {
            JSONObject m = messages.optJSONObject(i);
            if (room.equals(m.optString("room"))) {
                String t = m.optString("type").equals("audio") ? "🎤 voice note" : m.optString("text");
                return m.optString("sender") + ": " + (t.length() > 60 ? t.substring(0, 60) + "…" : t);
            }
        }
        return "Belum ada pesan";
    }

    void renderSkill() {
        content.addView(tv("Skill Agen", 24, TXT, true));
        content.addView(tv("Kemampuan tiap agen. Ketuk agen untuk mengubah peran, skill, dan kepribadiannya.", 14, MUT, false));
        for (int i = 0; i < agents.length(); i++) {
            JSONObject a = agents.optJSONObject(i);
            LinearLayout c = card();
            LinearLayout r = row();
            r.addView(avatar(a.optString("name"), 48));
            LinearLayout info = col(); info.setPadding(dp(12), 0, 0, 0);
            info.addView(tv(a.optString("name") + "  ·  Lv " + a.optInt("level", 1), 17, TXT, true));
            info.addView(tv("⚙ " + a.optString("role") + "   ·   ★ " + a.optString("skill"), 13, TEAL, false));
            info.addView(tv(a.optString("persona"), 13, MUT, false));
            r.addView(info);
            c.addView(r);
            final String id = a.optString("id");
            c.setOnClickListener(v -> agentDialog(agentById(id)));
            content.addView(c, lpM(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 12, 0, 0));
        }
        Button add = btn("+ Tambah Agen", true);
        add.setOnClickListener(v -> agentDialog(null));
        content.addView(add, lpM(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 14, 0, 0));
    }

    void renderTopUp() {
        content.addView(tv("Top Up", 24, TXT, true));
        LinearLayout c = card();
        c.addView(tv("Gratis personal — tidak ada pembayaran", 18, TEAL, true));
        c.addView(tv("Orbit Agen versi ini gratis untuk pemakaian pribadi. Tidak ada saldo, tidak ada top up, dan tidak ada pembayaran asli di dalam aplikasi.\n\nBiaya pemakaian AI mengikuti kuota Gemini API key gratis milikmu sendiri dari Google AI Studio.", 15, MUT, false));
        content.addView(c, lpM(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 14, 0, 0));
        Button b = btn("Pengaturan API Key", true);
        b.setOnClickListener(v -> settingsDialog());
        content.addView(b, lpM(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 12, 0, 0));
    }
    void renderShop() {
        content.addView(tv("Shop", 24, TXT, true));
        String[][] items = {
            {"Template Agen Video Prompt", "Persona siap pakai untuk prompt Seedance/Flow"},
            {"Template Agen Penulis Caption", "Caption Facebook + terjemahan natural"},
            {"Template Agen Testing", "Checklist uji aplikasi dan laporan bug"},
            {"Template Agen Riset Harga", "Bandingkan harga dan beri rekomendasi"}
        };
        for (String[] it : items) {
            LinearLayout c = card();
            c.addView(tv(it[0], 17, TXT, true));
            c.addView(tv(it[1], 14, MUT, false));
            Button b = btn("Tambah Gratis", true);
            b.setOnClickListener(v -> {
                addAgentRaw(it[0].replace("Template Agen ", ""), it[0].replace("Template ", ""), "Template",
                    "Kamu agen " + it[0] + ". " + it[1] + ". Jawab dalam Bahasa Indonesia, ringkas dan siap pakai.");
                save(); toast("Agen ditambahkan gratis"); tab = "Deck"; showMain();
            });
            c.addView(b, lpM(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 10, 0, 0));
            content.addView(c, lpM(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 12, 0, 0));
        }
        content.addView(tv("Semua template gratis personal, tanpa pembayaran asli.", 13, MUT, false),
            lpM(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 2, 12, 0, 0));
    }
    void renderProfile() {
        content.addView(tv("Profile", 24, TXT, true));
        LinearLayout c = card();
        LinearLayout r = row();
        r.addView(avatar(ownerName(), 64));
        LinearLayout info = col(); info.setPadding(dp(12), 0, 0, 0);
        info.addView(tv(ownerName(), 20, TXT, true));
        info.addView(tv(ownerUser() + " · 👑 Owner", 14, MUT, false));
        info.addView(tv(agents.length() + " agen · " + messages.length() + " pesan · " + doneTasks() + "/" + tasks.length() + " task selesai", 13, TEAL, false));
        r.addView(info);
        c.addView(r);
        content.addView(c, lpM(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 14, 0, 0));
        Button edit = btn("Ubah Profil Pemilik", true);
        edit.setOnClickListener(v -> profileDialog());
        content.addView(edit, lpM(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 12, 0, 0));
        Button set = btn("Control Center / API Key", false);
        set.setOnClickListener(v -> settingsDialog());
        content.addView(set, lpM(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 10, 0, 0));
        Button target = btn("Ubah Target", false);
        target.setOnClickListener(v -> targetDialog());
        content.addView(target, lpM(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 10, 0, 0));
    }

    // ---------- dialogs ----------
    void agentDialog(JSONObject existing) {
        LinearLayout form = col(); form.setPadding(dp(20), dp(10), dp(20), dp(10));
        EditText name = input("Nama agen", existing == null ? "" : existing.optString("name"), false);
        EditText role = input("Peran (mis. Automation)", existing == null ? "" : existing.optString("role"), false);
        EditText skill = input("Skill (mis. Otomasi)", existing == null ? "" : existing.optString("skill"), false);
        EditText persona = input("Kepribadian / instruksi agen", existing == null ? "" : existing.optString("persona"), true);
        CheckBox active = new CheckBox(this);
        active.setText("Agen aktif di grup"); active.setTextColor(TXT);
        active.setChecked(existing == null || existing.optBoolean("active", true));
        form.addView(name); form.addView(role, lpM(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 8, 0, 0));
        form.addView(skill, lpM(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 8, 0, 0));
        form.addView(persona, lpM(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 8, 0, 0));
        form.addView(active);
        AlertDialog.Builder bd = new AlertDialog.Builder(this)
            .setTitle(existing == null ? "Tambah Agen" : "Edit Agen")
            .setView(form)
            .setPositiveButton("Simpan", (d, w) -> {
                String n = name.getText().toString().trim();
                if (n.isEmpty()) { toast("Nama agen wajib diisi"); return; }
                try {
                    JSONObject a = existing == null ? new JSONObject() : existing;
                    if (existing == null) { a.put("id", UUID.randomUUID().toString()); a.put("level", 1); agents.put(a); }
                    a.put("name", n);
                    a.put("role", role.getText().toString().trim().isEmpty() ? "AI" : role.getText().toString().trim());
                    a.put("skill", skill.getText().toString().trim());
                    a.put("persona", persona.getText().toString().trim());
                    a.put("active", active.isChecked());
                    save(); toast("Agen tersimpan"); showMain();
                } catch (Exception e) { toast("Gagal menyimpan"); }
            })
            .setNegativeButton("Batal", null);
        if (existing != null) bd.setNeutralButton("Hapus Agen", (d, w) -> {
            JSONArray na = new JSONArray();
            for (int i = 0; i < agents.length(); i++) {
                JSONObject a = agents.optJSONObject(i);
                if (!existing.optString("id").equals(a.optString("id"))) na.put(a);
            }
            agents = na; save(); toast("Agen dihapus"); showMain();
        });
        bd.show();
    }
    void profileDialog() {
        LinearLayout form = col(); form.setPadding(dp(20), dp(10), dp(20), dp(10));
        EditText name = input("Nama pemilik", ownerName(), false);
        EditText user = input("Username (@...)", ownerUser(), false);
        form.addView(name); form.addView(user, lpM(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 8, 0, 0));
        new AlertDialog.Builder(this).setTitle("Profil Pemilik").setView(form)
            .setPositiveButton("Simpan", (d, w) -> {
                sp.edit().putString("owner", name.getText().toString().trim())
                    .putString("ownerUser", user.getText().toString().trim()).apply();
                showMain();
            }).setNegativeButton("Batal", null).show();
    }
    void targetDialog() {
        LinearLayout form = col(); form.setPadding(dp(20), dp(10), dp(20), dp(10));
        EditText name = input("Nama target", sp.getString("targetName", "Kejar 10 juta sebulan"), false);
        TextView pctLabel = tv("Progress: " + sp.getInt("targetPct", 60) + "%", 15, TXT, true);
        SeekBar seek = new SeekBar(this);
        seek.setMax(100); seek.setProgress(sp.getInt("targetPct", 60));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean u) { pctLabel.setText("Progress: " + p + "%"); }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
        });
        form.addView(name);
        form.addView(pctLabel, lpM(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 12, 0, 0));
        form.addView(seek);
        new AlertDialog.Builder(this).setTitle("Target").setView(form)
            .setPositiveButton("Simpan", (d, w) -> {
                sp.edit().putString("targetName", name.getText().toString().trim())
                    .putInt("targetPct", seek.getProgress()).apply();
                showMain();
            }).setNegativeButton("Batal", null).show();
    }
    void settingsDialog() {
        LinearLayout form = col(); form.setPadding(dp(20), dp(10), dp(20), dp(10));
        form.addView(tv("Gemini API key gratis dari Google AI Studio (aistudio.google.com/apikey). Key hanya tersimpan di HP ini, tidak dikirim ke mana pun selain Google saat agen membalas.", 13, MUT, false));
        EditText key = input("Tempel Gemini API key", sp.getString("apiKey", ""), false);
        key.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        EditText model = input("Model", sp.getString("model", "gemini-2.5-flash"), false);
        CheckBox autoTts = new CheckBox(this);
        autoTts.setText("Bacakan balasan agen otomatis (TTS)"); autoTts.setTextColor(TXT);
        autoTts.setChecked(sp.getBoolean("autoTts", false));
        form.addView(key, lpM(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 10, 0, 0));
        form.addView(model, lpM(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 8, 0, 0));
        form.addView(autoTts);
        new AlertDialog.Builder(this).setTitle("Control Center").setView(form)
            .setPositiveButton("Simpan", (d, w) -> {
                sp.edit().putString("apiKey", key.getText().toString().trim())
                    .putString("model", model.getText().toString().trim().isEmpty() ? "gemini-2.5-flash" : model.getText().toString().trim())
                    .putBoolean("autoTts", autoTts.isChecked()).apply();
                toast("Pengaturan tersimpan"); showMain();
            }).setNegativeButton("Batal", null).show();
    }
    void leaderboard() {
        List<JSONObject> list = new ArrayList<>();
        for (int i = 0; i < agents.length(); i++) list.add(agents.optJSONObject(i));
        list.sort((a, b) -> Integer.compare(msgCount(b.optString("name")), msgCount(a.optString("name"))));
        StringBuilder sb = new StringBuilder();
        int rank = 1;
        for (JSONObject a : list) sb.append(rank++).append(". ").append(a.optString("name"))
            .append(" — ").append(msgCount(a.optString("name"))).append(" pesan\n");
        new AlertDialog.Builder(this).setTitle("🏆 Leaderboard Agen")
            .setMessage(sb.length() == 0 ? "Belum ada agen" : sb.toString())
            .setPositiveButton("Tutup", null).show();
    }
    int msgCount(String sender) {
        int n = 0;
        for (int i = 0; i < messages.length(); i++)
            if (sender.equals(messages.optJSONObject(i).optString("sender"))) n++;
        return n;
    }
    void statistics() {
        String s = "Agen aktif: " + activeAgents() + "\nTotal agen: " + agents.length()
            + "\nTotal pesan: " + messages.length()
            + "\nPesan grup: " + roomCount("group")
            + "\nTasks selesai: " + doneTasks() + "/" + tasks.length()
            + "\nTarget: " + sp.getString("targetName", "-") + " (" + sp.getInt("targetPct", 0) + "%)"
            + "\nAPI key: " + (sp.getString("apiKey", "").isEmpty() ? "belum diisi" : "sudah diisi");
        new AlertDialog.Builder(this).setTitle("📊 Statistics").setMessage(s)
            .setPositiveButton("Tutup", null).show();
    }
    int roomCount(String room) {
        int n = 0;
        for (int i = 0; i < messages.length(); i++)
            if (room.equals(messages.optJSONObject(i).optString("room"))) n++;
        return n;
    }

    // ---------- tasks ----------
    void renderTasks() {
        content.removeAllViews();
        LinearLayout hr = row();
        TextView title = tv("☑ Tasks", 24, TXT, true);
        hr.addView(title, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT));
        ((LinearLayout.LayoutParams) title.getLayoutParams()).weight = 1;
        Button back = btn("← Deck", false);
        back.setOnClickListener(v -> { tab = "Deck"; showMain(); });
        hr.addView(back);
        content.addView(hr);
        LinearLayout addRow = row();
        EditText in = input("Task baru…", "", false);
        addRow.addView(in, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT));
        ((LinearLayout.LayoutParams) in.getLayoutParams()).weight = 1;
        Button add = btn("+", true);
        add.setOnClickListener(v -> {
            String t = in.getText().toString().trim();
            if (t.isEmpty()) return;
            try {
                JSONObject o = new JSONObject();
                o.put("id", UUID.randomUUID().toString()); o.put("title", t); o.put("done", false);
                tasks.put(o); save(); renderTasks();
            } catch (Exception ignored) {}
        });
        addRow.addView(add, lpM(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 8, 0, 0, 0));
        content.addView(addRow, lpM(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 12, 0, 0));
        if (tasks.length() == 0) content.addView(tv("Belum ada task. Tambahkan di atas.", 14, MUT, false),
            lpM(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 2, 16, 0, 0));
        for (int i = 0; i < tasks.length(); i++) {
            JSONObject t = tasks.optJSONObject(i);
            LinearLayout c = card();
            LinearLayout r = row();
            CheckBox cb = new CheckBox(this);
            cb.setChecked(t.optBoolean("done"));
            final int idx = i;
            cb.setOnCheckedChangeListener((v, checked) -> {
                try { tasks.optJSONObject(idx).put("done", checked); } catch (Exception ignored) {}
                save(); renderTasks();
            });
            r.addView(cb);
            TextView label = tv(t.optString("title"), 16, t.optBoolean("done") ? MUT : TXT, false);
            r.addView(label, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT));
            ((LinearLayout.LayoutParams) label.getLayoutParams()).weight = 1;
            Button del = btn("Hapus", false);
            del.setOnClickListener(v -> {
                JSONArray nt = new JSONArray();
                for (int j = 0; j < tasks.length(); j++) if (j != idx) nt.put(tasks.optJSONObject(j));
                tasks = nt; save(); renderTasks();
            });
            r.addView(del);
            c.addView(r);
            content.addView(c, lpM(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 10, 0, 0));
        }
    }

    // ---------- chat ----------
    LinearLayout msgList;
    ScrollView msgScroll;
    EditText chatInput;
    Button micBtn;

    void openChat(String room) {
        chatRoom = room;
        root.removeAllViews();
        LinearLayout shell = col();
        shell.setBackgroundColor(BG);
        // header
        LinearLayout head = row();
        head.setPadding(dp(12), dp(12), dp(12), dp(12));
        head.setBackground(bgStroke(0xFF0A1E26, 0, 0xFF17424B));
        Button back = btn("←", false);
        back.setOnClickListener(v -> showMain());
        head.addView(back);
        String title, sub;
        if (room.equals("group")) { title = "All Agents"; sub = (agents.length() + 1) + " members"; }
        else {
            JSONObject a = agentById(room);
            title = a == null ? "Agen" : a.optString("name");
            sub = a == null ? "" : a.optString("role") + " · " + a.optString("skill");
        }
        head.addView(avatar(title, 44), lpM(dp(44), dp(44), 10, 0, 0, 0));
        LinearLayout hi = col(); hi.setPadding(dp(10), 0, 0, 0);
        hi.addView(tv(title, 19, TXT, true));
        hi.addView(tv(sub, 12, MUT, false));
        head.addView(hi);
        shell.addView(head);
        // messages
        msgScroll = new ScrollView(this);
        msgList = col();
        msgList.setPadding(dp(14), dp(12), dp(14), dp(12));
        msgScroll.addView(msgList);
        shell.addView(msgScroll, lp(ViewGroup.LayoutParams.MATCH_PARENT, 0));
        ((LinearLayout.LayoutParams) msgScroll.getLayoutParams()).weight = 1;
        // mention chips (group)
        if (room.equals("group")) {
            HorizontalScrollView hs = new HorizontalScrollView(this);
            hs.setHorizontalScrollBarEnabled(false);
            LinearLayout chips = row(); chips.setPadding(dp(12), dp(4), dp(12), dp(4));
            for (int i = 0; i < agents.length(); i++) {
                JSONObject a = agents.optJSONObject(i);
                Button chip = btn("@" + a.optString("name"), false);
                chip.setTextSize(12);
                chip.setOnClickListener(v -> {
                    String cur = chatInput.getText().toString();
                    chatInput.setText(cur + (cur.isEmpty() || cur.endsWith(" ") ? "" : " ") + "@" + a.optString("name") + " ");
                    chatInput.setSelection(chatInput.getText().length());
                });
                chips.addView(chip, lpM(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 0, 8, 0));
            }
            hs.addView(chips);
            shell.addView(hs);
        }
        // input bar
        LinearLayout bar = row();
        bar.setPadding(dp(12), dp(8), dp(12), dp(12));
        micBtn = btn("🎤", false);
        micBtn.setOnClickListener(v -> toggleRecord());
        bar.addView(micBtn);
        chatInput = input(room.equals("group") ? "Message… @ untuk mention" : "Message…", "", false);
        bar.addView(chatInput, lpM(0, ViewGroup.LayoutParams.WRAP_CONTENT, 8, 0, 8, 0));
        ((LinearLayout.LayoutParams) chatInput.getLayoutParams()).weight = 1;
        Button send = btn("➤", true);
        send.setOnClickListener(v -> sendText());
        bar.addView(send);
        shell.addView(bar);
        root.addView(shell, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        renderMessages();
    }

    void renderMessages() {
        if (msgList == null) return;
        msgList.removeAllViews();
        boolean any = false;
        for (int i = 0; i < messages.length(); i++) {
            JSONObject m = messages.optJSONObject(i);
            if (!chatRoom.equals(m.optString("room"))) continue;
            any = true;
            msgList.addView(bubble(m));
        }
        if (!any) {
            LinearLayout c = card();
            c.addView(tv(chatRoom.equals("group")
                ? "Grup All Agents. Tulis pesan, agen aktif akan membalas. Pakai @Nama untuk agen tertentu, contoh: @Naura absen malam."
                : "Chat pribadi. Tulis pesan untuk mulai.", 14, MUT, false));
            if (sp.getString("apiKey", "").isEmpty())
                c.addView(tv("\n⚠ Isi Gemini API key dulu di Deck → Control Center agar agen bisa membalas sungguhan.", 14, 0xFFFBBF24, false));
            msgList.addView(c);
        }
        msgScroll.post(() -> msgScroll.fullScroll(View.FOCUS_DOWN));
    }

    View bubble(JSONObject m) {
        boolean mine = m.optBoolean("mine");
        LinearLayout wrap = col();
        wrap.setGravity(mine ? Gravity.END : Gravity.START);
        LinearLayout b = col();
        b.setBackground(mine ? bg(TEAL_D, 18) : bgStroke(CARD, 18, 0xFF17424B));
        b.setPadding(dp(14), dp(10), dp(14), dp(10));
        if (!mine) {
            LinearLayout hr = row();
            hr.addView(avatar(m.optString("sender"), 28), lpM(dp(28), dp(28), 0, 0, 8, 0));
            JSONObject a = agentByName(m.optString("sender"));
            hr.addView(tv(m.optString("sender") + (a == null ? "" : "  ·  " + a.optString("role")), 13, TEAL, true));
            b.addView(hr);
        } else {
            b.addView(tv(ownerName() + "  ·  👑 Owner", 12, TEAL, true));
        }
        if (m.optString("type").equals("audio")) {
            Button play = btn("▶  Voice note  " + m.optInt("dur") + " dtk", true);
            final String path = m.optString("path");
            play.setOnClickListener(v -> playAudio(path, play));
            b.addView(play, lpM(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 8, 0, 0));
        } else {
            TextView t = tv(m.optString("text"), 15, TXT, false);
            b.addView(t, lpM(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 4, 0, 0));
            if (!mine) {
                Button speak = btn("🔊 Dengarkan", false);
                speak.setTextSize(12);
                final String text = m.optString("text");
                speak.setOnClickListener(v -> speak(text));
                b.addView(speak, lpM(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 6, 0, 0));
            }
        }
        String time = new SimpleDateFormat("HH:mm", Locale.ROOT).format(new Date(m.optLong("time")));
        b.addView(tv(time, 11, MUT, false), lpM(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 4, 0, 0));
        LinearLayout.LayoutParams p = lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.setMargins(mine ? dp(60) : 0, dp(5), mine ? 0 : dp(60), dp(5));
        wrap.addView(b, p);
        return wrap;
    }
    JSONObject agentByName(String n) {
        for (int i = 0; i < agents.length(); i++) {
            JSONObject a = agents.optJSONObject(i);
            if (n.equals(a.optString("name"))) return a;
        }
        return null;
    }
    void addMessage(String room, String sender, String text, boolean mine) {
        try {
            JSONObject m = new JSONObject();
            m.put("room", room); m.put("sender", sender); m.put("text", text);
            m.put("type", "text"); m.put("mine", mine); m.put("time", System.currentTimeMillis());
            messages.put(m); save();
        } catch (Exception ignored) {}
    }

    void sendText() {
        String text = chatInput.getText().toString().trim();
        if (text.isEmpty()) return;
        chatInput.setText("");
        final String room = chatRoom;
        addMessage(room, ownerName(), text, true);
        renderMessages();
        replyWithAgents(room, text);
    }

    void replyWithAgents(String room, String userText) {
        if (sp.getString("apiKey", "").isEmpty()) {
            addMessage(room, "Orbit Agen",
                "API key belum diisi, jadi agen belum bisa membalas sungguhan. Buka Deck → Control Center, tempel Gemini API key gratis dari Google AI Studio (aistudio.google.com/apikey), lalu kirim pesan lagi.", false);
            renderMessages();
            return;
        }
        List<JSONObject> targets = new ArrayList<>();
        if (room.equals("group")) {
            for (int i = 0; i < agents.length(); i++) {
                JSONObject a = agents.optJSONObject(i);
                if (userText.toLowerCase(Locale.ROOT).contains("@" + a.optString("name").toLowerCase(Locale.ROOT)))
                    targets.add(a);
            }
            if (targets.isEmpty()) {
                for (int i = 0; i < agents.length() && targets.size() < 3; i++) {
                    JSONObject a = agents.optJSONObject(i);
                    if (a.optBoolean("active", true)) targets.add(a);
                }
            }
        } else {
            JSONObject a = agentById(room);
            if (a != null) targets.add(a);
        }
        if (targets.isEmpty()) { toast("Tidak ada agen aktif"); return; }
        toast(targets.size() + " agen sedang membalas…");
        new Thread(() -> {
            for (JSONObject a : targets) {
                String reply = callGemini(a, room, userText);
                ui.post(() -> {
                    if (room.equals(chatRoom)) {
                        addMessage(room, a.optString("name"), reply, false);
                        renderMessages();
                        if (sp.getBoolean("autoTts", false)) speak(reply);
                    } else {
                        addMessage(room, a.optString("name"), reply, false);
                    }
                });
            }
        }).start();
    }

    String callGemini(JSONObject agent, String room, String userText) {
        try {
            String key = sp.getString("apiKey", "");
            String model = sp.getString("model", "gemini-2.5-flash");
            StringBuilder history = new StringBuilder();
            int count = 0;
            for (int i = messages.length() - 1; i >= 0 && count < 8; i--) {
                JSONObject m = messages.optJSONObject(i);
                if (room.equals(m.optString("room")) && !m.optString("type").equals("audio")) {
                    history.insert(0, m.optString("sender") + ": " + m.optString("text") + "\n");
                    count++;
                }
            }
            String prompt = agent.optString("persona")
                + "\nNama kamu " + agent.optString("name") + ", peran " + agent.optString("role")
                + ", skill " + agent.optString("skill") + "."
                + "\nPemilik bernama " + ownerName() + ". Jawab dalam Bahasa Indonesia, natural seperti anggota grup, singkat kecuali diminta detail. Jangan mengaku manusia."
                + "\n\nRiwayat chat:\n" + history
                + "\nPesan terbaru pemilik: " + userText
                + "\nBalas sebagai " + agent.optString("name") + " saja, tanpa menulis nama di depan.";
            JSONObject body = new JSONObject();
            JSONArray contents = new JSONArray();
            JSONObject content = new JSONObject();
            JSONArray parts = new JSONArray();
            parts.put(new JSONObject().put("text", prompt));
            content.put("parts", parts);
            contents.put(content);
            body.put("contents", contents);
            URL url = new URL("https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent");
            HttpURLConnection c = (HttpURLConnection) url.openConnection();
            c.setRequestMethod("POST");
            c.setConnectTimeout(30000); c.setReadTimeout(60000);
            c.setRequestProperty("Content-Type", "application/json");
            c.setRequestProperty("x-goog-api-key", key);
            c.setDoOutput(true);
            try (OutputStream os = c.getOutputStream()) { os.write(body.toString().getBytes(StandardCharsets.UTF_8)); }
            int code = c.getResponseCode();
            BufferedReader br = new BufferedReader(new InputStreamReader(
                code >= 200 && code < 300 ? c.getInputStream() : c.getErrorStream(), StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(); String line;
            while ((line = br.readLine()) != null) sb.append(line);
            JSONObject resp = new JSONObject(sb.toString());
            if (code < 200 || code >= 300) {
                String err = resp.optJSONObject("error") == null ? sb.toString()
                    : resp.optJSONObject("error").optString("message");
                return "Maaf, gagal membalas (HTTP " + code + "): " + err;
            }
            JSONArray cand = resp.optJSONArray("candidates");
            if (cand == null || cand.length() == 0) return "Maaf, tidak ada balasan dari model.";
            JSONArray ps = cand.optJSONObject(0).optJSONObject("content").optJSONArray("parts");
            StringBuilder out = new StringBuilder();
            for (int i = 0; i < ps.length(); i++) out.append(ps.optJSONObject(i).optString("text"));
            String text = out.toString().trim();
            return text.isEmpty() ? "Maaf, balasannya kosong." : text;
        } catch (Exception e) {
            return "Maaf, koneksi gagal: " + e.getMessage();
        }
    }

    // ---------- voice ----------
    void toggleRecord() {
        if (recorder != null) { stopRecord(); return; }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 7);
            toast("Izinkan mikrofon dulu, lalu ketuk 🎤 lagi");
            return;
        }
        try {
            recFile = new File(getFilesDir(), "vn_" + System.currentTimeMillis() + ".m4a");
            recorder = new MediaRecorder();
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            recorder.setOutputFile(recFile.getAbsolutePath());
            recorder.prepare(); recorder.start();
            recStart = System.currentTimeMillis();
            micBtn.setText("⏹");
            toast("Merekam… ketuk ⏹ untuk kirim voice note");
        } catch (Exception e) {
            recorder = null;
            toast("Gagal merekam: " + e.getMessage());
        }
    }
    void stopRecord() {
        try {
            recorder.stop(); recorder.release();
        } catch (Exception ignored) {}
        recorder = null;
        micBtn.setText("🎤");
        int dur = Math.max(1, (int) ((System.currentTimeMillis() - recStart) / 1000));
        final String room = chatRoom;
        try {
            JSONObject m = new JSONObject();
            m.put("room", room); m.put("sender", ownerName()); m.put("text", "");
            m.put("type", "audio"); m.put("path", recFile.getAbsolutePath());
            m.put("dur", dur); m.put("mine", true); m.put("time", System.currentTimeMillis());
            messages.put(m); save();
        } catch (Exception ignored) {}
        renderMessages();
        replyWithAgents(room, "[pemilik mengirim voice note " + dur + " detik] Sapa pemilik dan tanyakan mau dibantu apa.");
    }
    void playAudio(String path, Button btn) {
        try {
            if (player != null && player.isPlaying()) { stopPlayer(); btn.setText("▶  Voice note"); return; }
            stopPlayer();
            player = new MediaPlayer();
            player.setDataSource(path);
            player.setOnCompletionListener(mp -> btn.setText("▶  Voice note"));
            player.prepare(); player.start();
            btn.setText("⏸  Memutar…");
        } catch (Exception e) { toast("Gagal memutar: " + e.getMessage()); }
    }
    void stopPlayer() {
        if (player != null) { try { player.stop(); } catch (Exception ignored) {} player.release(); player = null; }
    }
    void speak(String text) {
        if (!ttsReady) { toast("TTS belum siap di HP ini"); return; }
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "orbit");
    }

    @Override public void onBackPressed() {
        if (chatRoom != null) showMain();
        else super.onBackPressed();
    }
}
