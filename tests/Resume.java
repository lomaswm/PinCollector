package local.pin;

import java.io.*;
import java.net.*;
import java.nio.file.Files;
import java.util.Arrays;

public class Resume {
  static String tag = "", range = "";
  static int code = 200, progress;
  static boolean bad, shortRead;
  static byte[] bytes = new byte[131072];

  public static void main(String[] args) throws Exception {
    new java.util.Random(42).nextBytes(bytes);
    URL.setURLStreamHandlerFactory(
        proto ->
            new URLStreamHandler() {
              protected URLConnection openConnection(URL u) {
                return new HttpURLConnection(u) {
                  public void connect() {}

                  public void disconnect() {}

                  public boolean usingProxy() {
                    return false;
                  }

                  public int getResponseCode() {
                    assert getRequestProperty("Authorization") == null;
                    range = getRequestProperty("Range");
                    if (code == 206) assert "\"v1\"".equals(getRequestProperty("If-Range"));
                    return code;
                  }

                  public String getHeaderField(String s) {
                    return s.equals("ETag")
                        ? bad ? "\"v2\"" : "\"v1\""
                        : "bytes 65536-131071/131072";
                  }

                  public long getContentLengthLong() {
                    return code == 206 ? 65536 : 131072;
                  }

                  public InputStream getInputStream() {
                    return new ByteArrayInputStream(
                        bytes, code == 206 ? 65536 : 0, shortRead ? 100 : 131072);
                  }
                };
              }
            });
    File f = File.createTempFile("pin", ".part");
    try {
      run(f, true);
      assert f.length() == 65536 && progress == 50;
      code = 206;
      run(f, false);
      assert range.equals("bytes=65536-");
      assert Arrays.equals(bytes, Files.readAllBytes(f.toPath()));
      code = 200;
      run(f, true);
      code = 206;
      bad = true;
      try {
        run(f, false);
        throw new AssertionError();
      } catch (Transfer.Failure ok) {
        assert !f.exists();
      }
      code = 200;
      bad = false;
      run(f, true);
      run(f, false);
      assert Arrays.equals(bytes, Files.readAllBytes(f.toPath()));
      shortRead = true;
      try {
        run(f, false);
        throw new AssertionError();
      } catch (Transfer.Failure ok) {
        assert ok.getMessage().contains("不完整");
      }
      code = 429;
      try {
        run(f, false);
        throw new AssertionError();
      } catch (Transfer.Limit ok) {
      }
      System.out.println(
          "PASS simulated pause, 206 resume, ETag mismatch, 200 restart, short body and rate"
              + " limit");
    } finally {
      f.delete();
    }
  }

  static void run(File f, boolean pause) throws Exception {
    progress = 0;
    Transfer.transfer(
        "https://i.pinimg.com/test",
        f,
        tag,
        s -> tag = s,
        () -> pause && progress >= 50,
        p -> progress = p);
  }
}
