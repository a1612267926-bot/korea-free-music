package com.gong.freemusic;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {

    private static final String APP_NAME = "GongFreeMusic";
    private static final int BG = Color.parseColor("#101418");
    private static final int CARD = Color.parseColor("#1B222B");
    private static final int ACCENT = Color.parseColor("#2ECC71");
    private static final int TEXT = Color.parseColor("#F2F5F7");
    private static final int MUTED = Color.parseColor("#9AA7B4");

    static class Track {
        String id = "";
        String title = "";
        String artist = "";
        String genre = "";
        String streamUrl = "";
        String plsUrl = "";
        int durationSec = 0;
        boolean isRadio = false;
    }

    private final List<Track> displayed = new ArrayList<>();
    private final List<Track> queue = new ArrayList<>();
    private final Handler handler = new Handler(Looper.getMainLooper());

    private TrackAdapter adapter;
    private ListView listView;
    private ProgressBar progress;
    private TextView statusText;
    private TextView nowTitle;
    private TextView nowArtist;
    private TextView timeText;
    private Button playButton;
    private Button trendingBtn;
    private Button chineseBtn;
    private Button radioBtn;
    private Button favBtn;
    private SeekBar seekBar;
    private EditText searchInput;

    private ExoPlayer player;
    private int currentIndex = -1;
    private boolean prepared = false;
    private boolean seeking = false;
    private String mode = "trending";

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            updateProgress();
            handler.postDelayed(this, 500);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        buildUi();
        initPlayer();
        loadChinese();
        handler.post(ticker);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(ticker);
        if (player != null) {
            player.release();
            player = null;
        }
        super.onDestroy();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private GradientDrawable rounded(int color, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    private TextView label(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private Button pillButton(String s) {
        Button b = new Button(this);
        b.setText(s);
        b.setTextSize(14);
        b.setTextColor(TEXT);
        b.setAllCaps(false);
        b.setBackground(rounded(CARD, 20));
        b.setPadding(dp(14), dp(6), dp(14), dp(6));
        return b;
    }

    private void styleTabs() {
        chineseBtn.setBackground(rounded("chinese".equals(mode) ? ACCENT : CARD, 20));
        chineseBtn.setTextColor("chinese".equals(mode) ? Color.BLACK : TEXT);
        trendingBtn.setBackground(rounded("trending".equals(mode) ? ACCENT : CARD, 20));
        radioBtn.setBackground(rounded("radio".equals(mode) ? ACCENT : CARD, 20));
        favBtn.setBackground(rounded("fav".equals(mode) ? ACCENT : CARD, 20));
        trendingBtn.setTextColor("trending".equals(mode) ? Color.BLACK : TEXT);
        radioBtn.setTextColor("radio".equals(mode) ? Color.BLACK : TEXT);
        favBtn.setTextColor("fav".equals(mode) ? Color.BLACK : TEXT);
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setPadding(dp(16), dp(14), dp(16), dp(10));

        TextView title = label("🎵 免费听歌", 24, TEXT, true);
        root.addView(title);
        TextView sub = label("Audius 免费独立音乐 · SomaFM 免费电台 · 在韩国联网即可听", 12, MUTED, false);
        sub.setPadding(0, dp(2), 0, dp(12));
        root.addView(sub);

        LinearLayout searchRow = new LinearLayout(this);
        searchRow.setOrientation(LinearLayout.HORIZONTAL);
        searchRow.setGravity(Gravity.CENTER_VERTICAL);
        searchInput = new EditText(this);
        searchInput.setHint("搜索歌曲或歌手，如：周杰伦");
        searchInput.setHintTextColor(MUTED);
        searchInput.setTextColor(TEXT);
        searchInput.setSingleLine(true);
        searchInput.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        searchInput.setBackground(rounded(CARD, 12));
        searchInput.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        searchRow.addView(searchInput, sp);
        Button searchBtn = pillButton("搜索");
        searchBtn.setBackground(rounded(ACCENT, 12));
        searchBtn.setTextColor(Color.BLACK);
        LinearLayout.LayoutParams sbp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sbp.leftMargin = dp(8);
        searchRow.addView(searchBtn, sbp);
        root.addView(searchRow);
        searchBtn.setOnClickListener(v -> doSearch());
        searchInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                doSearch();
                return true;
            }
            return false;
        });

        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setPadding(0, dp(12), 0, dp(8));
        chineseBtn = pillButton("🇨🇳 华语");
        trendingBtn = pillButton("🔥 热门");
        radioBtn = pillButton("📻 电台");
        favBtn = pillButton("❤ 收藏");
        tabs.addView(chineseBtn);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tp.leftMargin = dp(8);
        tabs.addView(trendingBtn, tp);
        tabs.addView(radioBtn, tp);
        tabs.addView(favBtn, tp);
        root.addView(tabs);
        chineseBtn.setOnClickListener(v -> loadChinese());
        trendingBtn.setOnClickListener(v -> loadTrending());
        radioBtn.setOnClickListener(v -> loadRadio());
        favBtn.setOnClickListener(v -> loadFavorites());

        statusText = label("", 12, MUTED, false);
        root.addView(statusText);

        progress = new ProgressBar(this);
        progress.setVisibility(View.GONE);
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pp.gravity = Gravity.CENTER_HORIZONTAL;
        root.addView(progress, pp);

        listView = new ListView(this);
        listView.setDivider(null);
        listView.setDividerHeight(dp(8));
        listView.setBackgroundColor(BG);
        adapter = new TrackAdapter();
        listView.setAdapter(adapter);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        root.addView(listView, lp);
        listView.setOnItemClickListener((parent, view, position, id) -> playFromDisplayed(position));
        listView.setOnItemLongClickListener((parent, view, position, id) -> {
            toggleFavorite(displayed.get(position));
            return true;
        });

        LinearLayout playerBar = new LinearLayout(this);
        playerBar.setOrientation(LinearLayout.VERTICAL);
        playerBar.setBackground(rounded(CARD, 16));
        playerBar.setPadding(dp(14), dp(10), dp(14), dp(10));
        LinearLayout.LayoutParams pbp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pbp.topMargin = dp(8);
        root.addView(playerBar, pbp);

        nowTitle = label("还没开始播放", 15, TEXT, true);
        nowTitle.setSingleLine(true);
        playerBar.addView(nowTitle);
        nowArtist = label("点一首歌开始听，长按可以收藏", 12, MUTED, false);
        nowArtist.setSingleLine(true);
        playerBar.addView(nowArtist);

        seekBar = new SeekBar(this);
        seekBar.setMax(1000);
        playerBar.addView(seekBar);
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {}
            @Override public void onStartTrackingTouch(SeekBar sb) { seeking = true; }
            @Override public void onStopTrackingTouch(SeekBar sb) {
                seeking = false;
                if (prepared && player != null) {
                    try {
                        long dur = player.getDuration();
                        if (dur > 0) player.seekTo(dur * sb.getProgress() / 1000);
                    } catch (Exception ignored) {}
                }
            }
        });

        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setGravity(Gravity.CENTER);
        Button prevBtn = pillButton("⏮ 上一首");
        playButton = pillButton("▶ 播放");
        playButton.setBackground(rounded(ACCENT, 20));
        playButton.setTextColor(Color.BLACK);
        Button nextBtn = pillButton("下一首 ⏭");
        controls.addView(prevBtn);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cp.leftMargin = dp(10);
        cp.rightMargin = dp(10);
        controls.addView(playButton, cp);
        controls.addView(nextBtn);
        playerBar.addView(controls);
        prevBtn.setOnClickListener(v -> playRelative(-1));
        nextBtn.setOnClickListener(v -> playRelative(1));
        playButton.setOnClickListener(v -> togglePlay());

        timeText = label("0:00 / 0:00", 11, MUTED, false);
        timeText.setGravity(Gravity.CENTER);
        playerBar.addView(timeText);

        setContentView(root);
        styleTabs();
    }

    private class TrackAdapter extends BaseAdapter {
        @Override public int getCount() { return displayed.size(); }
        @Override public Object getItem(int i) { return displayed.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            LinearLayout row;
            TextView t1;
            TextView t2;
            if (convertView instanceof LinearLayout) {
                row = (LinearLayout) convertView;
                t1 = (TextView) row.getChildAt(0);
                t2 = (TextView) row.getChildAt(1);
            } else {
                row = new LinearLayout(MainActivity.this);
                row.setOrientation(LinearLayout.VERTICAL);
                row.setBackground(rounded(CARD, 12));
                row.setPadding(dp(14), dp(10), dp(14), dp(10));
                row.setLayoutParams(new AbsListView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                t1 = label("", 15, TEXT, true);
                t1.setSingleLine(true);
                t2 = label("", 12, MUTED, false);
                t2.setSingleLine(true);
                row.addView(t1);
                row.addView(t2);
            }
            Track tr = displayed.get(position);
            String prefix = tr.isRadio ? "📻 " : "🎵 ";
            t1.setText(prefix + tr.title);
            StringBuilder sb = new StringBuilder();
            if (!tr.artist.isEmpty()) sb.append(tr.artist);
            if (!tr.genre.isEmpty()) {
                if (sb.length() > 0) sb.append(" · ");
                sb.append(tr.genre);
            }
            if (tr.durationSec > 0) {
                if (sb.length() > 0) sb.append(" · ");
                sb.append(fmt(tr.durationSec * 1000));
            }
            if (isFavorite(tr)) sb.append(" · ❤");
            t2.setText(sb.toString());
            return row;
        }
    }

    private String fmt(int ms) {
        int s = Math.max(0, ms / 1000);
        return String.format(Locale.US, "%d:%02d", s / 60, s % 60);
    }

    private void setLoading(boolean loading, String status) {
        progress.setVisibility(loading ? View.VISIBLE : View.GONE);
        statusText.setText(status);
    }

    private String fetch(String urlStr) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(20000);
        conn.setRequestProperty("User-Agent", "KoreaFreeMusic/1.2 (Android)");
        conn.setInstanceFollowRedirects(true);
        int code = conn.getResponseCode();
        if (code < 200 || code >= 300) throw new Exception("HTTP " + code);
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
        }
        return sb.toString();
    }

    private List<Track> parseAudius(String json) throws Exception {
        List<Track> out = new ArrayList<>();
        JSONArray data = new JSONObject(json).optJSONArray("data");
        if (data == null) return out;
        for (int i = 0; i < data.length(); i++) {
            JSONObject o = data.optJSONObject(i);
            if (o == null) continue;
            // 跳过受限（gated）或不可播放的歌曲，这类歌曲接口会返回 403
            if (o.optBoolean("is_stream_gated", false)) continue;
            if (o.has("is_streamable") && !o.optBoolean("is_streamable", true)) continue;
            Track tr = new Track();
            tr.id = o.optString("id", "");
            tr.title = o.optString("title", "未知歌曲");
            JSONObject user = o.optJSONObject("user");
            tr.artist = user != null ? user.optString("name", "") : "";
            tr.genre = o.optString("genre", "");
            tr.durationSec = o.optInt("duration", 0);
            // 优先用接口返回的直链，避免 MediaPlayer 处理重定向失败
            JSONObject stream = o.optJSONObject("stream");
            String direct = stream != null ? stream.optString("url", "") : "";
            tr.streamUrl = !direct.isEmpty() ? direct
                    : "https://api.audius.co/v1/tracks/" + tr.id + "/stream?app_name=" + APP_NAME;
            if (!tr.id.isEmpty()) out.add(tr);
        }
        return out;
    }

    private void showTracks(List<Track> tracks, String status) {
        displayed.clear();
        displayed.addAll(tracks);
        adapter.notifyDataSetChanged();
        setLoading(false, status);
        styleTabs();
    }

    private void loadTrending() {
        mode = "trending";
        styleTabs();
        setLoading(true, "正在加载热门歌曲…");
        new Thread(() -> {
            try {
                String json = fetch("https://api.audius.co/v1/tracks/trending?app_name=" + APP_NAME + "&limit=50");
                List<Track> tracks = parseAudius(json);
                runOnUiThread(() -> showTracks(tracks, "🔥 Audius 热门 · 共 " + tracks.size() + " 首 · 长按收藏"));
            } catch (Exception e) {
                runOnUiThread(() -> {
                    setLoading(false, "加载失败，请检查网络后重试");
                    Toast.makeText(this, "加载失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
                });
            }
        }).start();
    }

    private void doSearch() {
        String q = searchInput.getText().toString().trim();
        if (q.isEmpty()) {
            Toast.makeText(this, "先输入想搜的歌名或歌手", Toast.LENGTH_SHORT).show();
            return;
        }
        mode = "search";
        styleTabs();
        setLoading(true, "正在搜索「" + q + "」…");
        new Thread(() -> {
            try {
                String enc = URLEncoder.encode(q, "UTF-8");
                String json = fetch("https://api.audius.co/v1/tracks/search?query=" + enc
                        + "&app_name=" + APP_NAME + "&limit=50");
                List<Track> tracks = parseAudius(json);
                runOnUiThread(() -> showTracks(tracks,
                        tracks.isEmpty() ? "没搜到，换个关键词试试（英文更准）"
                                : "搜索结果 · 共 " + tracks.size() + " 首 · 长按收藏"));
            } catch (Exception e) {
                runOnUiThread(() -> {
                    setLoading(false, "搜索失败，请检查网络后重试");
                    Toast.makeText(this, "搜索失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
                });
            }
        }).start();
    }

    private void loadChinese() {
        mode = "chinese";
        styleTabs();
        setLoading(true, "正在加载华语音乐电台…");
        new Thread(() -> {
            try {
                String json = fetch("https://de1.api.radio-browser.info/json/stations/search"
                        + "?language=chinese&tag=music&order=clickcount&reverse=true&limit=40&hidebroken=true");
                JSONArray arr = new JSONArray(json);
                List<Track> out = new ArrayList<>();
                java.util.Set<String> seen = new java.util.HashSet<>();
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    String url = o.optString("url_resolved", "");
                    String name = o.optString("name", "").trim();
                    if (url.isEmpty() || name.isEmpty() || !seen.add(name)) continue;
                    Track tr = new Track();
                    tr.isRadio = true;
                    tr.id = "cnradio-" + o.optString("stationuuid", name);
                    tr.title = name;
                    tr.artist = o.optString("country", "华语音乐电台");
                    tr.genre = o.optString("tags", "");
                    if (tr.genre.length() > 40) tr.genre = tr.genre.substring(0, 40);
                    tr.streamUrl = url;
                    out.add(tr);
                }
                runOnUiThread(() -> showTracks(out,
                        "🇨🇳 华语音乐电台 · 共 " + out.size() + " 个台 · 点一个开始听"));
            } catch (Exception e) {
                runOnUiThread(() -> {
                    setLoading(false, "华语电台加载失败，请检查网络后重试");
                    Toast.makeText(this, "加载失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
                });
            }
        }).start();
    }

    private void loadRadio() {
        mode = "radio";
        styleTabs();
        setLoading(true, "正在加载电台频道…");
        new Thread(() -> {
            try {
                String json = fetch("https://somafm.com/channels.json");
                JSONArray channels = new JSONObject(json).optJSONArray("channels");
                List<Track> out = new ArrayList<>();
                if (channels != null) {
                    for (int i = 0; i < channels.length(); i++) {
                        JSONObject o = channels.optJSONObject(i);
                        if (o == null) continue;
                        Track tr = new Track();
                        tr.isRadio = true;
                        tr.id = "radio-" + o.optString("id", "");
                        tr.title = o.optString("title", "电台");
                        tr.artist = o.optString("description", "");
                        tr.genre = o.optString("genre", "");
                        JSONArray pls = o.optJSONArray("playlists");
                        if (pls != null) {
                            for (int j = 0; j < pls.length(); j++) {
                                JSONObject p = pls.optJSONObject(j);
                                if (p != null && "mp3".equals(p.optString("format"))) {
                                    tr.plsUrl = p.optString("url", "");
                                    break;
                                }
                            }
                            if (tr.plsUrl.isEmpty() && pls.length() > 0) {
                                JSONObject p = pls.optJSONObject(0);
                                if (p != null) tr.plsUrl = p.optString("url", "");
                            }
                        }
                        if (!tr.plsUrl.isEmpty()) out.add(tr);
                    }
                }
                runOnUiThread(() -> showTracks(out, "📻 SomaFM 免费电台 · 共 " + out.size() + " 个频道"));
            } catch (Exception e) {
                runOnUiThread(() -> {
                    setLoading(false, "电台加载失败，请检查网络后重试");
                    Toast.makeText(this, "加载失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
                });
            }
        }).start();
    }

    private SharedPreferences prefs() {
        return getSharedPreferences("favorites", MODE_PRIVATE);
    }

    private List<Track> readFavorites() {
        List<Track> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs().getString("list", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                Track tr = new Track();
                tr.id = o.optString("id", "");
                tr.title = o.optString("title", "");
                tr.artist = o.optString("artist", "");
                tr.genre = o.optString("genre", "");
                tr.streamUrl = o.optString("streamUrl", "");
                tr.plsUrl = o.optString("plsUrl", "");
                tr.durationSec = o.optInt("durationSec", 0);
                tr.isRadio = o.optBoolean("isRadio", false);
                out.add(tr);
            }
        } catch (Exception ignored) {}
        return out;
    }

    private void writeFavorites(List<Track> favs) {
        try {
            JSONArray arr = new JSONArray();
            for (Track tr : favs) {
                JSONObject o = new JSONObject();
                o.put("id", tr.id);
                o.put("title", tr.title);
                o.put("artist", tr.artist);
                o.put("genre", tr.genre);
                o.put("streamUrl", tr.streamUrl);
                o.put("plsUrl", tr.plsUrl);
                o.put("durationSec", tr.durationSec);
                o.put("isRadio", tr.isRadio);
                arr.put(o);
            }
            prefs().edit().putString("list", arr.toString()).apply();
        } catch (Exception ignored) {}
    }

    private boolean isFavorite(Track tr) {
        for (Track f : readFavorites()) {
            if (f.id.equals(tr.id)) return true;
        }
        return false;
    }

    private void toggleFavorite(Track tr) {
        List<Track> favs = readFavorites();
        boolean removed = false;
        for (int i = favs.size() - 1; i >= 0; i--) {
            if (favs.get(i).id.equals(tr.id)) {
                favs.remove(i);
                removed = true;
            }
        }
        if (!removed) favs.add(0, tr);
        writeFavorites(favs);
        Toast.makeText(this, removed ? "已取消收藏" : "已收藏 ❤", Toast.LENGTH_SHORT).show();
        if ("fav".equals(mode)) {
            showTracks(favs, favs.isEmpty() ? "还没有收藏，长按任意歌曲即可收藏"
                    : "❤ 我的收藏 · 共 " + favs.size() + " 首");
        } else {
            adapter.notifyDataSetChanged();
        }
    }

    private void loadFavorites() {
        mode = "fav";
        styleTabs();
        List<Track> favs = readFavorites();
        showTracks(favs, favs.isEmpty() ? "还没有收藏，长按任意歌曲即可收藏"
                : "❤ 我的收藏 · 共 " + favs.size() + " 首");
    }

    private void initPlayer() {
        player = new ExoPlayer.Builder(this).build();
        player.setWakeMode(C.WAKE_MODE_NETWORK);
        player.addListener(new Player.Listener() {
            @Override
            public void onPlaybackStateChanged(int state) {
                if (state == Player.STATE_READY) {
                    prepared = true;
                    playButton.setText(player.isPlaying() ? "⏸ 暂停" : "▶ 播放");
                } else if (state == Player.STATE_ENDED) {
                    prepared = false;
                    playButton.setText("▶ 播放");
                    playRelative(1);
                }
            }

            @Override
            public void onIsPlayingChanged(boolean isPlaying) {
                if (prepared) playButton.setText(isPlaying ? "⏸ 暂停" : "▶ 播放");
            }

            @Override
            public void onPlayerError(PlaybackException error) {
                prepared = false;
                playButton.setText("▶ 播放");
                Toast.makeText(MainActivity.this, "这个播不了，自动换下一个", Toast.LENGTH_SHORT).show();
                if (queue.size() > 1) {
                    handler.postDelayed(() -> playRelative(1), 800);
                }
            }
        });
    }

    private void playFromDisplayed(int position) {
        if (position < 0 || position >= displayed.size()) return;
        queue.clear();
        queue.addAll(displayed);
        playIndex(position);
    }

    private void playRelative(int delta) {
        if (queue.isEmpty()) return;
        int next = currentIndex + delta;
        if (next < 0) next = queue.size() - 1;
        if (next >= queue.size()) next = 0;
        playIndex(next);
    }

    private void playIndex(int index) {
        if (index < 0 || index >= queue.size()) return;
        currentIndex = index;
        Track tr = queue.get(index);
        nowTitle.setText((tr.isRadio ? "📻 " : "🎵 ") + tr.title);
        nowArtist.setText(tr.artist.isEmpty() ? tr.genre : tr.artist);
        playButton.setText("⏳ 加载中");
        seekBar.setProgress(0);
        timeText.setText("0:00 / " + fmt(tr.durationSec * 1000));

        if (!tr.streamUrl.isEmpty()) {
            startStream(tr.streamUrl);
        } else if (!tr.plsUrl.isEmpty()) {
            new Thread(() -> {
                try {
                    String pls = fetch(tr.plsUrl);
                    String stream = "";
                    for (String line : pls.split("\\r?\\n")) {
                        String t = line.trim();
                        if (t.toLowerCase(Locale.US).startsWith("file1=")) {
                            stream = t.substring(6).trim();
                            break;
                        }
                    }
                    if (stream.isEmpty()) throw new Exception("no stream in playlist");
                    tr.streamUrl = stream;
                    String finalStream = stream;
                    runOnUiThread(() -> {
                        if (currentIndex == index) startStream(finalStream);
                    });
                } catch (Exception e) {
                    runOnUiThread(() -> {
                        playButton.setText("▶ 播放");
                        Toast.makeText(this, "电台连接失败，换个频道试试", Toast.LENGTH_SHORT).show();
                    });
                }
            }).start();
        }
    }

    private void startStream(String url) {
        try {
            prepared = false;
            player.setMediaItem(MediaItem.fromUri(url));
            player.prepare();
            player.play();
        } catch (Exception e) {
            playButton.setText("▶ 播放");
            Toast.makeText(this, "播放失败：" + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void togglePlay() {
        if (queue.isEmpty() || currentIndex < 0) {
            if (!displayed.isEmpty()) playFromDisplayed(0);
            return;
        }
        try {
            if (prepared && player.isPlaying()) {
                player.pause();
                playButton.setText("▶ 播放");
            } else if (prepared) {
                player.play();
                playButton.setText("⏸ 暂停");
            } else {
                playIndex(currentIndex);
            }
        } catch (Exception ignored) {}
    }

    private void updateProgress() {
        if (player == null || !prepared || seeking) return;
        try {
            long pos = player.getCurrentPosition();
            long dur = player.getDuration();
            if (dur > 0) {
                seekBar.setProgress((int) (1000L * pos / dur));
                timeText.setText(fmt((int) pos) + " / " + fmt((int) dur));
            } else {
                timeText.setText(fmt((int) pos) + " / 直播中");
            }
        } catch (Exception ignored) {}
    }
}
