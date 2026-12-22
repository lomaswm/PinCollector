package local.pin;

import java.io.*;
import java.net.*;

class Transfer {
  static class Failure extends IOException {
    Failure(String s) {
      super(s);
    }
  }

  static class Limit extends Failure {
    Limit(String s) {
      super(s);
    }
  }

  static final long LIMIT = 160L * 1024 * 1024;

  static void transfer(
      String url,
      File f,
      String tag,
      java.util.function.Consumer<String> meta,
      java.util.function.BooleanSupplier paused,
      java.util.function.IntConsumer progress)
      throws Exception {
    long offset = tag.isEmpty() ? 0 : f.length();
    HttpURLConnection c = Net.conn(url);
    try {
      if (offset > 0) {
        c.setRequestProperty("Range", "bytes=" + offset + "-");
        c.setRequestProperty("If-Range", tag);
      }
      int code = c.getResponseCode();
      if (code == 429 || code == 401 || code == 403)
        throw new Limit("HTTP " + code + " · 暂停，请稍后重新授权或重试");
      if (code == 416 && offset > 0) {
        f.delete();
        meta.accept("");
        c.disconnect();
        transfer(url, f, "", meta, paused, progress);
        return;
      }
      long length = c.getContentLengthLong();
      if (code == 200) {
        offset = 0;
      } else if (code == 206 && offset > 0) {
        String range = c.getHeaderField("Content-Range");
        if (length <= 0
            || !("bytes " + offset + "-" + (offset + length - 1) + "/" + (offset + length))
                .equals(range)
            || !tag.equals(c.getHeaderField("ETag"))) {
          f.delete();
          throw new Failure("分段校验失败，请重试");
        }
      } else throw new Failure("HTTP " + code);
      if (length + offset > LIMIT) throw new Failure("单图超过 160 MiB");
      String etag = c.getHeaderField("ETag");
      try (InputStream in = c.getInputStream();
          FileOutputStream out = new FileOutputStream(f, offset > 0)) {
        meta.accept(etag != null && etag.startsWith("\"") ? etag : "");
        byte[] buf = new byte[65536];
        int n;
        long total = 0;
        while ((n = in.read(buf)) != -1) {
          if (paused.getAsBoolean()) return;
          total += n;
          if (total + offset > LIMIT) throw new Failure("图片过大");
          out.write(buf, 0, n);
          if (length > 0) progress.accept((int) ((total + offset) * 100 / (length + offset)));
        }
        if (length >= 0 && total != length) throw new Failure("图片传输不完整");
      }
      meta.accept("");
    } finally {
      c.disconnect();
    }
  }
}
