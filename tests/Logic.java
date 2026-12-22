package local.pin;

import java.io.*;
import java.net.*;
import java.util.*;
import org.json.*;

public class Logic {
  static Queue<String> replies = new ArrayDeque<>();
  static List<String> visited = new ArrayList<>();
  static int code = 200;

  public static void main(String[] args) throws Exception {
    String cdn = "https://i.pinimg.com/";
    assert Net.valid(cdn + "image.jpg");
    for (String s :
        new String[] {
          "file:///tmp/a",
          "http://i.pinimg.com/a",
          "https://i.pinimg.com@evil.com/a",
          "https://evil.com/a",
          "https://i.pinimg.com.example.net/a",
          "https://i.pinimg.com:443/a"
        }) assert !Net.valid(s);
    assert Net.clean(" ../abc:*?").equals("_abc___") : Net.clean(" ../abc:*?");
    assert Net.clean("..").equals("未命名");
    assert Net.clean("😺".repeat(90)).length() == 110;
    JSONObject images = new JSONObject();
    for (int w : new int[] {150, 1200, 600, 400})
      images.put(w + "x", new JSONObject().put("width", w).put("height", w).put("url", cdn + w));
    assert Arrays.equals(Net.best(images), new String[] {cdn + 1200, cdn + 150});
    URL.setURLStreamHandlerFactory(
        proto ->
            new URLStreamHandler() {
              protected URLConnection openConnection(URL u) {
                visited.add(u.toString());
                return new HttpURLConnection(u) {
                  public void connect() {}

                  public void disconnect() {}

                  public boolean usingProxy() {
                    return false;
                  }

                  public int getResponseCode() {
                    assert !getInstanceFollowRedirects();
                    assert "Bearer demo".equals(getRequestProperty("Authorization"));
                    return code;
                  }

                  public InputStream getInputStream() {
                    return new ByteArrayInputStream(replies.remove().getBytes());
                  }
                };
              }
            });
    replies.add("{\"items\":[{\"id\":1}],\"bookmark\":\"abc+&=\"}");
    replies.add("{\"items\":[{\"id\":2}],\"bookmark\":null}");
    List<Integer> ids = new ArrayList<>();
    Net.pages("/1/pins", "demo", s -> {}, o -> ids.add(o.getInt("id")));
    assert ids.equals(Arrays.asList(1, 2));
    assert visited.get(1).endsWith("&bookmark=abc%2B%26%3D");
    replies.add("{\"items\":[],\"bookmark\":\"abc\"}");
    replies.add(replies.element());
    try {
      Net.pages("", "demo", s -> {}, o -> {});
      throw new AssertionError();
    } catch (IOException ok) {
      assert ok.getMessage().contains("重复");
    }
    for (int c : new int[] {301, 401, 403, 429}) {
      code = c;
      try {
        Net.pages("", "demo", s -> {}, o -> {});
        throw new AssertionError();
      } catch (IOException ok) {
        assert ok.getMessage().contains("" + c);
      }
    }
    System.out.println(
        "PASS URL, filename, image choice, synthetic pagination, repeated cursor, redirects and"
            + " HTTP errors");
  }
}
