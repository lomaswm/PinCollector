package local.pin;

import java.io.*;
import java.net.*;
import java.util.*;
import org.json.*;

class Net {
  static boolean valid(String s) {
    try {
      URI u = new URI(s);
      return "https".equals(u.getScheme())
          && "i.pinimg.com".equals(u.getRawAuthority())
          && u.getPath().length() > 1;
    } catch (Exception e) {
      return false;
    }
  }

  static String clean(String s) {
    s = s.replaceAll("[\\p{Cntrl}/\\\\:*?\"<>|]", "_").trim().replaceAll("^\\.+|[. ]+$", "");
    if (s.isEmpty()) return "未命名";
    return s.codePointCount(0, s.length()) > 55 ? s.substring(0, s.offsetByCodePoints(0, 55)) : s;
  }

  static HttpURLConnection conn(String url) throws Exception {
    if (!valid(url)) throw new IOException("图片域名无效");
    return open(url);
  }

  private static HttpURLConnection open(String url) throws Exception {
    HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
    c.setInstanceFollowRedirects(false);
    c.setConnectTimeout(12000);
    c.setReadTimeout(25000);
    c.setRequestProperty("Accept-Encoding", "identity");
    return c;
  }

  static String[] best(JSONObject images) {
    String big = "", small = "";
    long hi = -1, lo = Long.MAX_VALUE;
    if (images != null)
      for (Iterator<String> it = images.keys(); it.hasNext(); ) {
        JSONObject o = images.optJSONObject(it.next());
        if (o == null) continue;
        String url = o.optString("url");
        if (!valid(url)) continue;
        long area = (long) o.optInt("width") * o.optInt("height");
        if (area > hi) {
          big = url;
          hi = area;
        }
        if (area < lo) {
          small = url;
          lo = area;
        }
      }
    return new String[] {big, small};
  }

  interface Reader {
    void item(JSONObject o) throws Exception;
  }

  interface Status {
    void update(String s) throws Exception;
  }

  static void pages(String path, String token, Status status, Reader reader) throws Exception {
    String next = "";
    HashSet<String> seen = new HashSet<>();
    do {
      if (!seen.add(next)) throw new IOException("分页重复，已停止");
      status.update("读取第 " + seen.size() + " 页");
      HttpURLConnection c =
          open(
              "https://api.pinterest.com/v5/boards"
                  + path
                  + "?page_size=25"
                  + (next.isEmpty() ? "" : "&bookmark=" + URLEncoder.encode(next, "UTF-8")));
      try {
        c.setRequestProperty("Authorization", "Bearer " + token);
        int code = c.getResponseCode();
        if (code != 200) throw new IOException("API 返回 " + code + "，请检查授权、权限或限流");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (InputStream in = c.getInputStream()) {
          byte[] buf = new byte[16384];
          int n;
          while ((n = in.read(buf)) != -1) {
            out.write(buf, 0, n);
            if (out.size() > 16000000) throw new IOException("响应过大");
          }
        }
        JSONObject page = new JSONObject(out.toString("UTF-8"));
        JSONArray items = page.getJSONArray("items");
        for (int i = 0; i < items.length(); i++) reader.item(items.getJSONObject(i));
        next = page.isNull("bookmark") ? "" : page.getString("bookmark");
      } finally {
        c.disconnect();
      }
      if (!next.isEmpty()) Thread.sleep(600);
    } while (!next.isEmpty());
  }

  static void boards(String token, Status status) throws Exception {
    pages(
        "",
        token,
        status,
        o -> {
          JSONObject media = o.optJSONObject("media");
          String id = o.getString("id");
          if (id.matches("[0-9]+"))
            Store.board(
                id,
                o.getString("name"),
                media == null ? "" : media.optString("image_cover_url", ""),
                o.optInt("pin_count", -1));
        });
  }

  static int pins(String id, String token, Status status) throws Exception {
    if (!id.matches("[0-9]+")) throw new IOException("画板编号无效");
    Map<String, String> sections = new HashMap<>();
    int[] skipped = {0};
    pages(
        "/" + id + "/sections",
        token,
        s -> status.update("分区 · " + s),
        o -> sections.put(o.getString("id"), o.getString("name")));
    pages(
        "/" + id + "/pins",
        token,
        status,
        o -> {
          String sid = o.isNull("board_section_id") ? "" : o.optString("board_section_id");
          String section = sections.getOrDefault(sid, sid), pin = o.getString("id");
          JSONObject m = o.optJSONObject("media");
          if (m == null || m.optString("media_type").equals("video")) {
            skipped[0]++;
            return;
          }
          JSONArray items = m.optJSONArray("items");
          for (int i = 0; i < (items == null ? 1 : items.length()); i++) {
            JSONObject item = items == null ? m : items.getJSONObject(i);
            if ("video".equals(item.optString("item_type"))) {
              skipped[0]++;
              continue;
            }
            String[] urls = best(item.optJSONObject("images"));
            if (urls[0].isEmpty()) {
              skipped[0]++;
              continue;
            }
            Store.pic(id, pin + "_" + i, urls[0], urls[1], section);
          }
        });
    return skipped[0];
  }
}
