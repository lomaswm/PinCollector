package local.pin;

import static local.pin.Store.*;

import android.app.*;
import android.content.*;
import android.content.res.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.provider.DocumentsContract;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import java.io.*;
import java.net.HttpURLConnection;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

public class Main extends Activity {
  LinearLayout outer, body, bar;
  TextView status;
  WebView web;
  SharedPreferences pref;
  int page, offset, ink, paper, card, accent, tint;
  String token = "", script = "", message = "先连接 Pinterest，再读取自己的收藏。";
  volatile boolean busy, stop;
  boolean scan;
  volatile int epoch;
  final Deque<String[]> pending = new ArrayDeque<>();
  final Set<String> planned = new HashSet<>();
  String[] current;
  boolean batch;

  void resetBatch() {
    pending.clear();
    planned.clear();
    current = null;
    batch = false;
  }

  void batchWeb() {
    if (busy) {
      toast("请先结束 API 同步");
      return;
    }
    ArrayList<String[]> paths = rows("SELECT id,id,'' FROM board WHERE sel=1 AND id LIKE '/%'");
    if (paths.isEmpty()) {
      toast("本地分组请在「连接」页点「无画板」重新读取");
      return;
    }
    new AlertDialog.Builder(this)
        .setTitle("依次读取 " + paths.size() + " 个网页画板？")
        .setMessage("将打开已选画板及识别出的分区，滚动读取图片。请留在连接页，完成后核对预览。网页要求验证时请停止。")
        .setNegativeButton("取消", null)
        .setPositiveButton(
            "开始",
            (d, i) -> {
              resetBatch();
              pending.addAll(paths);
              for (String[] a : paths) planned.add(a[0]);
              batch = true;
              nextWeb();
            })
        .show();
  }

  void nextWeb() {
    if (!batch) return;
    if (pending.isEmpty()) {
      resetBatch();
      say("本轮读取结束，请核对图片及分区");
      show(2);
      return;
    }
    current = pending.remove();
    browser("https://www.pinterest.com" + current[0]);
    say(
        "正在打开 "
            + one("SELECT name FROM board WHERE id=?", current[1])
            + " · 后续 "
            + pending.size()
            + " 页");
  }

  void afterLoad(String url) {
    if (!batch || current == null || scan) return;
    if (!trusted(url) || !current[0].equals(Uri.parse(url).getEncodedPath())) {
      if (web != null && url.equals(web.getUrl())) {
        resetBatch();
        say("地址变化，已停止。请检查登录或验证");
      }
      return;
    }
    scan = true;
    int g = ++epoch;
    String[] a = current;
    h.postDelayed(() -> step(g, url, false, a[1], a[2], new HashSet<>(), 0), 2400);
  }

  Handler h = new Handler(Looper.getMainLooper());
  ExecutorService pool = Executors.newFixedThreadPool(3);
  android.util.LruCache<String, Bitmap> cache = new android.util.LruCache<>(42);
  String[] tabs = {"连接", "画板", "预览", "任务", "历史", "设置"};

  int dp(int n) {
    return (int) (n * getResources().getDisplayMetrics().density);
  }

  LinearLayout line(boolean vertical) {
    LinearLayout l = new LinearLayout(this);
    l.setOrientation(vertical ? 1 : 0);
    l.setGravity(Gravity.CENTER_VERTICAL);
    return l;
  }

  void fill(LinearLayout box, View v) {
    box.addView(v, new LinearLayout.LayoutParams(-1, 0, 1));
  }

  void stretch(LinearLayout box, View v) {
    box.addView(v, new LinearLayout.LayoutParams(0, -2, 1));
  }

  GradientDrawable shape(int c, int radius) {
    GradientDrawable g = new GradientDrawable();
    g.setColor(c);
    g.setCornerRadius(dp(radius));
    return g;
  }

  TextView label(String s, int size) {
    TextView v = new TextView(this);
    v.setText(s);
    v.setTextColor(ink);
    v.setTextSize(size);
    v.setPadding(dp(9), dp(7), dp(9), dp(7));
    return v;
  }

  TextView button(String text, Runnable action, boolean primary) {
    TextView v = label(text, 14);
    v.setGravity(Gravity.CENTER);
    v.setMinHeight(dp(46));
    v.setTextColor(primary ? Color.WHITE : ink);
    v.setBackground(
        new RippleDrawable(
            ColorStateList.valueOf(0x25000000), shape(primary ? accent : tint, 26), null));
    v.setOnClickListener(x -> action.run());
    return v;
  }

  void actions(LinearLayout box, Object... args) {
    LinearLayout l = line(false);
    l.setPadding(0, dp(4), 0, dp(4));
    box.addView(l);
    for (int i = 0; i < args.length; i += 2) {
      LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
      p.setMargins(dp(2), 0, dp(2), 0);
      l.addView(button((String) args[i], (Runnable) args[i + 1], i == 0), p);
    }
  }

  void say(String s) {
    message = s;
    if (status != null) status.setText(s);
  }

  void toast(String s) {
    Toast.makeText(this, s, Toast.LENGTH_LONG).show();
  }

  String dest() {
    return pref.getString("dest", "A");
  }

  String path() {
    return dest().equals("A")
        ? "相册  ·  Pictures/Pinterest"
        : dest().equals("D")
            ? "文件  ·  Download/Pinterest"
            : "自定义  ·  " + Uri.decode(dest().substring(dest().lastIndexOf('/') + 1));
  }

  @Override
  public void onCreate(Bundle b) {
    super.onCreate(b);
    boolean dark = (getResources().getConfiguration().uiMode & 48) == 32;
    if (dark) setTheme(android.R.style.Theme_Material_NoActionBar);
    ink = dark ? 0xffe1f2ef : 0xff142f2d;
    paper = dark ? 0xff111c1c : 0xfff5f9f7;
    card = dark ? 0xff202e2d : Color.WHITE;
    accent = 0xff006b5f;
    tint = dark ? 0xff2c4845 : 0xffd6eee7;
    getWindow()
        .getDecorView()
        .setSystemUiVisibility(
            dark
                ? 0
                : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
    init(this);
    pref = getSharedPreferences("prefs", 0);
    outer = line(true);
    outer.setBackgroundColor(paper);
    outer.setOnApplyWindowInsetsListener(
        (v, w) -> {
          v.setPadding(
              dp(12) + w.getSystemWindowInsetLeft(),
              w.getSystemWindowInsetTop() + dp(6),
              dp(12) + w.getSystemWindowInsetRight(),
              w.getSystemWindowInsetBottom() + dp(6));
          return w.consumeSystemWindowInsets();
        });
    setContentView(outer);
    try (InputStream in = getAssets().open("read.js");
        Scanner sc = new Scanner(in, "UTF-8")) {
      script = sc.useDelimiter("\\A").next();
    } catch (Exception e) {
      message = "网页读取脚本加载失败";
    }
    show(one("SELECT id FROM job WHERE state=0 LIMIT 1").isEmpty() ? 0 : 3);
  }

  @Override
  public void onDestroy() {
    stop = true;
    scan = false;
    epoch++;
    h.removeCallbacksAndMessages(null);
    pool.shutdownNow();
    if (web != null) {
      detach();
      web.destroy();
    }
    super.onDestroy();
  }

  void detach() {
    if (web != null && web.getParent() != null) ((ViewGroup) web.getParent()).removeView(web);
  }

  @Override
  public void onBackPressed() {
    if (page == 0 && web != null && web.canGoBack()) {
      resetBatch();
      scan = false;
      epoch++;
      web.goBack();
    } else if (page != 0) show(0);
    else super.onBackPressed();
  }

  void show(int i) {
    if (isDestroyed()) return;
    if (i != 0) resetBatch();
    if (i != page) offset = 0;
    activeSaves = null;
    page = i;
    scan = false;
    epoch++;
    detach();
    outer.removeAllViews();
    TextView title = label("Pin Collector   /   " + tabs[i], 21);
    title.setTypeface(Typeface.DEFAULT_BOLD);
    outer.addView(title);
    status = label(message, 13);
    status.setMaxLines(3);
    outer.addView(status);
    body = line(true);
    fill(outer, body);
    bar = line(false);
    for (int j = 0; j < tabs.length; j++) {
      int k = j;
      TextView t = button(tabs[k], () -> show(k), i == j);
      t.setPadding(0, 0, 0, 0);
      stretch(bar, t);
    }
    outer.addView(bar);
    if (i == 0) connect();
    if (i == 1) boards();
    if (i == 2) pictures();
    if (i == 3) tasks();
    if (i == 4) history();
    if (i == 5) settings();
  }

  LinearLayout scroll() {
    ScrollView s = new ScrollView(this);
    LinearLayout l = line(true);
    s.addView(l);
    fill(body, s);
    return l;
  }

  void connect() {
    if (web == null) {
      LinearLayout l = scroll();
      TextView intro = label("让收藏回到相册", 25);
      intro.setTypeface(Typeface.DEFAULT_BOLD);
      l.addView(intro);
      l.addView(label("登录后进入个人主页的「已保存」。没有画板也能下载，打开「所有 Pin 图」或「未整理的点子」，点「无画板」。有画板可点「读取画板」。", 16));
      actions(l, "打开 Pinterest 网页", (Runnable) () -> browser("https://www.pinterest.com/"));
      l.addView(label("也可从原版客户端复制完整的 www.pinterest.com 画板链接。短链接请先在浏览器展开。", 14));
      actions(l, "输入网页链接", (Runnable) this::urlDialog);
      l.addView(label("可选 · 官方 API", 19));
      l.addView(label("已有开发者只读访问令牌时，可自动翻页。令牌仅存于本次活动内存，直接发给 api.pinterest.com。请勿填写密码或 Cookie。", 14));
      actions(
          l,
          "连接 API",
          (Runnable) this::apiDialog,
          "断开 API",
          (Runnable)
              () -> {
                stop = true;
                token = "";
                say("已清除内存中的令牌");
              });
      l.addView(label("当前保存到  " + path(), 14));
      return;
    }
    actions(
        body,
        "无画板",
        (Runnable) this::profileMenu,
        "收集本页",
        (Runnable) () -> collect(false),
        "读取画板",
        (Runnable) () -> collect(true),
        "停止",
        (Runnable)
            () -> {
              resetBatch();
              scan = false;
              epoch++;
              if (activeSaves != null && !activeSaves.ids.isEmpty()) finishSaves(activeSaves);
              else say("已停止滚动");
              activeSaves = null;
            });
    fill(body, web);
    actions(
        body,
        "返回网页",
        (Runnable)
            () -> {
              resetBatch();
              scan = false;
              epoch++;
              if (web.canGoBack()) web.goBack();
            },
        "输链接",
        (Runnable) this::urlDialog,
        "关闭网页",
        (Runnable) this::closeWeb);
  }

  void closeWeb() {
    resetBatch();
    scan = false;
    epoch++;
    if (web != null) {
      detach();
      web.destroy();
      web = null;
    }
    show(0);
  }

  boolean trusted(String url) {
    if (url == null) return false;
    Uri u = Uri.parse(url);
    return "https".equals(u.getScheme())
        && "www.pinterest.com".equals(u.getEncodedAuthority())
        && !url.contains("\\");
  }

  void urlDialog() {
    resetBatch();
    EditText input = new EditText(this);
    input.setHint("https://www.pinterest.com/…");
    new AlertDialog.Builder(this)
        .setTitle("完整网页链接")
        .setView(input)
        .setPositiveButton(
            "打开",
            (d, i) -> {
              String s = input.getText().toString().trim();
              if (trusted(s)) browser(s);
              else toast("仅接受 https://www.pinterest.com/ 链接");
            })
        .setNegativeButton("取消", null)
        .show();
  }

  void browser(String url) {
    if (!trusted(url)) {
      resetBatch();
      return;
    }
    if (web == null) {
      web = new WebView(this);
      WebSettings s = web.getSettings();
      s.setJavaScriptEnabled(true);
      s.setDomStorageEnabled(true);
      s.setAllowFileAccess(false);
      s.setAllowContentAccess(false);
      s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
      android.webkit.CookieManager.getInstance().setAcceptThirdPartyCookies(web, false);
      web.setWebViewClient(
          new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView w, WebResourceRequest r) {
              if (!r.isForMainFrame()) return false;
              if (trusted(r.getUrl().toString())) return false;
              say("已拦截站外跳转，请使用 Pinterest 网页登录");
              return true;
            }

            @Override
            public void onPageStarted(WebView w, String u, Bitmap icon) {
              activeSaves = null;
              scan = false;
              epoch++;
              say("网页加载中…");
            }

            @Override
            public void onPageFinished(WebView w, String u) {
              if (batch) afterLoad(u);
              else if (!scan) say("进入自己的「已保存」后，点「无画板」或「读取画板」");
            }
          });
    }
    show(0);
    web.loadUrl(url);
  }

  static class SaveScan {
    final String id;
    final boolean filtered;
    final Set<String> ids = new HashSet<>();

    SaveScan(String owner, int mode) {
      id = Saves.key(owner, mode != 0);
      filtered = mode == 1;
    }
  }

  SaveScan activeSaves;

  void profileMenu() {
    if (web == null || busy || batch || scan) {
      toast("请先结束当前读取");
      return;
    }
    String url = web.getUrl();
    if (!trusted(url) || Saves.profile(url).isEmpty()) {
      say("请先登录并进入自己的「已保存」或「所有 Pin 图」");
      return;
    }
    new AlertDialog.Builder(this)
        .setTitle("无需创建画板")
        .setItems(
            new String[] {"读取当前收藏页的全部 Pin（可能含已分类）", "仅提取「未整理的点子」栏目", "已经打开未整理专页，读取整页"},
            (d, which) -> {
              if (web == null || !url.equals(web.getUrl()) || scan || batch || busy) return;
              startSaves(url, which);
            })
        .setNegativeButton("取消", null)
        .show();
  }

  void startSaves(String url, int mode) {
    String owner = Saves.profile(url);
    if (owner.isEmpty()) return;
    activeSaves = new SaveScan(owner, mode);
    scan = true;
    web.scrollTo(0, 0);
    web.evaluateJavascript(
        "(()=>{const r=document.querySelector('main,[role=main]');for(let"
            + " e=r;e&&e!==document.body;e=e.parentElement)if(e.scrollTop)e.scrollTop=0;window.scrollTo(0,0)})()",
        null);
    int g = ++epoch;
    SaveScan session = activeSaves;
    say("正在读取当前页面，请保持网页打开。点击停止可预览已读图片");
    h.postDelayed(() -> step(g, url, false, session.id, "", session.ids, 0), 900);
  }

  void finishSaves(SaveScan session) {
    activeSaves = null;
    scan = false;
    if (session.ids.isEmpty()) {
      say(
          session.filtered
              ? "没找到带标题的未整理栏目。请打开未整理专页，再点「无画板」选第三项。"
              : "没有读到 Pin。请先点开「所有 Pin 图」或未整理专页，等图片出现后重试。");
      return;
    }
    Saves.preview(session.id, session.ids);
    say("已勾选本次读取的 " + session.ids.size() + " 张，核对后即可下载。旧记录默认未勾选。");
    show(2);
  }

  void collect(boolean list) {
    if (batch || scan || busy || !trusted(web.getUrl())) {
      toast("请等待网页或上次读取结束");
      return;
    }
    String url = web.getUrl();
    if (!list && Saves.landing(url)) {
      profileMenu();
      return;
    }
    activeSaves = null;
    String path = Uri.parse(url).getEncodedPath();
    String[] parts = path.split("/");
    if (!list
        && (parts.length < 3
            || parts[1].matches("pin|ideas|search|login|explore|settings")
            || parts[2].startsWith("_"))) {
      say("请先进入具体画板或分区");
      return;
    }
    String id = list ? "" : "/" + parts[1] + "/" + parts[2] + "/";
    String section = parts.length > 3 ? Uri.decode(parts[3]) : "";
    String name = list ? "" : one("SELECT name FROM board WHERE id=?", id);
    if (!list && name.isEmpty()) name = Uri.decode(parts[2]);
    EditText edit = new EditText(this);
    edit.setText(name);
    AlertDialog.Builder dialog =
        new AlertDialog.Builder(this).setTitle(list ? "从已保存页面读取画板？" : "确认画板目录名");
    if (!list) dialog.setView(edit);
    dialog.setMessage(
        (section.isEmpty() ? "" : "分区 · " + section + "\n")
            + "将滚动读取网页已展示的内容，可能包含推荐或遗漏。遇到验证请停止并手动处理。");
    dialog
        .setNegativeButton("取消", null)
        .setPositiveButton(
            "开始",
            (d, j) -> {
              if (web == null || !url.equals(web.getUrl())) return;
              if (!list) {
                board(id, Net.clean(edit.getText().toString()), "", -1);
                sql("UPDATE board SET sel=1 WHERE id=?", id);
              }
              scan = true;
              web.scrollTo(0, 0);
              int generation = ++epoch;
              h.postDelayed(
                  () -> step(generation, url, list, id, section, new HashSet<>(), 0), 900);
            })
        .show();
  }

  void step(int g, String url, boolean list, String id, String sec, Set<String> seen, int wait) {
    if (!scan || g != epoch || web == null) return;
    SaveScan saves = activeSaves;
    if (!url.equals(web.getUrl())) {
      resetBatch();
      scan = false;
      say("网页已变化，停止读取");
      return;
    }
    web.evaluateJavascript(
        script,
        raw -> {
          if (g != epoch || !scan) return;
          try {
            JSONObject data = new JSONObject(raw);
            if (!url.equals(data.optString("href")) || data.optBoolean("blocked")) {
              resetBatch();
              scan = false;
              say("网页已变化或需要登录验证，已停止");
              return;
            }
            JSONArray items =
                data.getJSONArray(
                    list ? "boards" : saves != null && saves.filtered ? "loose" : "pins");
            int old = seen.size();
            for (int i = 0; i < items.length(); i++) {
              JSONArray a = items.getJSONArray(i);
              String key = a.getString(0);
              if (saves != null) {
                if (key.matches("[0-9]+") && Net.valid(a.getString(1)) && seen.add(key))
                  Saves.put(id, key, a.getString(1), a.getString(2));
                continue;
              }
              if (!seen.add(key)) continue;
              if (list) board(key, a.getString(1), a.getString(2), -1);
              else pic(id, key, a.getString(1), a.getString(2), sec);
            }
            if (batch && sec.isEmpty()) {
              JSONArray links = data.getJSONArray("sections");
              for (int k = 0; k < links.length(); k++) {
                JSONArray link = links.getJSONArray(k);
                String path = link.getString(0), name = link.getString(1);
                if (path.startsWith(id) && planned.add(path)) {
                  if (name.isEmpty())
                    name = Uri.decode(path.substring(id.length(), path.length() - 1));
                  pending.addFirst(new String[] {path, id, name});
                }
              }
            }
            int idle = old == seen.size() && data.optBoolean("bottom") ? wait + 1 : 0;
            say("本次识别 " + seen.size() + (list ? " 个画板" : " 张图片") + " · 正在翻页…");
            if (idle >= 5 || data.optBoolean("end")) {
              scan = false;
              if (saves != null) {
                finishSaves(saves);
                return;
              }
              if (list && seen.isEmpty() && !Saves.profile(url).isEmpty()) {
                say("没有发现画板，可直接读取当前收藏页的 Pin");
                profileMenu();
                return;
              }
              if (batch) {
                if (seen.isEmpty() && pending.isEmpty()) {
                  resetBatch();
                  say("本页未识别图片，请检查分区、登录或页面是否加载");
                  return;
                }
                current = null;
                h.postDelayed(
                    () -> {
                      if (epoch == g) nextWeb();
                    },
                    1100);
                return;
              }
              say("本页读取停止，本次识别 " + seen.size() + " 项。请在" + (list ? "画板" : "预览") + "中核对");
              return;
            }
            h.postDelayed(() -> step(g, url, list, id, sec, seen, idle), 1500);
          } catch (Exception e) {
            resetBatch();
            scan = false;
            say("无法读取，请确认登录和页面内容");
          }
        });
  }

  void apiDialog() {
    EditText input = new EditText(this);
    input.setHint("只读访问令牌");
    input.setInputType(129);
    input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
    AlertDialog dialog =
        new AlertDialog.Builder(this)
            .setTitle("Pinterest API · 仅读取")
            .setView(input)
            .setPositiveButton(
                "读取画板",
                (d, i) -> {
                  String s = input.getText().toString().trim();
                  input.setText("");
                  if (s.isEmpty() || s.contains("\n")) return;
                  token = s;
                  sync(true);
                })
            .setNegativeButton("取消", null)
            .create();
    dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
    dialog.show();
  }

  void sync(boolean list) {
    if (busy) {
      stop = true;
      say("将在下一页停止");
      return;
    }
    if (token.isEmpty()) {
      apiDialog();
      return;
    }
    busy = true;
    stop = false;
    String t = token;
    say("正在连接 API…");
    show(1);
    pool.execute(
        () -> {
          String result;
          try {
            Net.Status tick =
                s -> {
                  if (stop) throw new IOException("停止");
                  h.post(() -> say(s));
                };
            if (list) {
              Net.boards(t, tick);
              result = "已读取 API 画板，请勾选后同步图片";
            } else {
              int n = 0, skipped = 0;
              for (String[] a : rows("SELECT id,name FROM board WHERE sel=1")) {
                if (!a[0].matches("[0-9]+")) continue;
                skipped += Net.pins(a[0], t, s -> tick.update(a[1] + " · " + s));
                n++;
              }
              result =
                  n == 0 ? "请勾选 API 画板，网页画板需打开收集" : "已同步 " + n + " 个 API 画板，跳过视频或无图项 " + skipped;
            }
          } catch (Exception e) {
            result =
                stop
                    ? "已停止，保留已读取内容"
                    : e.getMessage() != null && e.getMessage().startsWith("API ")
                        ? e.getMessage()
                        : "同步中断 · " + e.getClass().getSimpleName() + "，可重新同步";
          }
          String msg = result;
          busy = false;
          h.post(
              () -> {
                say(msg);
                if (page == 1) show(1);
              });
        });
  }

  ImageView image(String url, int size) {
    ImageView v = new ImageView(this);
    v.setScaleType(ImageView.ScaleType.CENTER_CROP);
    v.setBackground(shape(tint, 14));
    v.setClipToOutline(true);
    v.setLayoutParams(new LinearLayout.LayoutParams(size < 0 ? -1 : dp(size), dp(Math.abs(size))));
    if (!Net.valid(url)) return v;
    Bitmap b = cache.get(url);
    if (b != null) {
      v.setImageBitmap(b);
      return v;
    }
    int gen = epoch;
    pool.execute(
        () -> {
          if (gen != epoch) return;
          try {
            HttpURLConnection c = Net.conn(url);
            try (InputStream in = c.getInputStream()) {
              ByteArrayOutputStream bytes = new ByteArrayOutputStream();
              byte[] buf = new byte[16384];
              int n;
              while ((n = in.read(buf)) != -1) {
                bytes.write(buf, 0, n);
                if (bytes.size() > 6000000) return;
              }
              byte[] data = bytes.toByteArray();
              BitmapFactory.Options o = new BitmapFactory.Options();
              o.inJustDecodeBounds = true;
              BitmapFactory.decodeByteArray(data, 0, data.length, o);
              o.inJustDecodeBounds = false;
              o.inSampleSize = 1;
              while (Math.max(o.outWidth, o.outHeight) / o.inSampleSize > 450) o.inSampleSize *= 2;
              Bitmap bm = BitmapFactory.decodeByteArray(data, 0, data.length, o);
              if (bm != null) {
                cache.put(url, bm);
                h.post(() -> v.setImageBitmap(bm));
              }
            } finally {
              c.disconnect();
            }
          } catch (Exception ignored) {
          }
        });
    return v;
  }

  CheckBox check(String name, String val, java.util.function.Consumer<Boolean> update) {
    CheckBox c = new CheckBox(this);
    c.setText(name);
    c.setTextColor(ink);
    c.setChecked("1".equals(val));
    c.setOnCheckedChangeListener((v, on) -> update.accept(on));
    return c;
  }

  void box(LinearLayout parent, LinearLayout item) {
    item.setPadding(dp(6), dp(6), dp(6), dp(6));
    item.setBackground(shape(card, 18));
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
    p.bottomMargin = dp(8);
    parent.addView(item, p);
  }

  void pager(int total) {
    if (total > 30 || offset > 0)
      actions(
          body,
          "上一页",
          (Runnable)
              () -> {
                offset = Math.max(0, offset - 30);
                show(page);
              },
          (offset / 30 + 1) + " / " + ((total + 29) / 30),
          (Runnable) () -> {},
          "下一页",
          (Runnable)
              () -> {
                if (offset + 30 < total) {
                  offset += 30;
                  show(page);
                }
              });
  }

  void boards() {
    actions(
        body,
        busy ? "停止同步" : "同步 API 图片",
        (Runnable) () -> sync(false),
        "全选",
        (Runnable)
            () -> {
              sql("UPDATE board SET sel=1");
              show(1);
            },
        "清空勾选",
        (Runnable)
            () -> {
              sql("UPDATE board SET sel=0");
              show(1);
            });
    LinearLayout l = scroll();
    int total = Integer.parseInt(one("SELECT count(*) FROM board"));
    if (total == 0) l.addView(label("没有画板也能下载。点「连接」，进入自己的收藏页面，再点「无画板」。", 16));
    for (String[] a :
        rows(
            "SELECT id,name,cover,total,sel,(SELECT count(*) FROM pic WHERE b=board.id) FROM board"
                + " ORDER BY name LIMIT 30 OFFSET "
                + offset)) {
      LinearLayout item = line(false);
      box(l, item);
      item.addView(image(a[2], 66));
      boolean site = a[0].startsWith("/");
      LinearLayout center = line(true);
      stretch(item, center);
      center.addView(
          check(a[1], a[4], on -> sql("UPDATE board SET sel=? WHERE id=?", on ? 1 : 0, a[0])));
      center.addView(
          label(
              (Saves.local(a[0]) ? "本地分组 · " + a[0].split(":")[1] : site ? "网页" : "API")
                  + "  ·  已读 "
                  + a[5]
                  + " 张"
                  + (a[3].equals("-1") ? "" : " / " + a[3] + " 个 Pin"),
              12));
      if (site)
        item.addView(button("打开", () -> browser("https://www.pinterest.com" + a[0]), false));
    }
    pager(total);
    actions(body, "同步网页画板", (Runnable) this::batchWeb, "预览所选画板", (Runnable) () -> show(2));
  }

  final String selected = " FROM pic JOIN board ON board.id=pic.b WHERE board.sel=1";

  void all(int value) {
    sql("UPDATE pic SET sel=? WHERE b IN (SELECT id FROM board WHERE sel=1)", value);
    show(2);
  }

  void pictures() {
    int total = Integer.parseInt(one("SELECT count(*)" + selected));
    TextView count = label("", 14);
    Runnable refresh =
        () ->
            count.setText(
                "勾选 "
                    + one("SELECT count(*)" + selected + " AND pic.sel=1")
                    + " / "
                    + total
                    + " 张   ·   "
                    + path());
    refresh.run();
    body.addView(count);
    actions(body, "全选图片", (Runnable) () -> all(1), "取消全选", (Runnable) () -> all(0));
    LinearLayout l = scroll(), row = null;
    int i = 0;
    if (total == 0) l.addView(label("没有可预览的图片。网页画板需打开后收集，API 画板需勾选并同步。", 16));
    for (String[] a :
        rows(
            "SELECT b,p,url,thumb,section,name,pic.sel"
                + selected
                + " ORDER BY name,pic.rowid LIMIT 30 OFFSET "
                + offset)) {
      if (i++ % 2 == 0) {
        row = line(false);
        l.addView(row);
      }
      LinearLayout tile = line(true);
      stretch(row, tile);
      tile.setPadding(dp(4), dp(4), dp(4), dp(4));
      ImageView im = image(a[3], -162);
      tile.addView(im);
      CheckBox c =
          check(
              a[5] + (a[4].isEmpty() ? "" : " / " + a[4]),
              a[6],
              on -> {
                sql("UPDATE pic SET sel=? WHERE b=? AND p=?", on ? 1 : 0, a[0], a[1]);
                refresh.run();
              });
      c.setMaxLines(2);
      tile.addView(c);
      im.setOnClickListener(v -> c.toggle());
      im.setOnLongClickListener(
          v -> {
            ImageView big = image(a[2], -400);
            big.setScaleType(ImageView.ScaleType.FIT_CENTER);
            new AlertDialog.Builder(this)
                .setTitle(a[1])
                .setView(big)
                .setPositiveButton("关闭", null)
                .show();
            return true;
          });
    }
    if (i % 2 == 1) stretch(row, new View(this));
    pager(total);
    actions(
        body,
        "下载勾选的图片",
        (Runnable)
            () -> {
              if (busy) {
                toast("请先结束同步");
                return;
              }
              String d = dest();
              say("正在建立任务…");
              pool.execute(
                  () -> {
                    int n = enqueue(d);
                    h.post(
                        () -> {
                          if (isDestroyed()) return;
                          say(n == 0 ? "没有新增任务，请检查勾选或历史记录" : "待下载 " + n + " 张，已保存的项目自动跳过");
                          show(3);
                          if (n > 0) start();
                        });
                  });
            });
  }

  void start() {
    if (Build.VERSION.SDK_INT >= 33
        && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != 0
        && !pref.getBoolean("asked", false)) {
      pref.edit().putBoolean("asked", true).apply();
      requestPermissions(new String[] {"android.permission.POST_NOTIFICATIONS"}, 5);
    }
    try {
      startForegroundService(new Intent(this, Fetch.class));
      say("准备下载");
    } catch (Exception e) {
      say("请保持应用在前台，再点继续");
    }
  }

  void tasks() {
    TextView summary = label("", 16);
    body.addView(summary);
    ProgressBar p = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
    body.addView(p);
    actions(
        body,
        "继续",
        (Runnable) this::start,
        "暂停",
        (Runnable)
            () -> {
              Fetch.paused = true;
              say("正在暂停，已写入的文件保留");
            },
        "重试失败",
        (Runnable)
            () -> {
              sql("UPDATE job SET state=0 WHERE state=2");
              start();
            });
    actions(
        body,
        "取消待下载",
        (Runnable)
            () ->
                new AlertDialog.Builder(this)
                    .setTitle("取消全部待下载任务？")
                    .setMessage("已保存的图片会保留。")
                    .setPositiveButton(
                        "取消任务",
                        (d, i) -> {
                          Fetch.paused = true;
                          sql("UPDATE job SET state=3 WHERE state=0");
                          say("已取消，可从预览重新加入");
                        })
                    .setNegativeButton("返回", null)
                    .show(),
        "查看历史",
        (Runnable) () -> show(4));
    LinearLayout l = scroll();
    int g = epoch;
    new Runnable() {
      String previous = "";

      public void run() {
        if (g != epoch) return;
        String[] a =
            rows("SELECT"
                     + " count(*),coalesce(sum(state=1),0),coalesce(sum(state=2),0),coalesce(sum(state=0),0),coalesce(sum(state=4),0),coalesce(sum(state=3),0)"
                     + " FROM job")
                .get(0);
        String desc =
            "累计成功 " + a[1] + "    失败 " + a[2] + "    剩余 " + a[3] + "\n重复 " + a[4] + "    取消 "
                + a[5];
        summary.setText(
            desc
                + "\n"
                + (Fetch.active
                    ? Fetch.info + (Fetch.percent >= 0 ? "  " + Fetch.percent + "%" : "")
                    : a[3].equals("0") ? "暂无待下载任务" : "已暂停，点继续恢复"));
        p.setMax(Math.max(1, Integer.parseInt(a[0])));
        p.setProgress(Integer.parseInt(a[0]) - Integer.parseInt(a[3]));
        if (!desc.equals(previous)) {
          previous = desc;
          l.removeAllViews();
          for (String[] r :
              rows(
                  "SELECT folder,p,error FROM job WHERE state IN (0,2) ORDER BY state DESC,id LIMIT"
                      + " 25"))
            l.addView(label(r[0] + " / " + r[1] + "\n" + (r[2].isEmpty() ? "等待下载" : r[2]), 13));
        }
        h.postDelayed(this, 700);
      }
    }.run();
  }

  void view(String uri, boolean dir) {
    try {
      Intent intent =
          new Intent(Intent.ACTION_VIEW)
              .setDataAndType(
                  Uri.parse(uri), dir ? DocumentsContract.Document.MIME_TYPE_DIR : "image/*")
              .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
      startActivity(intent);
    } catch (Exception e) {
      if (dir)
        try {
          startActivity(
              new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                  .putExtra(DocumentsContract.EXTRA_INITIAL_URI, Uri.parse(uri)));
          return;
        } catch (Exception ignored) {
        }
      toast("系统无法打开，请检查文件或默认应用");
    }
  }

  void history() {
    LinearLayout l = scroll();
    int total = Integer.parseInt(one("SELECT count(*) FROM job WHERE state=1"));
    if (total == 0) l.addView(label("成功保存的图片会显示在这里。", 16));
    for (String[] r :
        rows(
            "SELECT folder,p,uri,parent,dest FROM job WHERE state=1 ORDER BY id DESC LIMIT 30"
                + " OFFSET "
                + offset)) {
      LinearLayout item = line(true);
      box(l, item);
      item.addView(
          label(
              (r[4].equals("A") ? "相册" : r[4].equals("D") ? "文件" : "自定义")
                  + "  ·  "
                  + r[0]
                  + "\n"
                  + r[1],
              14));
      actions(
          item,
          "在相册中查看",
          (Runnable) () -> view(r[2], false),
          "打开文件夹",
          (Runnable) () -> view(r[3], true));
    }
    pager(total);
  }

  void set(String s) {
    pref.edit().putString("dest", s).apply();
    say("新加入的任务将使用此保存方式");
    show(5);
  }

  void settings() {
    LinearLayout l = scroll();
    l.addView(label("保存位置", 22));
    l.addView(label(path() + "\n按画板和已识别的分区建目录。切换位置后，原任务保留原路径。", 15));
    actions(
        l, "相册 · Pictures", (Runnable) () -> set("A"), "文件 · Download", (Runnable) () -> set("D"));
    actions(
        l,
        "选择自定义目录",
        (Runnable)
            () ->
                startActivityForResult(
                    new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(67), 7));
    if (pref.contains("tree"))
      actions(l, "使用上次授权的目录", (Runnable) () -> set(pref.getString("tree", "A")));
    l.addView(label("隐私与本地记录", 21));
    l.addView(label("登录由 Pinterest 网页处理。清除登录后，画板、图片索引和下载记录仍在本机。切换账号前建议清除索引。", 14));
    actions(
        l,
        "清除网页登录",
        (Runnable)
            () -> {
              closeWeb();
              android.webkit.CookieManager.getInstance()
                  .removeAllCookies(ok -> say("已清除网页 Cookie"));
              WebStorage.getInstance().deleteAllData();
              token = "";
              stop = true;
            });
    actions(
        l,
        "清除本地索引和任务",
        (Runnable)
            () -> {
              if (Fetch.active || busy) {
                toast("请先停止同步和下载");
                return;
              }
              new AlertDialog.Builder(this)
                  .setTitle("清除所有本地索引和下载记录？")
                  .setMessage("已保存图片保留。再次下载可能产生重复文件。")
                  .setPositiveButton(
                      "清除",
                      (d, i) -> {
                        sql("DELETE FROM job");
                        sql("DELETE FROM pic");
                        sql("DELETE FROM board");
                        cache.evictAll();
                        for (File f : getFilesDir().listFiles())
                          if (f.getName().endsWith(".part")) f.delete();
                        getSharedPreferences("parts", 0).edit().clear().apply();
                        say("已清除本地记录");
                      })
                  .setNegativeButton("取消", null)
                  .show();
            });
  }

  @Override
  public void onActivityResult(int req, int result, Intent data) {
    super.onActivityResult(req, result, data);
    if (req == 7 && result == RESULT_OK && data != null)
      try {
        Uri u = data.getData();
        getContentResolver().takePersistableUriPermission(u, 3);
        pref.edit().putString("tree", u.toString()).apply();
        set(u.toString());
      } catch (Exception e) {
        say("未取得持久读写权限，请选择其他目录");
      }
  }
}
